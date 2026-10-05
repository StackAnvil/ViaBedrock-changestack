/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.resourcepack.content;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

class ResourcePackZipWriterTest {

    @TempDir
    Path directory;

    private static List<ResourcePackZipWriter.Entry> entries() {
        final byte[] random = new byte[3 * 1024 * 1024];
        new Random(2193).nextBytes(random);
        return List.of(new ResourcePackZipWriter.Entry("assets/pack/a", random),
                new ResourcePackZipWriter.Entry("assets/pack/b", new byte[random.length]),
                new ResourcePackZipWriter.Entry("assets/pack/c", Arrays.copyOf(random, random.length)),
                new ResourcePackZipWriter.Entry("assets/pack/é", new byte[0]));
    }

    @Test
    void parallelWorkersPreserveBytesOrderTimestampsAndDeterminism() throws Exception {
        final var entries = entries();
        final ByteArrayOutputStream one = new ByteArrayOutputStream();
        final ByteArrayOutputStream four = new ByteArrayOutputStream();
        ResourcePackZipWriter.writeParallel(entries, one, this.directory, 1);
        ResourcePackZipWriter.writeParallel(entries, four, this.directory, 4);
        assertArrayEquals(one.toByteArray(), four.toByteArray());
        try (var files = Files.list(this.directory)) {
            assertEquals(0, files.count());
        }
        final Path archive = this.directory.resolve("result.zip");
        Files.write(archive, four.toByteArray());
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            final var actual = zip.stream().toList();
            assertEquals(entries.stream().map(ResourcePackZipWriter.Entry::path).toList(), actual.stream().map(java.util.zip.ZipEntry::getName).toList());
            for (int i = 0; i < entries.size(); i++) {
                assertEquals(0L, actual.get(i).getTime());
                try (var input = zip.getInputStream(actual.get(i))) {
                    assertArrayEquals(entries.get(i).data(), input.readAllBytes());
                }
            }
        }
    }

    @Test
    void orderedArchivesKeepTheHeaderBeforeIndexedEntries() throws Exception {
        final var entries = new ArrayList<ResourcePackZipWriter.Entry>();
        entries.add(new ResourcePackZipWriter.Entry("header", new byte[]{1}));
        entries.addAll(entries());
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        ResourcePackZipWriter.write(entries, output);
        try (var zip = new ZipInputStream(new ByteArrayInputStream(output.toByteArray()))) {
            for (final var entry : entries) {
                assertEquals(entry.path(), zip.getNextEntry().getName());
                assertArrayEquals(entry.data(), zip.readAllBytes());
            }
            assertNull(zip.getNextEntry());
        }
    }

    @Test
    void memoryAndStreamedArchivesRemainIdenticalAcrossBufferGrowth() throws Exception {
        final Content content = new InMemoryContent();
        for (final var entry : entries()) {
            content.put(entry.path(), entry.data());
        }
        final ByteArrayOutputStream streamed = new ByteArrayOutputStream();
        content.writeZip(streamed);
        assertTrue(streamed.size() > 4 * 1024 * 1024);
        assertArrayEquals(streamed.toByteArray(), content.toZip());
    }

    @Test
    void outputFailureRemovesAllWorkerFilesAndAllowsRetry() throws Exception {
        final var entries = entries();
        final OutputStream failing = new OutputStream() {
            private int remaining = 1024;

            @Override
            public void write(final int value) throws IOException {
                if (--this.remaining < 0) {
                    throw new IOException();
                }
            }
        };
        assertThrows(IOException.class, () -> ResourcePackZipWriter.writeParallel(entries, failing, this.directory, 4));
        try (var files = Files.list(this.directory)) {
            assertEquals(0, files.count());
        }
        final ByteArrayOutputStream retry = new ByteArrayOutputStream();
        ResourcePackZipWriter.writeParallel(entries, retry, this.directory, 4);
        assertTrue(retry.size() > 0);
        try (var files = Files.list(this.directory)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void interruptionPreservesTheSignalAndRemovesWorkerStorage() throws Exception {
        final var entries = entries();
        try {
            Thread.currentThread().interrupt();
            final IOException error = assertThrows(IOException.class, () -> ResourcePackZipWriter.writeParallel(entries, OutputStream.nullOutputStream(), this.directory, 4));
            assertInstanceOf(InterruptedException.class, error.getCause());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        try (var files = Files.list(this.directory)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void contentClosesItsOutputWhenReadingFails() {
        final boolean[] closed = {false};
        final InMemoryContent content = new InMemoryContent() {
            @Override
            public byte[] get(final String path) {
                throw new IllegalStateException();
            }
        };
        content.put("payload", new byte[1]);
        final ByteArrayOutputStream output = new ByteArrayOutputStream() {
            @Override
            public void close() {
                closed[0] = true;
            }
        };
        assertThrows(IllegalStateException.class, () -> content.writeZip(output));
        assertTrue(closed[0]);
    }

}
