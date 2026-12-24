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
package net.raphimc.viabedrock.api.resourcepack;

import net.pistonmaster.cubeconverter.resource.PackResources;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.content.ZipContent;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WrappedResourcePackTest {

    @Test
    void textureSetColorsUseTheDefiningPackAndPreserveAlpha() {
        final InMemoryContent base = new InMemoryContent();
        final InMemoryContent overlay = new InMemoryContent();
        base.putString("textures/item.texture_set.json", """
                {"minecraft:texture_set":{"color":"local"}}
                """);
        base.putString("textures/solid.texture_set.json", """
                {"minecraft:texture_set":{"color":[17,34,51,128]}}
                """);
        final BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFF123456);
        base.putPngImage("textures/local.png", image);
        image.setRGB(0, 0, 0xFFFFFFFF);
        overlay.putPngImage("textures/local.png", image);
        final PackResources resources = new PackResources(List.of(new PackResources.Layer("base", base),
                new PackResources.Layer("overlay", overlay)), "1.26.70", error -> fail(error.cause()));
        assertEquals(0xFF123456, Content.textureSetColor(resources, "textures/item").getImage().getRGB(0, 0));
        assertEquals(0x80112233, Content.textureSetColor(resources, "textures/solid").getImage().getRGB(0, 0));
        assertNull(Content.textureSetColor(resources, "textures/local"));
    }

    @Test
    void archiveWithOnePackDirectoryPreservesRelativeAssets() throws Exception {
        final UUID id = UUID.randomUUID();
        final InMemoryContent content = new InMemoryContent();
        content.putString("skull_resource_pack/manifest.json", manifest(id));
        content.put("skull_resource_pack/textures/blocks/skull.png", new byte[]{1, 2, 3});
        content.put("skull_resource_pack/subpacks/high/textures/skull.png", new byte[]{4, 5});
        content.put("outside.txt", new byte[]{9});

        final ZipContent source = new ZipContent(content.toZip());
        final ResourcePack pack = new ResourcePack(source);
        assertEquals(id, pack.id());
        assertArrayEquals(new byte[]{1, 2, 3}, pack.content().get("textures/blocks/skull.png"));
        assertArrayEquals(new byte[]{4, 5}, pack.content().get("subpacks/high/textures/skull.png"));
        assertFalse(pack.content().contains("outside.txt"));
        assertTrue(source.contains("skull_resource_pack/manifest.json"));
    }

    @Test
    void archiveWithMultiplePacksRequiresAnExplicitRootManifest() throws Exception {
        final InMemoryContent content = new InMemoryContent();
        content.putString("first/manifest.json", manifest(UUID.randomUUID()));
        content.putString("second/manifest.json", manifest(UUID.randomUUID()));
        assertThrows(RuntimeException.class, () -> new ResourcePack(new ZipContent(content.toZip())));

        final UUID root = UUID.randomUUID();
        content.putString("manifest.json", manifest(root));
        assertEquals(root, new ResourcePack(new ZipContent(content.toZip())).id());
    }

    @Test
    void singleZipCanContainWrappedLegacyManifest() throws Exception {
        final UUID id = UUID.randomUUID();
        final InMemoryContent inner = new InMemoryContent();
        inner.putString("download/pack/pack_manifest.json", manifest(id));
        final InMemoryContent outer = new InMemoryContent();
        outer.put("pack.zip", inner.toZip());
        assertEquals(id, new ResourcePack(outer).id());
    }

    private static String manifest(final UUID id) {
        return """
                {"format_version":2,"header":{"uuid":"%s","name":"wrapped","version":[1,0,0]}}
                """.formatted(id);
    }

}
