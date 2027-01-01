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
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomBlockMissingTextureTest {

    @Test
    void unresolvedMaterialTexturesDrawTheNativeMissingTile() {
        // Native 1.26.60.5 capture: a texture name without a terrain entry and an entry whose file is absent both drew
        // the vanilla missing_tile sprite.
        final ResourcePackStorage storage = storage(pack());
        final CustomBlockTextures textures = new CustomBlockTextures(storage);
        final BufferedImage bundled = new Content.LazyImage(JsonUiProgram.builtinFile("textures/blocks/missing_tile.png"), "png").getImage();
        for (String texture : List.of("lab_no_entry", "lab_no_file")) {
            assertNotNull(CustomBlockModel.compile(storage, textures, "lab:" + texture, 1, components(texture)));
            assertPixels(bundled, textures.resolve(texture).getImage());
        }
    }

    @Test
    void aServerPackMissingTileReplacesTheBundledOne() {
        final InMemoryContent pack = pack();
        final BufferedImage replacement = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        replacement.setRGB(0, 0, 0xFF00FF00);
        pack.putPngImage("textures/blocks/missing_tile.png", replacement);
        final CustomBlockTextures textures = new CustomBlockTextures(storage(pack));
        assertEquals(0xFF00FF00, textures.resolve("lab_no_entry").getImage().getRGB(0, 0));
    }

    @Test
    void namesWithVanillaJavaSpritesKeepThem() {
        assertNull(new CustomBlockTextures(storage(pack())).resolve("obsidian"));
    }

    private static void assertPixels(final BufferedImage expected, final BufferedImage actual) {
        assertEquals(expected.getWidth(), actual.getWidth());
        assertArrayEquals(expected.getRGB(0, 0, expected.getWidth(), expected.getHeight(), null, 0, expected.getWidth()),
                actual.getRGB(0, 0, actual.getWidth(), actual.getHeight(), null, 0, actual.getWidth()));
    }

    private static ResourcePackStorage storage(final InMemoryContent content) {
        return new ResourcePackStorage(List.of(new ResourcePack(content)));
    }

    private static InMemoryContent pack() {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        content.putString("textures/terrain_texture.json", """
                {"texture_data":{"lab_no_file":{"textures":"textures/blocks/lab_absent"}}}
                """);
        return content;
    }

    private static CompoundTag components(final String texture) {
        final CompoundTag result = new CompoundTag();
        result.putString("minecraft:geometry", "minecraft:geometry.full_block");
        final CompoundTag material = new CompoundTag();
        material.putString("texture", texture);
        material.putString("render_method", "opaque");
        final CompoundTag materials = new CompoundTag();
        materials.put("*", material);
        result.put("minecraft:material_instances", materials);
        return result;
    }

}
