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

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class VanillaBlockVisualResourceRewriterTest {

    @Test
    void exportsAuthoredAtlasSlotsWithIndependentTimingsAndColumnAlternatives() {
        final var pack = pack(0xFF112233);
        final var content = pack.content();
        content.putPngImage("textures/strip.png", new BufferedImage(2, 4, BufferedImage.TYPE_INT_ARGB));
        content.putString("textures/flipbook_textures.json", """
                [
                  {"atlas_tile":"firefly_bush","atlas_index":1,"flipbook_texture":"textures/strip","ticks_per_frame":3},
                  {"atlas_tile":"sculk_catalyst_side","atlas_index":1,"atlas_tile_variant":1,"flipbook_texture":"textures/strip"},
                  {"atlas_tile":"sculk_catalyst_top","atlas_index":1,"atlas_tile_variant":1,"flipbook_texture":"textures/absent"},
                  {"atlas_tile":"respawn_anchor_top","atlas_index":2,"atlas_tile_variant":2,"flipbook_texture":"textures/strip","ticks_per_frame":5},
                  {"atlas_tile":"respawn_anchor_top","atlas_index":3,"atlas_tile_variant":3,"flipbook_texture":"textures/strip","ticks_per_frame":7},
                  {"atlas_tile":"bubble_column_outer","flipbook_texture":"textures/strip"},
                  {"atlas_tile":"bubble_column_outer","atlas_index":1,"atlas_tile_variant":1,"flipbook_texture":"textures/strip"},
                  {"atlas_tile":"bubble_column_down_top","atlas_index":2,"atlas_tile_variant":2,"flipbook_texture":"textures/strip"}
                ]
                """);
        final var output = convert(new ResourcePackStorage(List.of(pack)));
        final String root = "assets/minecraft/textures/block/";
        assertEquals(3, output.getJson(root + "firefly_bush_emissive.png.mcmeta").getAsJsonObject("animation").get("frametime").getAsInt());
        assertTrue(output.contains(root + "sculk_catalyst_side_bloom.png"));
        assertFalse(output.contains(root + "sculk_catalyst_top_bloom.png"));
        for (int charge : List.of(2, 3)) {
            final var model = output.getJson("assets/minecraft/models/block/respawn_anchor_" + charge + ".json");
            assertEquals("minecraft:block/respawn_anchor_top_" + charge, model.getAsJsonObject("textures").get("top").getAsString());
            assertEquals(charge == 2 ? 5 : 7, output.getJson(root + "respawn_anchor_top_" + charge + ".png.mcmeta")
                    .getAsJsonObject("animation").get("frametime").getAsInt());
        }
        final var parts = output.getJson("assets/minecraft/blockstates/bubble_column.json").getAsJsonArray("multipart");
        assertEquals(2, parts.size());
        assertEquals(2, parts.get(0).getAsJsonObject().getAsJsonArray("apply").size());
        assertTrue(parts.get(1).getAsJsonObject().getAsJsonObject("when").get("drag").getAsBoolean());
        assertTrue(output.contains("assets/viabedrock/models/block/bubble_column_outer_1.json"));
    }

    @Test
    void resolvesAcceptedPixelsAboveBuiltinAndLeavesJavaFallbackWhenMissing() {
        final var storage = new ResourcePackStorage(List.of(pack(0xFF445566)), List.of(pack(0xFF112233)));
        final var output = convert(storage);
        final var image = output.getImage("assets/viabedrock/textures/block/native/redstone_torch_on.png").getImage();
        assertEquals(0xFF445566, image.getRGB(7, 6));
        assertEquals(1, output.files("", ".png").size());
        assertEquals(3, output.files("", ".json").size());
        assertTrue(convert(new ResourcePackStorage(List.of())).files().isEmpty());
    }

    @Test
    void convertsEveryBedAuxiliaryVariantWithoutChangingBlockModels() {
        final var nativePack = beds(16);
        final var override = imagePack("textures/items/bed_14", 0xFF446688);
        final var storage = new ResourcePackStorage(List.of(override), List.of(nativePack));
        final var output = convert(storage);
        final var colors = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
                "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");
        assertEquals(16, output.files("assets/minecraft/items/", ".json").size());
        assertTrue(output.files("assets/minecraft/models/block/", ".json").isEmpty());
        for (int index = 0; index < colors.size(); index++) {
            final var item = output.getJson("assets/minecraft/items/" + colors.get(index) + "_bed.json").getAsJsonObject("model");
            final var model = output.getJson("assets/viabedrock/models/" + item.get("model").getAsString().substring("viabedrock:".length()) + ".json");
            final var sprite = output.getImage("assets/viabedrock/textures/"
                    + model.getAsJsonObject("textures").get("layer0").getAsString().substring("viabedrock:".length()) + ".png");
            assertEquals(index == 14 ? 0xFF446688 : 0xFF110000 | index, sprite.getImage().getRGB(7, 6));
        }
    }

    @Test
    void honorsAcceptedAtlasPathsBeforeBundledBedDefinitions() {
        final var nativePack = beds(16);
        final var override = imagePack("textures/items/server_bed", 0xFF774411);
        final var atlas = nativePack.content().getJson("textures/item_texture.json");
        final var textures = atlas.getAsJsonObject("texture_data").getAsJsonObject("bed").getAsJsonArray("textures");
        for (int index = 0; index < textures.size(); index++) {
            textures.set(index, new JsonPrimitive("textures/items/server_bed"));
        }
        override.content().putJson("textures/item_texture.json", atlas);
        final var output = convert(new ResourcePackStorage(List.of(override), List.of(nativePack)));
        assertEquals(16, output.files("assets/viabedrock/textures/item/native/", ".png").size());
        for (final String path : output.files("assets/viabedrock/textures/item/native/", ".png")) {
            assertEquals(0xFF774411, output.getImage(path).getImage().getRGB(7, 6));
        }
    }

    @Test
    void appliesSingleBedAtlasOverridesToEveryColorAndIndexesCustomIconVariants() {
        final var builtin = beds(16);
        final var scalar = imagePack("textures/items/shared_bed", 0xFF336688);
        scalar.content().putString("textures/item_texture.json",
                "{\"texture_data\":{\"bed\":{\"textures\":\"textures/items/shared_bed\"}}}");
        final var shared = convert(new ResourcePackStorage(List.of(scalar), List.of(builtin)));
        assertEquals(16, shared.files("assets/minecraft/items/", ".json").size());
        for (final String path : shared.files("assets/viabedrock/textures/item/native/", ".png")) {
            assertEquals(0xFF336688, shared.getImage(path).getImage().getRGB(7, 6));
        }
        final var custom = beds(16);
        final var atlas = custom.content().getJson("textures/item_texture.json");
        final var data = atlas.getAsJsonObject("texture_data");
        data.add("server_beds", data.remove("bed"));
        custom.content().putJson("textures/item_texture.json", atlas);
        custom.content().putString("items/bed.json",
                "{\"minecraft:item\":{\"description\":{\"identifier\":\"minecraft:bed\"},"
                        + "\"components\":{\"minecraft:icon\":\"server_beds\"}}}");
        final var indexed = convert(new ResourcePackStorage(List.of(custom), List.of(builtin)));
        assertEquals(16, indexed.files("assets/minecraft/items/", ".json").size());
        assertEquals(0xFF110000, indexed.getImage("assets/viabedrock/textures/item/native/white_bed.png").getImage().getRGB(7, 6));
        assertEquals(0xFF11000E, indexed.getImage("assets/viabedrock/textures/item/native/red_bed.png").getImage().getRGB(7, 6));
        assertEquals(0xFF11000F, indexed.getImage("assets/viabedrock/textures/item/native/black_bed.png").getImage().getRGB(7, 6));
    }

    @Test
    void leavesMissingBedVariantsUnchangedAndRespectsFailedOverridePrecedence() {
        final var nativePack = beds(2);
        final var override = imagePack("textures/items/bed_0", 0xFF446688);
        override.content().putPngImage("textures/items/bed_0.png", new BufferedImage(1025, 16, BufferedImage.TYPE_INT_ARGB));
        final var output = convert(new ResourcePackStorage(List.of(override, nativePack)));
        assertEquals(1, output.files("assets/minecraft/items/", ".json").size());
        assertTrue(output.contains("assets/minecraft/items/orange_bed.json"));
    }

    @Test
    void grassBlockIconUsesTheUntintedCarriedTopOnlyInTheGui() {
        final var builtin = imagePack("textures/blocks/grass_carried", 0xFF4E772A);
        builtin.content().putString("textures/terrain_texture.json",
                "{\"texture_data\":{\"grass_carried_top\":{\"textures\":\"textures/blocks/grass_carried\"}}}");
        final var output = convert(new ResourcePackStorage(List.of(), List.of(builtin)));
        final var select = output.getJson("assets/minecraft/items/grass_block.json").getAsJsonObject("model");
        assertEquals("minecraft:display_context", select.get("property").getAsString());
        final var gui = select.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertEquals("gui", gui.get("when").getAsString());
        final var model = output.getJson("assets/viabedrock/models/"
                + gui.getAsJsonObject("model").get("model").getAsString().substring("viabedrock:".length()) + ".json");
        final var elements = model.getAsJsonArray("elements");
        final var up = elements.get(0).getAsJsonObject().getAsJsonObject("faces").getAsJsonObject("up");
        assertFalse(up.has("tintindex"));
        final String top = model.getAsJsonObject("textures").get(up.get("texture").getAsString().substring(1)).getAsString();
        assertEquals(0xFF4E772A, output.getImage("assets/viabedrock/textures/" + top.substring("viabedrock:".length()) + ".png")
                .getImage().getRGB(7, 6));
        // The side overlay keeps Java's grass tint, which already matches native.
        assertEquals(0, elements.get(1).getAsJsonObject().getAsJsonObject("faces").getAsJsonObject("north").get("tintindex").getAsInt());
        assertEquals("minecraft:grass", gui.getAsJsonObject("model").getAsJsonArray("tints").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("minecraft:block/grass_block", select.getAsJsonObject("fallback").get("model").getAsString());
        assertFalse(convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))))
                .contains("assets/minecraft/items/grass_block.json"));
    }

    @Test
    void foliageIconsUseUntintedCarriedTexturesOnlyInTheGui() {
        final var builtin = imagePack("textures/blocks/leaves_oak_carried", 0xFF26650A);
        builtin.content().put("textures/blocks/vine_carried.png", builtin.content().get("textures/blocks/leaves_oak_carried.png"));
        builtin.content().putString("textures/terrain_texture.json", """
                {"texture_data":{
                  "oak_leaves_carried":{"textures":["textures/blocks/leaves_oak_carried","textures/blocks/leaves_oak_carried"]},
                  "vine_carried":{"textures":"textures/blocks/vine_carried"}}}
                """);
        final var output = convert(new ResourcePackStorage(List.of(), List.of(builtin)));

        final var leaves = output.getJson("assets/minecraft/items/oak_leaves.json").getAsJsonObject("model");
        final var leavesGui = leaves.getAsJsonArray("cases").get(0).getAsJsonObject().getAsJsonObject("model");
        assertFalse(leavesGui.has("tints"));
        final var cube = output.getJson("assets/viabedrock/models/" + leavesGui.get("model").getAsString().substring("viabedrock:".length()) + ".json");
        final String all = cube.getAsJsonObject("textures").get("all").getAsString();
        assertEquals(0xFF26650A, output.getImage("assets/viabedrock/textures/" + all.substring("viabedrock:".length()) + ".png")
                .getImage().getRGB(7, 6));
        // Held, dropped and framed leaves keep Java's model and foliage tint.
        final var fallback = leaves.getAsJsonObject("fallback");
        assertEquals("minecraft:block/oak_leaves", fallback.get("model").getAsString());
        assertEquals(-12012264, fallback.getAsJsonArray("tints").get(0).getAsJsonObject().get("value").getAsInt());

        final var vineGui = output.getJson("assets/minecraft/items/vine.json").getAsJsonObject("model")
                .getAsJsonArray("cases").get(0).getAsJsonObject().getAsJsonObject("model");
        assertFalse(vineGui.has("tints"));
        assertEquals("minecraft:item/generated", output.getJson("assets/viabedrock/models/"
                + vineGui.get("model").getAsString().substring("viabedrock:".length()) + ".json").get("parent").getAsString());
        // Items without a carried texture in the pack keep Java's definition.
        assertFalse(output.contains("assets/minecraft/items/spruce_leaves.json"));
    }

    @Test
    void preservesIndexedGlassColorsAndOnlyChangesTheirInventoryPose() {
        final var builtin = glassPanes();
        final var output = convert(new ResourcePackStorage(List.of(), List.of(builtin)));
        assertEquals(17, output.files("assets/minecraft/items/", ".json").size());
        assertTrue(output.files("assets/minecraft/models/block/", ".json").isEmpty());
        for (final String path : output.files("assets/viabedrock/models/item/native/", ".json")) {
            final var model = output.getJson(path);
            assertEquals(1, model.getAsJsonObject("display").size());
            final var gui = model.getAsJsonObject("display").getAsJsonObject("gui");
            assertEquals(30, gui.getAsJsonArray("rotation").get(0).getAsInt());
            assertEquals(225, gui.getAsJsonArray("rotation").get(1).getAsInt());
            assertEquals(0.75F, gui.getAsJsonArray("scale").get(0).getAsFloat());
        }
        final var colors = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
                "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");
        for (int index = 0; index < colors.size(); index++) {
            assertEquals(0xFF220000 | index, output.getImage("assets/viabedrock/textures/item/native/"
                    + colors.get(index) + "_stained_glass_pane.png").getImage().getRGB(7, 6));
        }
        final var override = imagePack("textures/items/shared_glass", 0xFF446688);
        override.content().putString("textures/terrain_texture.json",
                "{\"texture_data\":{\"stained_glass\":{\"textures\":\"textures/items/shared_glass\"}}}");
        final var overridden = convert(new ResourcePackStorage(List.of(override), List.of(builtin)));
        for (final String color : colors) {
            assertEquals(0xFF446688, overridden.getImage("assets/viabedrock/textures/item/native/"
                    + color + "_stained_glass_pane.png").getImage().getRGB(7, 6));
        }
    }

    @Test
    void preservesServerPaneIconComponentsAboveNativeTerrainSprites() {
        final var override = imagePack("textures/items/server_pane", 0xFF557799);
        override.content().putString("textures/item_texture.json",
                "{\"texture_data\":{\"server_icon\":{\"textures\":\"textures/items/server_pane\"}}}");
        for (final String identifier : List.of("glass_pane", "stained_glass_pane")) {
            override.content().putString("items/" + identifier + ".json",
                    "{\"minecraft:item\":{\"description\":{\"identifier\":\"minecraft:" + identifier
                            + "\"},\"components\":{\"minecraft:icon\":\"server_icon\"}}}");
        }
        final var output = convert(new ResourcePackStorage(List.of(override), List.of(glassPanes())));
        assertEquals(17, output.files("assets/minecraft/items/", ".json").size());
        for (final String path : output.files("assets/viabedrock/textures/item/native/", ".png")) {
            assertEquals(0xFF557799, output.getImage(path).getImage().getRGB(7, 6));
        }
        for (final String path : output.files("assets/viabedrock/models/item/native/", ".json")) {
            assertFalse(output.getJson(path).has("display"));
        }
    }

    @Test
    void blockShapeIconsUseNativeGeometryAndPoseOnlyInTheGui() {
        final var output = convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))), List.of(
                "minecraft:oak_stairs", "minecraft:waxed_cut_copper_slab", "minecraft:oak_trapdoor", "minecraft:oak_fence",
                "minecraft:oak_fence_gate", "minecraft:bamboo_fence", "minecraft:stone"));
        assertEquals(4, output.files("assets/minecraft/items/", ".json").size());

        final var stairs = output.getJson("assets/minecraft/items/oak_stairs.json").getAsJsonObject("model");
        assertEquals("minecraft:block/oak_stairs", stairs.getAsJsonObject("fallback").get("model").getAsString());
        final var gui = stairs.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertEquals("gui", gui.get("when").getAsString());
        final var model = output.getJson("assets/viabedrock/models/item/native/shape/oak_stairs.json");
        assertEquals("minecraft:block/oak_stairs", model.get("parent").getAsString());
        assertEquals(List.of(30F, 45F, 0F), floats(model.getAsJsonObject("display").getAsJsonObject("gui").getAsJsonArray("rotation")));
        // Native's upper step covers the north half; Java's item model puts it on the east half.
        final var upper = model.getAsJsonArray("elements").get(1).getAsJsonObject();
        assertEquals(List.of(0F, 8F, 0F), floats(upper.getAsJsonArray("from")));
        assertEquals(List.of(16F, 16F, 8F), floats(upper.getAsJsonArray("to")));
        assertEquals(List.of(0F, 0F, 16F, 8F), floats(upper.getAsJsonObject("faces").getAsJsonObject("south").getAsJsonArray("uv")));

        assertEquals("minecraft:block/cut_copper_slab", output.getJson("assets/minecraft/items/waxed_cut_copper_slab.json")
                .getAsJsonObject("model").getAsJsonObject("fallback").get("model").getAsString());
        assertFalse(output.getJson("assets/viabedrock/models/item/native/shape/waxed_cut_copper_slab.json").has("elements"));

        final var trapdoor = output.getJson("assets/viabedrock/models/item/native/shape/oak_trapdoor.json");
        assertEquals("minecraft:block/oak_trapdoor_bottom", trapdoor.get("parent").getAsString());
        assertEquals(List.of(16F, 3F, 0F, 0F), floats(trapdoor.getAsJsonArray("elements").get(0).getAsJsonObject()
                .getAsJsonObject("faces").getAsJsonObject("west").getAsJsonArray("uv")));

        final var fence = output.getJson("assets/viabedrock/models/item/native/shape/oak_fence.json");
        assertEquals("minecraft:block/oak_fence_inventory", fence.get("parent").getAsString());
        // The bar end past the post samples the wrapped texture column instead of leaving 0..16.
        final var barEnd = fence.getAsJsonArray("elements").get(2).getAsJsonObject();
        assertEquals(List.of(7F, 5F, -2F), floats(barEnd.getAsJsonArray("from")));
        assertEquals(List.of(14F, 9F, 16F, 11F), floats(barEnd.getAsJsonObject("faces").getAsJsonObject("west").getAsJsonArray("uv")));
    }

    @Test
    void fullBlockIconsShowTheNativeBlockFacingSouthOnlyInTheGui() {
        final var output = convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))), List.of(
                "minecraft:barrel", "minecraft:fletching_table", "minecraft:light_gray_glazed_terracotta", "minecraft:furnace"));
        assertEquals(3, output.files("assets/minecraft/items/", ".json").size());
        assertEquals("minecraft:block/barrel", output.getJson("assets/minecraft/items/barrel.json").getAsJsonObject("model")
                .getAsJsonObject("fallback").get("model").getAsString());

        final var barrel = output.getJson("assets/viabedrock/models/item/native/shape/barrel.json");
        final var gui = barrel.getAsJsonObject("display").getAsJsonObject("gui");
        assertEquals(List.of(30F, 45F, 0F), floats(gui.getAsJsonArray("rotation")));
        assertEquals(List.of(0F, 0F, 0F), floats(gui.getAsJsonArray("translation")));
        final var faces = barrel.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        // The view shows only the top, west and south faces; the barrel's top faces south.
        assertEquals(List.of("up", "west", "south"), new ArrayList<>(faces.keySet()));
        assertEquals("#top", faces.getAsJsonObject("south").get("texture").getAsString());
        assertEquals(180, faces.getAsJsonObject("up").get("rotation").getAsInt());
        assertEquals(90, faces.getAsJsonObject("west").get("rotation").getAsInt());

        final var fletching = output.getJson("assets/viabedrock/models/item/native/shape/fletching_table.json")
                .getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        assertEquals("#north", fletching.getAsJsonObject("west").get("texture").getAsString());
        assertEquals("#east", fletching.getAsJsonObject("south").get("texture").getAsString());
        final var terracotta = output.getJson("assets/viabedrock/models/item/native/shape/light_gray_glazed_terracotta.json");
        assertEquals("minecraft:block/light_gray_glazed_terracotta", terracotta.get("parent").getAsString());
        assertEquals(270, terracotta.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces")
                .getAsJsonObject("up").get("rotation").getAsInt());
    }

    @Test
    void dedicatedShapeIconsShowJavaBlockModelsInTheNativeViewOnlyInTheGui() {
        final var output = convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))), List.of(
                "minecraft:chipped_anvil", "minecraft:end_portal_frame"));
        // The end portal frame keeps Java's own view, so only the anvil changes.
        assertEquals(1, output.files("assets/minecraft/items/", ".json").size());
        assertEquals("minecraft:block/chipped_anvil", output.getJson("assets/minecraft/items/chipped_anvil.json")
                .getAsJsonObject("model").getAsJsonObject("fallback").get("model").getAsString());

        final var anvil = output.getJson("assets/viabedrock/models/item/native/shape/chipped_anvil.json");
        assertEquals("minecraft:block/chipped_anvil", anvil.get("parent").getAsString());
        assertFalse(anvil.has("elements"));
        final var gui = anvil.getAsJsonObject("display").getAsJsonObject("gui");
        assertEquals(List.of(30F, 45F, 0F), floats(gui.getAsJsonArray("rotation")));
        assertEquals(List.of(0F, 0F, 0F), floats(gui.getAsJsonArray("translation")));
    }

    @Test
    void lecternScaffoldingAndSculkSensorIconsDrawTheNativeTessellatorMeshes() {
        final var output = convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))), List.of(
                "minecraft:lectern", "minecraft:scaffolding", "minecraft:sculk_sensor", "minecraft:calibrated_sculk_sensor"));
        assertEquals(4, output.files("assets/minecraft/items/", ".json").size());

        // The default lectern faces south: its front is on the south side and the board rises toward the north.
        final var lectern = output.getJson("assets/viabedrock/models/item/native/shape/lectern.json");
        assertEquals(List.of(0.625F, 0.625F, 0.625F), floats(lectern.getAsJsonObject("display").getAsJsonObject("gui").getAsJsonArray("scale")));
        final var lecternElements = lectern.getAsJsonArray("elements");
        final var post = lecternElements.get(1).getAsJsonObject().getAsJsonObject("faces").getAsJsonObject("south");
        assertEquals("#front", post.get("texture").getAsString());
        assertEquals(List.of(0F, 0F, 8F, 13F), floats(post.getAsJsonArray("uv")));
        final var board = lecternElements.get(2).getAsJsonObject();
        assertEquals(List.of(0.1F, 11F, 1F), floats(board.getAsJsonArray("from")));
        assertEquals(22.5F, board.getAsJsonObject("rotation").get("angle").getAsFloat());
        assertEquals(List.of(8F, 7F, 9F), floats(board.getAsJsonObject("rotation").getAsJsonArray("origin")));

        // Four posts, four bars at the top, four at the bottom and a 12 by 12 top plate.
        final var scaffolding = output.getJson("assets/viabedrock/models/item/native/shape/scaffolding.json").getAsJsonArray("elements");
        assertEquals(13, scaffolding.size());
        final var westTopBar = scaffolding.get(6).getAsJsonObject();
        assertEquals(List.of(0F, 14F, 2F), floats(westTopBar.getAsJsonArray("from")));
        assertEquals(List.of(14F, 0F, 2F, 2F), floats(westTopBar.getAsJsonObject("faces").getAsJsonObject("west").getAsJsonArray("uv")));
        final var southBottomBar = scaffolding.get(8).getAsJsonObject();
        assertEquals(List.of(2F, 0F, 14F), floats(southBottomBar.getAsJsonArray("from")));
        assertEquals(List.of(2F, 14F, 14F, 16F), floats(southBottomBar.getAsJsonObject("faces").getAsJsonObject("south").getAsJsonArray("uv")));
        assertEquals(List.of(2F, 15.936F, 2F), floats(scaffolding.get(12).getAsJsonObject().getAsJsonArray("from")));

        // Each tendril shows the whole texture on a plane 0.72 blocks across, u 0 at its west end, at the east face shade.
        final var sensor = output.getJson("assets/viabedrock/models/item/native/shape/sculk_sensor.json").getAsJsonArray("elements");
        assertEquals(5, sensor.size());
        final var northWest = sensor.get(1).getAsJsonObject();
        assertEquals(45F, northWest.getAsJsonObject("rotation").get("angle").getAsFloat());
        assertEquals(-5.146F, floats(northWest.getAsJsonArray("from")).get(0), 0.001F);
        assertEquals(List.of(0F, 0F, 16F, 16F), floats(northWest.getAsJsonObject("faces").getAsJsonObject("south").getAsJsonArray("uv")));
        assertEquals("east", northWest.get("shade_direction_override").getAsString());
        final var calibratedModel = output.getJson("assets/viabedrock/models/item/native/shape/calibrated_sculk_sensor.json");
        assertEquals("side", calibratedModel.get("gui_light").getAsString());
        final var calibrated = calibratedModel.getAsJsonArray("elements");
        assertEquals(7, calibrated.size());
        assertEquals("#calibrated_side", calibrated.get(0).getAsJsonObject().getAsJsonObject("faces").getAsJsonObject("south")
                .get("texture").getAsString());
        final var amethyst = calibrated.get(3).getAsJsonObject();
        assertEquals("#amethyst", amethyst.getAsJsonObject("faces").getAsJsonObject("south").get("texture").getAsString());
        assertEquals("up", amethyst.get("shade_direction_override").getAsString());
    }

    @Test
    void composterAndDragonEggIconsDrawTheNativeTessellatorMeshes() {
        final var output = convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))), List.of(
                "minecraft:composter", "minecraft:dragon_egg"));
        assertEquals("minecraft:block/composter", output.getJson("assets/minecraft/items/composter.json")
                .getAsJsonObject("model").getAsJsonObject("fallback").get("model").getAsString());

        final var composter = output.getJson("assets/viabedrock/models/item/native/shape/composter.json").getAsJsonArray("elements");
        // A full cube whose see-through top shows the walls' inner faces and the bottom texture 2 units up.
        final var cube = composter.get(0).getAsJsonObject();
        assertEquals(List.of(16F, 16F, 16F), floats(cube.getAsJsonArray("to")));
        assertEquals("#top", cube.getAsJsonObject("faces").getAsJsonObject("up").get("texture").getAsString());
        // Native leaves the inner faces unshaded, like the top.
        final var innerWall = composter.get(1).getAsJsonObject();
        assertEquals(List.of("south"), new ArrayList<>(innerWall.getAsJsonObject("faces").keySet()));
        assertEquals("up", innerWall.get("shade_direction_override").getAsString());
        assertFalse(cube.has("shade_direction_override"));
        final var floor = composter.get(5).getAsJsonObject();
        assertEquals(List.of(14F, 2F, 14F), floats(floor.getAsJsonArray("to")));
        assertEquals("#bottom", floor.getAsJsonObject("faces").getAsJsonObject("up").get("texture").getAsString());

        final var egg = output.getJson("assets/viabedrock/models/item/native/shape/dragon_egg.json");
        assertEquals(List.of(0F, 0F, 0F), floats(egg.getAsJsonObject("display").getAsJsonObject("gui").getAsJsonArray("translation")));
        final var layers = egg.getAsJsonArray("elements");
        assertEquals(8, layers.size());
        // The top layer samples texture row 0 at its position, where Java's model samples row 15.
        assertEquals(List.of(6F, 0F, 10F, 1F), floats(layers.get(0).getAsJsonObject().getAsJsonObject("faces")
                .getAsJsonObject("south").getAsJsonArray("uv")));
        assertEquals(List.of(3F, 0F, 3F), floats(layers.get(7).getAsJsonObject().getAsJsonArray("from")));
    }

    @Test
    void wallIconsDrawTheNativeTwoPostSection() {
        final var output = convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))), List.of("minecraft:cobblestone_wall"));
        final var wall = output.getJson("assets/viabedrock/models/item/native/shape/cobblestone_wall.json");
        assertEquals("minecraft:block/cobblestone_wall_inventory", wall.get("parent").getAsString());
        final var elements = wall.getAsJsonArray("elements");
        final var east = elements.get(1).getAsJsonObject();
        assertEquals(List.of(12F, 0F, 4F), floats(east.getAsJsonArray("from")));
        assertEquals(List.of(20F, 16F, 12F), floats(east.getAsJsonArray("to")));
        // Both posts show texture columns 0 to 8.
        assertEquals(List.of(0F, 0F, 8F, 16F), floats(east.getAsJsonObject("faces").getAsJsonObject("south").getAsJsonArray("uv")));
        assertEquals(List.of(12F, 13F, 11F), floats(elements.get(2).getAsJsonObject().getAsJsonArray("to")));
    }

    @Test
    void bannerIconsKeepTheirColorOnTheNativeGuiPose() {
        final var output = convert(new ResourcePackStorage(List.of(), List.of(pack(0xFF112233))), List.of(
                "minecraft:red_banner", "minecraft:light_blue_banner"));
        final var red = output.getJson("assets/minecraft/items/red_banner.json").getAsJsonObject("model");
        assertEquals("viabedrock:item/native/banner", red.get("base").getAsString());
        assertEquals("red", red.getAsJsonObject("model").get("color").getAsString());
        assertEquals("light_blue", output.getJson("assets/minecraft/items/light_blue_banner.json").getAsJsonObject("model")
                .getAsJsonObject("model").get("color").getAsString());
        final var model = output.getJson("assets/viabedrock/models/item/native/banner.json");
        assertEquals("minecraft:item/template_banner", model.get("parent").getAsString());
        assertEquals(List.of(22F, 28F, 0F), floats(model.getAsJsonObject("display").getAsJsonObject("gui").getAsJsonArray("rotation")));
        assertEquals(1, model.getAsJsonObject("display").size());
    }

    @Test
    void mobHeadIconsDrawTheUnlitNativeHeadBoxOnlyInTheGui() {
        final var builtin = imagePack("textures/entity/skeleton/skeleton", 0xFF445566);
        builtin.content().putPngImage("textures/entity/zombie/zombie.png", new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
        final var output = convert(new ResourcePackStorage(List.of(), List.of(builtin)));
        final var select = output.getJson("assets/minecraft/items/skeleton_skull.json").getAsJsonObject("model");
        assertEquals("skeleton", select.getAsJsonObject("fallback").getAsJsonObject("model").get("kind").getAsString());
        assertEquals("gui", select.getAsJsonArray("cases").get(0).getAsJsonObject().get("when").getAsString());
        final var skull = output.getJson("assets/viabedrock/models/item/native/skeleton_skull.json");
        assertEquals("front", skull.get("gui_light").getAsString());
        assertEquals(List.of(30F, 40F, 0F), floats(skull.getAsJsonObject("display").getAsJsonObject("gui").getAsJsonArray("rotation")));
        // The 16x16 imagePack texture stands in for a 64x32 sheet; the face region (8, 8)-(16, 16) faces south.
        final var faces = skull.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        assertEquals(List.of(8F, 8F, 16F, 16F), floats(faces.getAsJsonObject("south").getAsJsonArray("uv")));
        // A 64x64 zombie sheet keeps the same texels, at half the V scale.
        final var zombie = output.getJson("assets/viabedrock/models/item/native/zombie_head.json").getAsJsonArray("elements")
                .get(0).getAsJsonObject().getAsJsonObject("faces");
        assertEquals(List.of(2F, 2F, 4F, 4F), floats(zombie.getAsJsonObject("south").getAsJsonArray("uv")));
        assertFalse(output.contains("assets/minecraft/items/creeper_head.json"));
    }

    private static Content convert(final ResourcePackStorage storage) {
        return convert(storage, List.of());
    }

    private static Content convert(final ResourcePackStorage storage, final List<String> javaItems) {
        return VanillaBlockVisualResourceRewriter.convert(storage, javaItems);
    }

    private static List<Float> floats(final JsonArray array) {
        final List<Float> values = new ArrayList<>();
        array.forEach(value -> values.add(value.getAsFloat()));
        return values;
    }

    private static ResourcePack glassPanes() {
        final var base = beds(16);
        final var content = new InMemoryContent();
        content.put("manifest.json", base.content().get("manifest.json"));
        final var variants = new JsonArray();
        for (int index = 0; index < 16; index++) {
            final String path = "textures/blocks/glass_" + index;
            variants.add(path);
            final var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(7, 6, 0xFF220000 | index);
            content.putPngImage(path + ".png", image);
        }
        content.put("textures/blocks/glass.png", content.get("textures/blocks/glass_0.png"));
        final var glass = new JsonObject();
        glass.addProperty("textures", "textures/blocks/glass");
        final var stained = new JsonObject();
        stained.add("textures", variants);
        final var data = new JsonObject();
        data.add("glass", glass);
        data.add("stained_glass", stained);
        final var atlas = new JsonObject();
        atlas.add("texture_data", data);
        content.putJson("textures/terrain_texture.json", atlas);
        return new ResourcePack(content);
    }

    private static ResourcePack beds(final int count) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final var atlas = new JsonObject();
        final var textures = new JsonArray();
        for (int index = 0; index < count; index++) {
            final String path = "textures/items/bed_" + index;
            textures.add(path);
            final var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(7, 6, 0xFF110000 | index);
            content.putPngImage(path + ".png", image);
        }
        final var bed = new JsonObject();
        bed.add("textures", textures);
        final var data = new JsonObject();
        data.add("bed", bed);
        atlas.add("texture_data", data);
        content.putJson("textures/item_texture.json", atlas);
        return new ResourcePack(content);
    }

    private static ResourcePack imagePack(final String path, final int color) {
        final var pack = pack(color);
        final var content = new InMemoryContent();
        content.put("manifest.json", pack.content().get("manifest.json"));
        content.put(path + ".png", pack.content().get("textures/blocks/redstone_torch_on.png"));
        return new ResourcePack(content);
    }

    private static ResourcePack pack(final int color) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(7, 6, color);
        content.putPngImage("textures/blocks/redstone_torch_on.png", image);
        return new ResourcePack(content);
    }

}
