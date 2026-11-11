/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UiTextureAliasesTest {

    private static final String UI = "assets/viabedrock/textures/server_ui/";

    @Test
    void duplicateUiImagesResolveToOneExportedImageWithTheSameFormatAndSampling() {
        final Content pack = new InMemoryContent();
        pack.putStored("assets/viabedrock/textures/item/entities/pig.png", png(1));
        pack.putStored("assets/viabedrock/textures/item/animated.png", png(2));
        pack.put("assets/viabedrock/textures/item/animated.png.mcmeta", "{}".getBytes(StandardCharsets.UTF_8));
        pack.putStored("assets/viabedrock/textures/item/photo.png", jpeg(3));
        pack.putStored(UI + "pig.png", png(1));
        // Same size and format as the pig texture, differing only in its last byte.
        pack.putStored(UI + "near.png", png(5));
        pack.putStored(UI + "animated.png", png(2));
        pack.putStored(UI + "first.png", png(4));
        pack.putStored(UI + "second.png", png(4));
        pack.putStored(UI + "photo.jpg", jpeg(3));
        pack.put("assets/viabedrock/textures/server_ui/unchanged.json", "{}".getBytes(StandardCharsets.UTF_8));

        final Content shared = UiTextureAliases.share(pack);
        final Map<String, String> aliases = UiTextureAliases.read(shared.get("assets/viabedrock/" + UiTextureAliases.RESOURCE));

        assertEquals(Map.of(
                "textures/server_ui/pig.png", "textures/item/entities/pig.png",
                "textures/server_ui/second.png", "textures/server_ui/first.png"), aliases);
        assertFalse(shared.contains(UI + "pig.png"));
        assertFalse(shared.contains(UI + "second.png"));
        assertArrayEquals(png(5), shared.get(UI + "near.png"));
        // A sidecar can animate or filter the other image, and a JPEG UI identifier must stay a JPEG resource.
        assertArrayEquals(png(2), shared.get(UI + "animated.png"));
        assertArrayEquals(jpeg(3), shared.get(UI + "photo.jpg"));
        assertTrue(shared.isStored(UI + "first.png"));
        assertTrue(shared.contains("assets/viabedrock/textures/server_ui/unchanged.json"));
        assertArrayEquals(UiTextureAliases.share(pack).get("assets/viabedrock/" + UiTextureAliases.RESOURCE),
                shared.get("assets/viabedrock/" + UiTextureAliases.RESOURCE));
    }

    @Test
    void packsWithoutDuplicatesKeepTheirContentAndClientsIgnoreUnsafeAliases() {
        final Content pack = new InMemoryContent();
        pack.putStored(UI + "unique.png", png(1));
        assertSame(pack, UiTextureAliases.share(pack));

        final Map<String, String> aliases = UiTextureAliases.read(("{\"format\":1,\"aliases\":{"
                + "\"textures/server_ui/a.png\":\"textures/item/a.png\","
                + "\"textures/server_ui/b.png\":\"../outside.png\","
                + "\"textures/item/c.png\":\"textures/item/a.png\"}}").getBytes(StandardCharsets.UTF_8));
        assertEquals(Map.of("textures/server_ui/a.png", "textures/item/a.png"), aliases);
        assertEquals(Map.of(), UiTextureAliases.read("{\"format\":2,\"aliases\":{}}".getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] png(final int marker) {
        return new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', (byte) marker};
    }

    private static byte[] jpeg(final int marker) {
        return new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) marker};
    }

}
