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

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.MappingOverrides;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomBlockTextureReuseTest {

    private static final int[] PIXELS = {0x00123456, 0x7F224466, 0x804080C0, 0xFFABCDEF};

    @Test
    void selectsIndexedStripsIndependentlyAndFallsBackToTheIndexedStill() throws Exception {
        final CountingContent content = content(PIXELS);
        content.putString("textures/terrain_texture.json", """
                {"texture_data":{"skin":{"textures":["textures/base","textures/still"]}}}
                """);
        content.putPngImage("textures/still.png", new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB));
        content.putPngImage("textures/strip.png", new BufferedImage(2, 4, BufferedImage.TYPE_INT_ARGB));
        content.putString("textures/flipbook_textures.json", """
                [{"atlas_tile":"skin","atlas_index":1,"flipbook_texture":"textures/strip","ticks_per_frame":3},
                 {"atlas_tile":"skin","atlas_index":1,"atlas_tile_variant":1,"flipbook_texture":"textures/strip","ticks_per_frame":6},
                 {"atlas_tile":"skin","atlas_index":1,"atlas_tile_variant":2,"flipbook_texture":"textures/absent"}]
                """);
        final var textures = new CustomBlockTextures(storage(content));
        assertNull(textures.animation("skin"));
        assertEquals(4, textures.get("skin", 1, 0).getImage().getHeight());
        assertEquals(3, textures.animation("skin", 1, 0).ticks());
        assertEquals(6, textures.animation("skin", 1, 1).ticks());
        assertEquals(2, textures.get("skin", 1, 2).getImage().getHeight());
        assertNull(textures.animation("skin", 1, 2));
    }

    @Test
    void exportsTheAnimatedCrystalFaceSeparatelyFromTheStaticBaseAndOtherTimings() throws Exception {
        final CountingContent content = content(PIXELS);
        final var strip = new BufferedImage(2, 4, BufferedImage.TYPE_INT_ARGB);
        strip.setRGB(0, 0, 2, 2, PIXELS, 0, 2);
        strip.setRGB(0, 3, 0x80404040);
        content.putPngImage("textures/blocks/strip.png", strip);
        content.putString("textures/flipbook_textures.json", """
                [{"atlas_tile":"skin","flipbook_texture":"textures/blocks/strip","ticks_per_frame":3,"blend_frames":false,"frames":[1,0,1]},
                 {"atlas_tile":"alias","flipbook_texture":"textures/blocks/strip","ticks_per_frame":6,"blend_frames":true}]
                """);
        content.putString("models/blocks/crystal.geo.json", """
                {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.crystal","texture_width":16,"texture_height":16},
                  "bones":[{"name":"base","pivot":[0,0,0],"cubes":[{"mirror":true,"origin":[-8,0,-8],"size":[16,16,16],"uv":{
                    "west":{"uv":[0,0],"uv_size":[16,16],"material_instance":"crystal"},"east":{"uv":[0,0],"uv_size":[16,16]}}}]}]}]}
                """);
        content.put("textures/blocks/copy.png", content.get("textures/blocks/skin.png"));
        final ResourcePackStorage storage = storage(content);
        final CompoundTag definition = components("copy", "opaque");
        definition.putString("minecraft:geometry", "geometry.crystal");
        final CompoundTag crystal = new CompoundTag();
        crystal.putString("texture", "skin");
        crystal.putString("render_method", "blend");
        crystal.putByte("face_dimming", (byte) 0);
        definition.getCompoundTag("minecraft:material_instances").put("crystal", crystal);
        storage.setCustomBlockVisuals(Map.of(42, CustomBlockModel.compile(storage, "test:crystal", 42, definition),
                43, CustomBlockModel.compile(storage, "test:alias", 43, components("alias", "blend"))));
        final Content converted;
        try (var overrides = new MappingOverrides()) {
            overrides.set("javaBlockStates", HashBiMap.create());
            converted = ResourcePackRewriter.customBlocksToJava(storage);
        }
        final JsonObject model = converted.getJson("assets/viabedrock/models/block/custom/slot_42.json");
        final JsonObject textures = model.getAsJsonObject("textures");
        final var elements = model.getAsJsonArray("elements");
        assertEquals(2, elements.size());
        for (final var value : elements) {
            final var element = value.getAsJsonObject();
            final var faces = element.getAsJsonObject("faces");
            if (faces.has("west")) {
                assertTrue(textures.get(faces.getAsJsonObject("west").get("texture").getAsString().substring(1)).isJsonPrimitive());
                continue;
            }
            assertEquals("up", element.get("shade_direction_override").getAsString());
            final var reference = textures.getAsJsonObject(faces.getAsJsonObject("east").get("texture").getAsString().substring(1));
            assertTrue(reference.get("force_translucent").getAsBoolean());
            final String png = "assets/viabedrock/textures/" + reference.get("sprite").getAsString().substring("viabedrock:".length()) + ".png";
            assertEquals(4, converted.getImage(png).getImage().getHeight());
            final var animation = converted.getJson(png + ".mcmeta").getAsJsonObject("animation");
            assertEquals(3, animation.get("frametime").getAsInt());
            assertFalse(animation.get("interpolate").getAsBoolean());
            assertEquals("[1,0,1]", animation.get("frames").toString());
        }
        assertEquals(2, converted.files("assets/viabedrock/textures/", ".png.mcmeta").size());
    }

    @Test
    void compilesRepeatedStatesAndAliasesFromOneImageLookupPerPass() {
        final CountingContent content = content(PIXELS);
        final ResourcePackStorage storage = storage(content);
        final CustomBlockTextures textures = new CustomBlockTextures(storage);
        for (int state = 0; state < 12; state++) {
            final var visual = CustomBlockModel.compile(storage, textures, "test:block[variant=" + state + "]", state,
                    components(state % 2 == 0 ? "skin" : "alias", "alpha_test"));
            assertNotNull(visual);
            assertFalse(visual.occluding());
        }
        assertEquals(1, content.lookups);
        assertTrue(textures.hasVisiblePixels(textures.get("skin"), "blend"));
        assertFalse(textures.hasOpaquePixels(textures.get("alias")));
        assertEquals(1, content.lookups);
    }

    @Test
    void resolvesTheTopPackAndDoesNotReuseImagesAcrossDifferentStacks() {
        final CountingContent lower = content(new int[]{0xFF112233});
        final CountingContent upper = content(new int[]{0xFFABCDEF});
        final var overlaid = new CustomBlockTextures(new ResourcePackStorage(List.of(new ResourcePack(upper), new ResourcePack(lower))));
        assertEquals(0xFFABCDEF, overlaid.get("skin").getImage().getRGB(0, 0));
        final var replaced = new CustomBlockTextures(storage(lower));
        assertEquals(0xFF112233, replaced.get("skin").getImage().getRGB(0, 0));
    }

    @Test
    void preservesPixelsAndMaterialThresholdsAcrossRasterLayouts() {
        for (int type : new int[]{BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_4BYTE_ABGR}) {
            final BufferedImage source = new BufferedImage(2, 2, type);
            source.setRGB(0, 0, 2, 2, PIXELS, 0, 2);
            final Content.LazyImage texture = new Content.LazyImage(new byte[0], "png") {
                @Override
                public BufferedImage getImage() {
                    return source;
                }
            };
            assertPixels(new int[]{0xFF123456, 0xFF224466, 0xFF4080C0, 0xFFABCDEF}, CustomBlockResourceRewriter.materialTexture(texture, "opaque"));
            for (String method : List.of("alpha_test", "alpha_test_single_sided")) {
                assertPixels(new int[]{0x00123456, 0x00224466, 0xFF4080C0, 0xFFABCDEF}, CustomBlockResourceRewriter.materialTexture(texture, method));
            }
            assertPixels(PIXELS, CustomBlockResourceRewriter.materialTexture(texture, "blend"));
            assertPixels(PIXELS, source);
        }
    }

    @Test
    void exportsOnlySupplementalBlockResourcesWhileSharingSpritesAndRetainingMaterialAndParticleReferences() throws Exception {
        final CountingContent content = content(PIXELS);
        content.put("textures/blocks/copy.png", content.get("textures/blocks/skin.png"));
        final ResourcePackStorage storage = storage(content);
        final Map<Integer, CustomBlockVisual> visuals = new LinkedHashMap<>();
        final String[] methods = {"opaque", "opaque", "alpha_test", "alpha_test_single_sided", "blend", "opaque"};
        for (int i = 0; i < methods.length; i++) {
            visuals.put(42 + i, CustomBlockModel.compile(storage, "test:block", 42 + i, components(i == 5 ? "copy" : "skin", methods[i])));
        }
        storage.setCustomBlockVisuals(visuals);
        final Content converted;
        try (var overrides = new MappingOverrides()) {
            overrides.set("javaBlockStates", HashBiMap.create());
            storage.getConverterData().put("ce_base_scale", 2.5F);
            converted = ResourcePackRewriter.customBlocksToJava(storage);
            assertEquals(Map.of("ce_base_scale", 2.5F), storage.getConverterData());
            assertTrue(converted.contains("pack.mcmeta"));
            assertTrue(converted.files().stream().allMatch(path -> path.equals("pack.mcmeta")
                    || path.equals("assets/viabedrock/custom_blocks.json") || path.equals("assets/viabedrock/block_culling.json")
                    || path.startsWith("assets/viabedrock/models/block/custom/") || path.startsWith("assets/viabedrock/textures/block/custom/")
                    || path.startsWith("assets/minecraft/blockstates/")));
        }
        assertEquals(3, converted.files("assets/viabedrock/textures/block/custom/", ".png").size());
        final List<String> sprites = new ArrayList<>();
        for (int i = 0; i < methods.length; i++) {
            final JsonObject model = converted.getJson("assets/viabedrock/models/block/custom/slot_" + (42 + i) + ".json");
            final JsonObject textures = model.getAsJsonObject("textures");
            final String sprite;
            if (methods[i].equals("blend")) {
                final JsonObject reference = textures.getAsJsonObject("north");
                assertTrue(reference.get("force_translucent").getAsBoolean());
                sprite = reference.get("sprite").getAsString();
            } else {
                sprite = textures.get("north").getAsString();
            }
            assertEquals(sprite, textures.get("particle").getAsString());
            final String path = "assets/viabedrock/textures/" + sprite.substring("viabedrock:".length()) + ".png";
            final BufferedImage image = converted.getImage(path).getImage();
            assertPixels(i == 2 || i == 3 ? new int[]{0x00123456, 0x00224466, 0xFF4080C0, 0xFFABCDEF}
                    : i == 4 ? PIXELS : new int[]{0xFF123456, 0xFF224466, 0xFF4080C0, 0xFFABCDEF}, image);
            sprites.add(sprite);
        }
        assertEquals(sprites.get(0), sprites.get(1));
        assertEquals(sprites.get(0), sprites.get(5));
        assertEquals(sprites.get(2), sprites.get(3));
        assertNotEquals(sprites.get(0), sprites.get(2));
        assertNotEquals(sprites.get(2), sprites.get(4));
    }

    private static void assertPixels(final int[] expected, final BufferedImage image) {
        assertArrayEquals(expected, image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
    }

    private static ResourcePackStorage storage(final CountingContent content) {
        return new ResourcePackStorage(List.of(new ResourcePack(content)));
    }

    private static CountingContent content(final int[] pixels) {
        final CountingContent content = new CountingContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        content.putString("textures/terrain_texture.json", """
                {"texture_data":{"skin":{"textures":"textures/blocks/skin"},"alias":{"textures":"textures/blocks/skin"},"copy":{"textures":"textures/blocks/copy"}}}
                """);
        final BufferedImage image = new BufferedImage(pixels.length == 1 ? 1 : 2, pixels.length == 1 ? 1 : 2, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, image.getWidth(), image.getHeight(), pixels, 0, image.getWidth());
        content.putPngImage("textures/blocks/skin.png", image);
        return content;
    }

    private static CompoundTag components(final String texture, final String method) {
        final CompoundTag result = new CompoundTag();
        result.putString("minecraft:geometry", "minecraft:geometry.full_block");
        final CompoundTag material = new CompoundTag();
        material.putString("texture", texture);
        material.putString("render_method", method);
        final CompoundTag materials = new CompoundTag();
        materials.put("*", material);
        result.put("minecraft:material_instances", materials);
        return result;
    }

    private static final class CountingContent extends InMemoryContent {

        private int lookups;

        @Override
        public LazyImage getImage(final String path) {
            this.lookups++;
            return super.getImage(path);
        }
    }

}
