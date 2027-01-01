/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2027 RK_01/RaphiMC and contributors
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.viaversion.viafabricplus.bedrock.appearance;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Reads version 1 BR archives, whose offsets are relative to the end of the index. */
final class BedrockBrArchive {

    private static final int MAX_BYTES = 32 * 1024 * 1024;
    private static final int MAX_FILE_BYTES = 8 * 1024 * 1024;

    private BedrockBrArchive() {
    }

    static Map<String, byte[]> read(final byte[] data) throws IOException {
        if (data.length < 16 || data.length > MAX_BYTES) {
            throw new IOException("Invalid native archive size");
        }
        final ByteBuffer input = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (input.getLong() != 0x267052A0B125277DL) {
            throw new IOException("Invalid native archive signature");
        }
        final long count = Integer.toUnsignedLong(input.getInt());
        if (input.getInt() != 1 || count > 4096 || 16 + count * 256 > data.length) {
            throw new IOException("Invalid native archive index");
        }
        final int content = 16 + (int) count * 256;
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final Set<String> names = new HashSet<>();
        long total = 0;
        for (int index = 0; index < count; index++) {
            input.position(16 + index * 256);
            final int length = Byte.toUnsignedInt(input.get());
            if (length == 0 || length > 247) {
                throw new IOException("Invalid native archive name");
            }
            final byte[] nameBytes = new byte[length];
            input.get(nameBytes);
            final String name =
                    StandardCharsets.UTF_8
                            .newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(nameBytes))
                            .toString();
            if (name.startsWith("/")
                    || name.contains("\\")
                    || name.contains(":")
                    || name.contains("\0")
                    || name.equals(".")
                    || Arrays.stream(name.split("/", -1))
                            .anyMatch(
                                    part -> part.isEmpty() || part.equals(".") || part.equals(".."))
                    || !names.add(name)) {
                throw new IOException("Invalid native archive path");
            }
            input.position(16 + index * 256 + 248);
            final long offset = Integer.toUnsignedLong(input.getInt());
            final long size = Integer.toUnsignedLong(input.getInt());
            if (size > MAX_FILE_BYTES
                    || content + offset + size > data.length
                    || (total += size) > MAX_BYTES) {
                throw new IOException("Invalid native archive entry bounds");
            }
            if (size == 0) {
                continue;
            } // Native archives also register loose assets with empty entries.
            if (files.putIfAbsent(
                            name,
                            Arrays.copyOfRange(
                                    data, content + (int) offset, content + (int) (offset + size)))
                    != null) {
                throw new IOException("Duplicate native archive entry");
            }
        }
        return Map.copyOf(files);
    }

}
