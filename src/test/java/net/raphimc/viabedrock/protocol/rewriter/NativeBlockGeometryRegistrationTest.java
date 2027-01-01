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
package net.raphimc.viabedrock.protocol.rewriter;

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.api.util.BlockStateHasher;
import net.raphimc.viabedrock.api.model.BlockState;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.ResourcePackFixtures;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.model.BlockProperties;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeBlockGeometryRegistrationTest {

    @Test
    void customWaterDisplacementFollowsTheResolvedPermutationWithoutVisualResources() throws Exception {
        final var air = BlockState.fromString("minecraft:air");
        final var update = BlockState.fromString("minecraft:info_update");
        final var javaStates = HashBiMap.<BlockState, Integer>create();
        javaStates.put(air, 0);
        javaStates.put(update, 1);
        try (var via = mockStatic(ViaBedrock.class);
             var overrides = new MappingOverrides()) {
            overrides.setAll(Map.of("bedrockBlockStates", Set.of(nativeState("minecraft:air"), nativeState("minecraft:info_update")),
                    "dataDrivenBedrockBlocks", Set.of(), "javaBlockStates", javaStates,
                    "bedrockToJavaBlockStates", Map.of(BedrockBlockState.AIR, air, BedrockBlockState.INFO_UPDATE, update),
                    "bedrockCustomBlockTags", Map.of(), "bedrockLegacyBlocks", HashBiMap.<String, Integer>create(),
                    "bedrockLegacyBlockStates", new Int2ObjectOpenHashMap<BedrockBlockState>()));
            final var platform = mock(ViaBedrockPlatform.class);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            overrides.set("waterDisplacingBlocks", Set.of("minecraft:stone"));
            final var toggle = tile("probe:toggle", 60001, "opaque");
            final var property = new CompoundTag();
            property.putString("name", "probe:variant");
            property.put("enum", new ListTag<>(List.of(new IntTag(0), new IntTag(1))));
            toggle.properties().put("properties", new ListTag<>(List.of(property)));
            final var permutation = new CompoundTag();
            permutation.putString("condition", "q.block_state('probe:variant') == 1");
            permutation.put("components", liquid("blocking", true));
            toggle.properties().put("permutations", new ListTag<>(List.of(permutation)));
            final var open = tile("probe:open", 60002, "opaque");
            open.properties().put("components", liquid("no_reaction", false));
            final var rewriter = new BlockStateRewriter(new BlockProperties[]{toggle, open}, true, new ResourcePackStorage(List.of()));
            final int sealed = rewriter.bedrockId(BlockState.fromString("probe:toggle[probe:variant=0]"));
            final int hollow = rewriter.bedrockId(BlockState.fromString("probe:toggle[probe:variant=1]"));
            final int permeable = rewriter.bedrockId(BlockState.fromString("probe:open"));
            assertTrue(rewriter.displacesWater(sealed));
            assertFalse(rewriter.displacesWater(hollow));
            assertFalse(rewriter.displacesWater(permeable));
            assertFalse(rewriter.canContainWater(sealed));
            assertTrue(rewriter.canContainWater(hollow));
            assertFalse(rewriter.canContainWater(permeable));
        }
    }

    private static CompoundTag liquid(final String reaction, final boolean canContain) {
        final var rule = new CompoundTag();
        rule.putString("liquidType", "water");
        rule.putString("onLiquidTouches", reaction);
        rule.putByte("canContainLiquid", (byte) (canContain ? 1 : 0));
        final var detection = new CompoundTag();
        detection.put("detectionRules", new ListTag<>(List.of(rule)));
        final var components = new CompoundTag();
        components.put("minecraft:liquid_detection", detection);
        return components;
    }

    @Test
    void keepsOpaqueAndCutoutFacesDistinctWhileSharingIdenticalBlocks() throws Exception {
        final var air = BlockState.fromString("minecraft:air");
        final var update = BlockState.fromString("minecraft:info_update");
        final var javaStates = HashBiMap.<BlockState, Integer>create();
        javaStates.put(air, 0);
        javaStates.put(update, 1);
        for (int note = 1; note <= 3; note++) {
            javaStates.put(BlockState.fromString("minecraft:note_block[instrument=harp,note=" + note + ",powered=false]"), note + 1);
        }
        final var content = new InMemoryContent();
        content.putString("manifest.json", """
                {"format_version":3,"header":{"uuid":"d916474f-ee0a-455b-9a67-3a8b8c23756f","version":"1.0.0","name":"test"}}
                """);
        content.putString("textures/terrain_texture.json", """
                {"texture_data":{"tile":{"textures":"textures/blocks/tile"}}}
                """);
        final var pixels = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        pixels.setRGB(0, 0, 0xFFFFFFFF);
        content.putPngImage("textures/blocks/tile.png", pixels);
        try (var via = mockStatic(ViaBedrock.class);
             var overrides = new MappingOverrides()) {
            overrides.setAll(Map.of("bedrockBlockStates", Set.of(nativeState("minecraft:air"), nativeState("minecraft:info_update")),
                    "dataDrivenBedrockBlocks", Set.of(), "javaBlockStates", javaStates,
                    "bedrockToJavaBlockStates", Map.of(BedrockBlockState.AIR, air, BedrockBlockState.INFO_UPDATE, update),
                    "bedrockCustomBlockTags", Map.of(), "bedrockLegacyBlocks", HashBiMap.<String, Integer>create(),
                    "bedrockLegacyBlockStates", new Int2ObjectOpenHashMap<BedrockBlockState>()));
            final var platform = mock(ViaBedrockPlatform.class);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            final var storage = new ResourcePackStorage(List.of(new ResourcePack(content)));
            storage.offerToJavaClient();
            final var rewriter = new BlockStateRewriter(new BlockProperties[]{
                    tile("probe:cutout", 60001, "alpha_test_single_sided"), tile("probe:solid", 60002, "opaque"),
                    tile("probe:twin", 60003, "alpha_test_single_sided")}, true, storage);
            final int cutout = rewriter.javaId(rewriter.bedrockId(BlockState.fromString("probe:cutout")));
            final int solid = rewriter.javaId(rewriter.bedrockId(BlockState.fromString("probe:solid")));
            assertNotEquals(cutout, solid);
            assertEquals(cutout, rewriter.javaId(rewriter.bedrockId(BlockState.fromString("probe:twin"))));
            assertEquals("opaque", storage.getCustomBlockVisuals().get(solid).textureRenderMethods().get("north"));
            assertEquals("alpha_test_single_sided", storage.getCustomBlockVisuals().get(cutout).textureRenderMethods().get("north"));
        }
    }

    private static BlockProperties tile(final String name, final int id, final String northMethod) {
        final var properties = new CompoundTag();
        final var vanilla = new CompoundTag();
        vanilla.putInt("block_id", id);
        properties.put("vanilla_block_data", vanilla);
        properties.put("menu_category", new CompoundTag());
        final var components = new CompoundTag();
        final var geometry = new CompoundTag();
        geometry.putString("identifier", "minecraft:geometry.full_block");
        components.put("minecraft:geometry", geometry);
        final var materials = new CompoundTag();
        for (final String face : List.of("*", "north")) {
            final var material = new CompoundTag();
            material.putString("texture", "tile");
            material.putString("render_method", face.equals("*") ? "alpha_test_single_sided" : northMethod);
            materials.put(face, material);
        }
        components.put("minecraft:material_instances", materials);
        properties.put("components", components);
        return new BlockProperties(name, properties);
    }

    @Test
    void retainsBoundsWhenVisualsAreUnavailableAndLeavesRecognizedClassesUnknown() throws Exception {
        final var air = BlockState.fromString("minecraft:air");
        final var update = BlockState.fromString("minecraft:info_update");
        final var stone = nativeState("minecraft:stone");
        final var lectern = nativeState("minecraft:lectern");
        final var poppy = nativeState("minecraft:poppy");
        final var fence = nativeState("minecraft:oak_fence");
        final var lower = nativeState("minecraft:cut_copper_slab", "bottom");
        final var upper = nativeState("minecraft:waxed_oxidized_cut_copper_slab", "top");
        final var doubled = nativeState("minecraft:waxed_weathered_double_cut_copper_slab", "top");
        final var javaStates = HashBiMap.<BlockState, Integer>create();
        javaStates.put(air, 0);
        javaStates.put(update, 1);
        javaStates.put(BlockState.fromString("minecraft:note_block[instrument=harp,note=1,powered=false]"), 2);
        final Map<String, Object> values = Map.of("bedrockBlockStates", Set.of(nativeState("minecraft:air"), nativeState("minecraft:info_update"), lower, upper, doubled, stone, lectern, poppy, fence),
                "dataDrivenBedrockBlocks", Set.of(), "javaBlockStates", javaStates,
                "bedrockToJavaBlockStates", Map.of(BedrockBlockState.AIR, air, BedrockBlockState.INFO_UPDATE, update, lower, update, upper, update, doubled, update, stone, update, lectern, update, poppy, update, fence, update),
                "bedrockCustomBlockTags", Map.of(), "bedrockLegacyBlocks", HashBiMap.<String, Integer>create(),
                "bedrockLegacyBlockStates", new Int2ObjectOpenHashMap<BedrockBlockState>());
        try (var via = mockStatic(ViaBedrock.class);
             var overrides = new MappingOverrides()) {
            overrides.setAll(values);
            final var platform = mock(ViaBedrockPlatform.class);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            for (final boolean accepted : new boolean[]{false, true}) {
                final var storage = ResourcePackFixtures.storage(List.of());
                when(storage.isOfferedToJavaClient()).thenReturn(accepted);
                final var rewriter = new BlockStateRewriter(new BlockProperties[]{definition("probe:shape", "probe:no_match"),
                        definition("probe:slab", "slab_block")}, true, storage);
                final var physical = rewriter.blockGeometry(rewriter.bedrockId(BlockState.fromString("probe:shape")));
                assertNotNull(physical);
                assertEquals(0.6F, rewriter.blockFriction(rewriter.bedrockId(BlockState.fromString("probe:shape"))));
                assertEquals(new CustomBlockVisual.Box(-16.875, -63.9375, 93.25, -16.625, -63.4375, 93.875),
                        physical.primaryBoundsAt(-17, -64, 93));
                assertNull(rewriter.blockGeometry(rewriter.bedrockId(BlockState.fromString("probe:slab"))));
                assertTrue(rewriter.blockGeometry(rewriter.bedrockId(BedrockBlockState.AIR)).collisionBoxes().isEmpty());
                assertNull(rewriter.blockGeometry(Integer.MAX_VALUE));
                assertNotNull(rewriter.blockGeometry(rewriter.bedrockId(stone)));
                assertEquals(new CustomBlockVisual.Box(-17, -64, 93, -16, -63, 94),
                        rewriter.blockGeometry(rewriter.bedrockId(stone)).primaryBoundsAt(-17, -64, 93));
                assertEquals(0.9F, rewriter.blockGeometry(rewriter.bedrockId(lectern)).primaryBoundsAt(0, 0, 0).maxY());
                assertTrue(rewriter.blockGeometry(rewriter.bedrockId(poppy)).collisionBoxes().isEmpty());
                assertNull(rewriter.blockGeometry(rewriter.bedrockId(fence)));
                assertEquals(new CustomBlockVisual.Box(-17, -64, 93, -16, -63.5, 94),
                        rewriter.blockGeometry(rewriter.bedrockId(lower)).primaryBoundsAt(-17, -64, 93));
                assertEquals(new CustomBlockVisual.Box(-17, -63.5, 93, -16, -63, 94),
                        rewriter.blockGeometry(rewriter.bedrockId(upper)).primaryBoundsAt(-17, -64, 93));
                assertEquals(new CustomBlockVisual.Box(-17, -64, 93, -16, -63, 94),
                        rewriter.blockGeometry(rewriter.bedrockId(doubled)).primaryBoundsAt(-17, -64, 93));
                if (accepted) {
                    verify(storage).setCustomBlockVisuals(Map.of());
                } else {
                    verify(storage, never()).setCustomBlockVisuals(anyMap());
                }
            }
        }
    }

    private static BedrockBlockState nativeState(final String name) {
        return nativeState(name, null);
    }

    private static BedrockBlockState nativeState(final String name, final String half) {
        final var tag = new CompoundTag();
        tag.putString("name", name);
        final var states = new CompoundTag();
        if (half != null) {
            states.putString("minecraft:vertical_half", half);
        }
        tag.put("states", states);
        tag.putInt("network_id", BlockStateHasher.hash(tag));
        return BedrockBlockState.fromNbt(tag);
    }

    private static BlockProperties definition(final String name, final String archetype) {
        final var vanilla = new CompoundTag();
        vanilla.putInt("block_id", 60000);
        final var type = new CompoundTag();
        type.putString("type", archetype);
        vanilla.put("block_archetype", type);
        final var box = new CompoundTag();
        final String[] keys = {"minX", "minY", "minZ", "maxX", "maxY", "maxZ"};
        final float[] values = {2, 1, 4, 6, 9, 14};
        for (int index = 0; index < keys.length; index++) {
            box.putFloat(keys[index], values[index]);
        }
        final var boxes = new ListTag<CompoundTag>(CompoundTag.class);
        boxes.add(box);
        final var collision = new CompoundTag();
        collision.putByte("enabled", (byte) 1);
        collision.put("boxes", boxes);
        final var components = new CompoundTag();
        components.put("minecraft:collision_box", collision);
        final var properties = new CompoundTag();
        properties.put("vanilla_block_data", vanilla);
        properties.put("menu_category", new CompoundTag());
        properties.put("components", components);
        return new BlockProperties(name, properties);
    }

}
