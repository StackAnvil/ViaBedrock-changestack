/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import net.raphimc.viabedrock.api.resourcepack.NativeParticleLibrary;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NativeParticleLibraryTest {

    @Test
    void retainsEmptyPacksGraphsAndIndependentTextureOverlays() throws Exception {
        final var empty = new InMemoryContent();
        final var definition = new InMemoryContent();
        final var overlay = new InMemoryContent();
        definition.put("particles/root.json", new byte[]{1});
        definition.put("particles/child.json", new byte[]{2});
        definition.put("textures/particle/root.png", new byte[]{3});
        definition.put("sounds/root.wav", new byte[]{4});
        overlay.put("textures/particle/root.png", new byte[]{5});
        overlay.put("textures/particle/builtin.tga", new byte[]{6});
        overlay.put("render_controllers/actor.json", new byte[]{7});
        final byte[] bytes = NativeParticleLibrary.encode(List.of(empty, definition, overlay));
        final var decoded = NativeParticleLibrary.decode(new ByteArrayInputStream(bytes));
        assertEquals(3, decoded.size());
        assertEquals(0, decoded.get(0).size());
        assertEquals(3, decoded.get(1).size());
        assertEquals(3, decoded.get(2).size());
        assertArrayEquals(new byte[]{2}, decoded.get(1).get("particles/child.json"));
        assertArrayEquals(new byte[]{3}, decoded.get(1).get("textures/particle/root.png"));
        assertArrayEquals(new byte[]{5}, decoded.get(2).get("textures/particle/root.png"));
        assertArrayEquals(new byte[]{6}, decoded.get(2).get("textures/particle/builtin.tga"));
        assertArrayEquals(bytes, NativeParticleLibrary.encode(List.of(empty, definition, overlay)));
    }

    @Test
    void rejectsMismatchedProtocolAndEscapingOrUnsupportedPaths() throws Exception {
        assertThrows(IOException.class, () -> decode(ProtocolConstants.BEDROCK_PROTOCOL_VERSION + 1, "0/particles/root.json"));
        for (final String path : List.of("1/particles/root.json", "0/textures/../root.png", "0/textures//root.png", "0/particles/root.wav")) {
            assertThrows(IOException.class, () -> decode(ProtocolConstants.BEDROCK_PROTOCOL_VERSION, path));
        }
        final var escaping = new InMemoryContent();
        escaping.put("textures/../root.png", new byte[]{1});
        assertThrows(IOException.class, () -> NativeParticleLibrary.encode(List.of(escaping)));
    }

    private static void decode(final int protocol, final String path) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("header"));
            zip.write(ByteBuffer.allocate(12).putInt(1).putInt(protocol).putInt(1).array());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(path));
            zip.write(1);
            zip.closeEntry();
        }
        NativeParticleLibrary.decode(new ByteArrayInputStream(bytes.toByteArray()));
    }

}
