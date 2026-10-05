/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.ResourcePackZipWriter;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

import org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Bounded deterministic archives retain every source pack index, including empty packs. */
final class NativeResourceArchive {

    private static final int MAX_PACKS = 4096;
    private static final int MAX_FILES = 32768;
    private static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    private static final int MAX_TOTAL_BYTES = 256 * 1024 * 1024;

    static byte[] encode(final List<Content> packs, final Predicate<String> permitted,
                         final List<String> paths, final List<String> extensions) throws IOException {
        final var bytes = UnsynchronizedByteArrayOutputStream.builder().get();
        write(packs, permitted, paths, extensions, bytes);
        return bytes.toByteArray();
    }

    static void write(final List<Content> packs, final Predicate<String> permitted,
                      final List<String> paths, final List<String> extensions, final OutputStream output) throws IOException {
        final List<Map<String, byte[]>> selected = select(packs, permitted, paths, extensions);
        final List<ResourcePackZipWriter.Entry> entries = new ArrayList<>();
        entries.add(new ResourcePackZipWriter.Entry("header", ByteBuffer.allocate(12).putInt(1).putInt(ProtocolConstants.BEDROCK_PROTOCOL_VERSION).putInt(selected.size()).array()));
        for (int index = 0; index < selected.size(); index++) {
            for (final var file : selected.get(index).entrySet()) {
                entries.add(new ResourcePackZipWriter.Entry(index + "/" + file.getKey(), file.getValue()));
            }
        }
        ResourcePackZipWriter.write(entries, output);
    }

    static List<Map<String, byte[]>> select(final List<Content> packs, final Predicate<String> permitted,
                                          final List<String> paths, final List<String> extensions) throws IOException {
        if (packs.size() > MAX_PACKS) {
            throw new IOException("Too many native resource packs");
        }
        final List<Map<String, byte[]>> selected = new ArrayList<>();
        long total = 0;
        int count = 0;
        for (final Content pack : packs) {
            final TreeSet<String> ordered = new TreeSet<>();
            for (final String path : paths) {
                if (pack.contains(path)) {
                    ordered.add(path);
                }
            }
            for (final String extension : extensions) {
                for (final String path : pack.getFilesDeep("", extension)) {
                    if (permitted.test(path)) {
                        ordered.add(path);
                    }
                }
            }
            final Map<String, byte[]> files = new LinkedHashMap<>();
            for (final String path : ordered) {
                validatePath(path, permitted);
                final byte[] bytes = pack.get(path);
                total += bytes.length;
                if (++count > MAX_FILES || bytes.length > MAX_FILE_BYTES || total > MAX_TOTAL_BYTES) {
                    throw new IOException("Native resources exceed limits");
                }
                files.put(path, bytes);
            }
            selected.add(Collections.unmodifiableMap(files));
        }
        return List.copyOf(selected);
    }

    static List<Map<String, byte[]>> decode(final InputStream input, final Predicate<String> permitted) throws IOException {
        final List<Map<String, byte[]>> packs = new ArrayList<>();
        long total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            final ZipEntry header = zip.getNextEntry();
            if (header == null || !header.getName().equals("header")) {
                throw new IOException("Missing native resource library header");
            }
            final DataInputStream fields = new DataInputStream(zip);
            if (fields.readInt() != 1 || fields.readInt() != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IOException("Unsupported native resource library");
            }
            final int packCount = fields.readInt();
            if (packCount < 0 || packCount > MAX_PACKS || zip.read() != -1) {
                throw new IOException("Invalid native resource library header");
            }
            for (int index = 0; index < packCount; index++) {
                packs.add(new LinkedHashMap<>());
            }
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                final String name = entry.getName();
                final int separator = name.indexOf('/');
                final int index;
                try {
                    index = Integer.parseInt(name.substring(0, separator));
                } catch (final RuntimeException invalid) {
                    throw new IOException("Invalid native resource pack index", invalid);
                }
                final String path = name.substring(separator + 1);
                validatePath(path, permitted);
                if (entry.isDirectory() || index < 0 || index >= packCount || ++count > MAX_FILES) {
                    throw new IOException("Invalid native resource entry");
                }
                final int limit = (int) Math.min(MAX_FILE_BYTES, MAX_TOTAL_BYTES - total);
                final byte[] file = zip.readNBytes(limit + 1);
                total += file.length;
                if (file.length > limit || packs.get(index).putIfAbsent(path, file) != null) {
                    throw new IOException("Duplicate or oversized native resource entry");
                }
            }
        }
        return packs.stream().map(Map::copyOf).toList();
    }

    private static void validatePath(final String path, final Predicate<String> permitted) throws IOException {
        if (!permitted.test(path) || path.length() > 512 || path.indexOf('\\') >= 0 || path.indexOf('\0') >= 0) {
            throw new IOException("Invalid native resource path");
        }
        for (final String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new IOException("Invalid native resource path");
            }
        }
    }

    private NativeResourceArchive() {
    }

}
