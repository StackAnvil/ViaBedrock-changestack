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

import java.nio.charset.StandardCharsets;
import java.awt.image.BufferedImage;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockWorldActorAppearanceTest {

    private static BedrockWorldActorAppearance appearance(final String controller) throws Exception {
        return appearanceWithOverrides(controller == null ? Map.of() : Map.of("render_controllers/override.json", controller));
    }

    private static BedrockWorldActorAppearance appearanceWithOverrides(final Map<String, String> overrides) throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var files = new HashMap<String, byte[]>();
        files.put("manifest.json", ("{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                + UUID.randomUUID() + "\",\"version\":[1,0,0]}}").getBytes(StandardCharsets.UTF_8));
        overrides.forEach((path, content) -> files.put(path, content.getBytes(StandardCharsets.UTF_8)));
        final var packs = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(),
                List.of(new NativeActorLibrary.Layer(true, files)), "minecraft:ender_crystal");
        return new BedrockWorldActorAppearance(packs, "minecraft:ender_crystal");
    }

    @Test
    void bundledCatRestoresVersionedBabyModelsAndImmutablePaletteDraws() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var builtin = BedrockBuiltinAssets.load().library();
        final var current = BaseGameVersion.CURRENT;
        final var older = BaseGameVersion.parse("1.20.0");
        final Map<String, Object> queries = new HashMap<>(villagerInput(0, 0, true).queries());
        queries.put("is_tamed", true);
        final var input = new BedrockActorAnimation.Frame(queries, Map.of("state", 3F, "liedownamount", 0F, "liedownamounttail", 0F, "lieonplayer", 0F));
        String newerGeometry = null;
        for (final var version : List.of(current, older, current)) {
            final var resources = BedrockEntityResources.merge(builtin.forVersion(version), List.of(), "minecraft:cat");
            final var actor = new BedrockWorldActorAppearance(resources, "minecraft:cat").playback();
            assertNull(actor.sample(0, input, false));
            actor.colors(new NativeActorMessage.Colors(14, 0));
            final var red = actor.sample(0, input, false);
            assertNotNull(red);
            assertEquals(0F, red.pose().get("head").rotation().z());
            final var draw = red.draws().getFirst();
            assertTrue(draw.material().colorMask());
            assertEquals(176 / 255F, draw.tint().red());
            if (version.equals(current)) {
                if (newerGeometry == null) {
                    newerGeometry = draw.surface().geometry();
                }
                assertEquals(newerGeometry, draw.surface().geometry());
                assertEquals(2.5F, red.scale().x());
            } else {
                assertNotEquals(newerGeometry, draw.surface().geometry());
                assertEquals(1F, red.scale().x());
            }
            actor.colors(new NativeActorMessage.Colors(0, 15));
            final var white = actor.sample(.25F, input, false);
            assertNotNull(white);
            assertEquals(1F, white.draws().getFirst().tint().red());
            assertEquals(draw.surface().geometry(), white.draws().getFirst().surface().geometry());
            assertEquals(176 / 255F, draw.tint().red());
            actor.colors(null);
            assertNull(actor.sample(.5F, input, false));
            actor.colors(new NativeActorMessage.Colors(255, 0));
            assertNull(actor.sample(.75F, input, false));
            actor.colors(new NativeActorMessage.Colors(14, 0));
            assertNotNull(actor.sample(1, input, false));
        }
    }

    @Test
    void bundledHorseHidesItsBagsAndUnsaddledTackRegardlessOfBoneCase() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var resources = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:horse");
        final var actor = new BedrockWorldActorAppearance(resources, "minecraft:horse").playback();
        final var state = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:horse", "", 1F, Set.of(), 0, 0, null, Map.of(), 1L, 0L, Map.of());
        final Map<String, Object> queries = new HashMap<>(BedrockActorQueries.nativeState(state));
        for (final String query : List.of("life_time", "body_y_rotation", "vertical_speed", "target_x_rotation", "target_y_rotation",
                "head_x_rotation", "head_y_rotation", "modified_distance_moved", "modified_move_speed", "ground_speed", "delta_time")) {
            queries.put(query, 0F);
        }
        queries.put("is_alive", true);
        queries.put("is_on_ground", true);
        for (final String query : List.of("is_in_water", "is_in_lava", "is_in_ui", "is_first_person", "is_saddled", "has_rider",
                "is_grazing", "is_baby")) {
            queries.put(query, false);
        }
        queries.put("armor_texture_slot", (BedrockActorAnimation.Query) _ -> 2F);
        queries.put("armor_color_slot", (BedrockActorAnimation.Query) _ -> 1F);
        queries.put("position_delta", (BedrockActorAnimation.Query) _ -> 0F);
        final var frame = actor.sample(0, new BedrockActorAnimation.Frame(queries, Map.of()), false);
        assertNotNull(frame, () -> "missing " + actor.missingQueries() + ", unsupported " + actor.unsupported());
        final var draw = frame.draws().getFirst();
        for (final String hidden : List.of("bagl", "bagr", "saddle", "bridle", "muleearl")) {
            final String bone = draw.bones().stream().filter(hidden::equalsIgnoreCase).findFirst().orElseThrow();
            assertFalse(draw.surface().visible(bone), bone);
            assertFalse(draw.surface().visible(hidden), hidden);
        }
        for (final String shown : List.of("body", "head", "legfl")) {
            final String bone = draw.bones().stream().filter(shown::equalsIgnoreCase).findFirst().orElseThrow();
            assertTrue(draw.surface().visible(bone), bone);
        }
    }

    @Test
    void bundledZombieSwingsItsLegsOnceWhileWalking() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var resources = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:zombie");
        final var actor = new BedrockWorldActorAppearance(resources, "minecraft:zombie").playback();
        final var state = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:zombie", "", 1F, Set.of(), 0, 0, null, Map.of(), 1L, 0L, Map.of());
        final Map<String, Object> queries = new HashMap<>(BedrockActorQueries.nativeState(state));
        queries.put("is_alive", true);
        queries.put("is_on_ground", true);
        queries.put("modified_distance_moved", .3F);
        queries.put("modified_move_speed", 1F);
        BedrockWorldActorAppearance.Frame frame = null;
        for (int attempt = 0; attempt < 64 && frame == null; attempt++) {
            frame = actor.sample(attempt, new BedrockActorAnimation.Frame(queries, Map.of()), false);
            if (frame == null) {
                for (final String missing : actor.missingQueries()) {
                    queries.putIfAbsent(missing, 0F);
                }
            }
        }
        assertNotNull(frame, () -> "missing " + actor.missingQueries() + ", unsupported " + actor.unsupported());
        // The renderer supplies no gliding_speed_value; native sets it to 1. tcos0 is cos(0.3 * 38.17) * 57.3, and
        // animation.humanoid.move turns the legs by 1.4 times it, once.
        final float swing = (float) Math.cos(Math.toRadians(.3 * 38.17)) * 57.3F;
        assertEquals(-1.4F * swing, frame.pose().get("leftleg").rotation().x(), .01F);
        assertEquals(1.4F * swing, frame.pose().get("rightleg").rotation().x(), .01F);
    }

    @Test
    void bundledHardcodedRenderersDrawTheirVariantTexturesAndModels() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var library = BedrockBuiltinAssets.load().library();
        final var boat = new BedrockWorldActorAppearance(BedrockEntityResources.merge(library, List.of(), "minecraft:boat"),
                "minecraft:boat").playback();
        // The 1.26.50 boat definition lists only newer woods; the merged layers still supply spruce.
        boat.actor(1, false);
        var draw = firstDraw(boat);
        assertEquals(List.of("textures/entity/boat/boat_spruce"), draw.surface().textures());
        assertTrue(draw.bones().containsAll(List.of("bottom", "back", "front", "left", "right", "paddle_left", "paddle_right")));
        assertEquals(BedrockHardcodedActor.BOAT, boat.hardcoded());
        boat.actor(7, false);
        draw = firstDraw(boat);
        assertEquals(List.of("textures/entity/boat/bamboo_raft"), draw.surface().textures());
        assertTrue(draw.bones().contains("bottom_above"));
        assertFalse(draw.bones().contains("back"));

        final var chest = new BedrockWorldActorAppearance(BedrockEntityResources.merge(library, List.of(), "minecraft:chest_boat"),
                "minecraft:chest_boat").playback();
        chest.actor(0, false);
        draw = firstDraw(chest);
        assertEquals(List.of("textures/entity/boat/chest_boat_oak"), draw.surface().textures());
        assertTrue(draw.bones().containsAll(List.of("chest_lid", "chest_lock", "chest_bottom")));

        final var trident = new BedrockWorldActorAppearance(BedrockEntityResources.merge(library, List.of(), "minecraft:thrown_trident"),
                "minecraft:thrown_trident").playback();
        trident.actor(0, false);
        assertFalse(firstDraw(trident).material().glint());
        trident.actor(0, true);
        assertTrue(firstDraw(trident).material().glint());
        // The returning trident's loyalty rope draws the rope texture under its glint material.
        final var rope = trident.rope();
        assertNotNull(rope);
        assertEquals(List.of("textures/entity/loyalty_rope", "textures/misc/enchanted_item_glint"), rope.textureKeys());
        assertTrue(rope.material().glint());
        assertFalse(rope.material().cull());
    }

    @Test
    void bundledEnderDragonSamplesItsLongScriptAndFlightHistory() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        // The dragon's pre_animation is 176 lines and 23,434 characters long.
        final var resources = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:ender_dragon");
        final var actor = new BedrockWorldActorAppearance(resources, "minecraft:ender_dragon").playback();
        final var state = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:ender_dragon", "", 1F, Set.of(), 0, 0, null, Map.of(), 1L, 0L, Map.of());
        final Map<String, Object> queries = new HashMap<>(BedrockActorQueries.nativeState(state));
        for (final String query : List.of("wing_flap_position", "death_ticks", "frame_alpha")) {
            queries.put(query, 0F);
        }
        final Map<String, Float> variables = new HashMap<>();
        for (int frame = 0; frame < 24; frame++) {
            variables.put("historical_frame_" + frame + ".rot_y", frame * 2F);
            variables.put("historical_frame_" + frame + ".pos_y", 64F);
        }
        final var frame = actor.sample(0, new BedrockActorAnimation.Frame(queries, variables), false);
        assertNotNull(frame, () -> "missing " + actor.missingQueries() + ", unsupported " + actor.unsupported());
        assertFalse(frame.draws().isEmpty());
    }

    private static BedrockWorldActorAppearance.Draw firstDraw(final BedrockWorldActorAppearance.Playback actor) throws Exception {
        final var draws = actor.select();
        assertNotNull(draws, actor::unsupported);
        return draws.getFirst();
    }

    @Test
    void bundledWardenGlowLayersTakeTheirControllerAlpha() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var resources = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:warden");
        final var actor = new BedrockWorldActorAppearance(resources, "minecraft:warden").playback();
        final var state = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:warden", "", 1F, Set.of(), 0, 0, null, Map.of(), 1L, 0L, Map.of());
        final Map<String, Object> queries = new HashMap<>(BedrockActorQueries.nativeState(state));
        for (final String query : List.of("body_y_rotation", "vertical_speed", "target_x_rotation", "target_y_rotation",
                "head_x_rotation", "head_y_rotation", "modified_distance_moved", "modified_move_speed", "ground_speed",
                "delta_time", "hurt_time", "swim_amount")) {
            queries.put(query, 0F);
        }
        queries.put("is_alive", true);
        queries.put("is_on_ground", true);
        for (final String query : List.of("is_in_water", "is_in_lava", "is_in_ui", "is_first_person", "is_baby")) {
            queries.put(query, false);
        }
        queries.put("position_delta", (BedrockActorAnimation.Query) _ -> 0F);
        // No recent vibration answers 0.5 seconds, which ends the 0.5 second tendril animation.
        queries.put("time_since_last_vibration_detection", .5F);
        queries.put("heartbeat_phase", .25F);
        queries.put("life_time", 1F);
        final var frame = actor.sample(1, new BedrockActorAnimation.Frame(queries, Map.of()), false);
        assertNotNull(frame, () -> "missing " + actor.missingQueries() + ", unsupported " + actor.unsupported());
        final Map<String, Float> alpha = new HashMap<>();
        for (final var draw : frame.draws()) {
            if (draw.tint() != null) {
                alpha.put(draw.surface().controller(), draw.tint().alpha());
            }
        }
        // variable.bob is life_time * 20, so the spots pulse with 0.25 * cos(51.56 degrees) and its opposite phase.
        assertEquals(.7F, alpha.get("controller.render.warden_bioluminescent_layer"), .001F);
        assertEquals(.25F * (float) Math.cos(Math.toRadians(20 * 2.578)), alpha.get("controller.render.warden_spots_1"), .001F);
        assertEquals(0F, alpha.get("controller.render.warden_spots_2"), .001F);
        assertEquals(0F, alpha.get("controller.render.warden_tendrils"), .001F);
        assertEquals(.6F, alpha.get("controller.render.warden_heart"), .001F);
    }

    @Test
    void anActorOutsideTheViewKeepsItsLastDrawsUntilSelectedAgain() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var resources = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:cat");
        final var actor = new BedrockWorldActorAppearance(resources, "minecraft:cat").playback();
        final Map<String, Object> queries = new HashMap<>(villagerInput(0, 0, true).queries());
        queries.put("is_tamed", true);
        final var input = new BedrockActorAnimation.Frame(queries, Map.of("state", 3F, "liedownamount", 0F, "liedownamounttail", 0F, "lieonplayer", 0F));
        actor.colors(new NativeActorMessage.Colors(14, 0));
        // The first sample selects even outside the view, so the renderer can decide whether to replace Java.
        final var red = actor.sample(0, input, false, false);
        assertNotNull(red);
        assertEquals(176 / 255F, red.draws().getFirst().tint().red());
        actor.colors(new NativeActorMessage.Colors(0, 15));
        final var outside = actor.sample(.25F, input, false, false);
        assertSame(red.draws(), outside.draws());
        assertEquals(1F, actor.sample(.5F, input, false, true).draws().getFirst().tint().red());
    }

    @Test
    void bundledVillagerRetainsNativeDrawsAcrossBiomeAndAgeChanges() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var resources = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:villager_v2");
        final var actor = new BedrockWorldActorAppearance(resources, "minecraft:villager_v2").playback();
        final Set<BufferedImage> adultBiomes = new HashSet<>();
        final Set<BufferedImage> babyBiomes = new HashSet<>();
        for (int biome = 0; biome < 7; biome++) {
            final var adult = actor.sample(biome, villagerInput(0, biome, false), false);
            final var baby = actor.sample(biome + .25F, villagerInput(0, biome, true), false);
            assertNotNull(adult);
            assertNotNull(baby);
            assertEquals(3, adult.draws().size());
            assertEquals(3, baby.draws().size());
            assertEquals(.9375F, adult.scale().x());
            assertEquals(2F, baby.scale().x());
            assertNotSame(adult.draws().getFirst().geometry(), baby.draws().getFirst().geometry());
            adultBiomes.add(adult.draws().get(1).images().getFirst());
            babyBiomes.add(baby.draws().get(1).images().getFirst());
        }
        assertEquals(7, adultBiomes.size());
        assertEquals(7, babyBiomes.size());
        final var profession = actor.sample(7, villagerInput(1, 0, false), false);
        assertNotNull(profession);
        assertEquals(3, profession.draws().size());
        assertTrue(profession.draws().get(1).material().masked());
        assertEquals(2, profession.draws().get(1).images().size());
        assertNotSame(profession.draws().get(1).images().getFirst(), profession.draws().get(1).images().getLast());
        assertNotNull(actor.sample(7.25F, villagerInput(0, 0, false), false));
    }

    private static BedrockActorAnimation.Frame villagerInput(final int profession, final int biome, final boolean baby) {
        final var state = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:villager_v2", "", 1F, baby ? Set.of(ActorFlags.BABY) : Set.of(), profession, biome,
                null, Map.of(), 1L, 0L, Map.of(ActorDataIds.SKIN_ID, 1, ActorDataIds.TRADE_TIER, 0));
        final Map<String, Object> queries = new HashMap<>(BedrockActorQueries.nativeState(state));
        for (final String query : List.of("life_time", "body_y_rotation", "vertical_speed", "target_x_rotation",
                "target_y_rotation", "modified_distance_moved", "modified_move_speed", "ground_speed")) {
            queries.put(query, 0F);
        }
        queries.put("is_alive", true);
        queries.put("is_on_ground", true);
        queries.put("is_in_water", false);
        queries.put("is_in_lava", false);
        queries.put("is_in_ui", false);
        queries.put("is_first_person", false);
        queries.put("get_equipped_item_name", (BedrockActorAnimation.Query) _ -> "");
        queries.put("is_item_name_any", (BedrockActorAnimation.Query) _ -> false);
        queries.put("position_delta", (BedrockActorAnimation.Query) _ -> 0F);
        return new BedrockActorAnimation.Frame(queries, Map.of());
    }

    @Test
    void partitionsBoneMaterialsWithoutDroppingAncestorsAndRejectsIncompleteGroups() throws Exception {
        final var actor = appearanceWithOverrides(Map.of(
                "entity/ender_crystal.entity.json", """
                    {"format_version":"1.10.0","minecraft:client_entity":{"description":{
                      "identifier":"minecraft:ender_crystal","materials":{"default":"entity","cutout":"entity_alphatest"},
                      "textures":{"default":"textures/entity/endercrystal/endercrystal"},
                      "geometry":{"default":"geometry.material_test"},
                      "scripts":{"animate":["pose"]},
                      "animations":{"pose":"animation.material.pose"},"render_controllers":["controller.render.material"]}}}
                    """,
                "models/entity/material.json", """
                    {"minecraft:geometry":[{"description":{"identifier":"geometry.material_test","texture_width":64,"texture_height":64},
                    "bones":[{"name":"anchor","pivot":[0,0,0]},
                    {"name":"body","parent":"anchor","pivot":[0,12,0],"cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]},
                    {"name":"GlowChild","parent":"body","pivot":[3,10,0],"cubes":[{"origin":[3,2,0],"size":[2,2,2],"uv":[0,0]}]}]}]}
                    """,
                "animations/material.json", """
                    {"animations":{"animation.material.pose":{"loop":true,"bones":{"body":{"position":[3,4,5]}}}}}
                    """,
                "render_controllers/material.json", """
                    {"render_controllers":{"controller.render.material":{"geometry":"Geometry.default","textures":["Texture.default"],
                    "materials":[{"body":"Material.default"},{"Glow*":"Material.cutout"},
                    {"*Child":"q.has_target ? (q.is_invisible ? Material.unsupported : Material.default) : Material.cutout"}]}}}
                    """
        )).playback();
        final var split = actor.sample(0, new BedrockActorAnimation.Frame(Map.of("has_target", false, "is_invisible", false), Map.of()), false);
        assertNotNull(split);
        assertEquals(2, split.draws().size());
        assertEquals(Set.of("body"), split.draws().getFirst().bones());
        assertEquals(Set.of("GlowChild"), split.draws().getLast().bones());
        assertFalse(split.draws().getFirst().material().alphaTest());
        assertTrue(split.draws().getLast().material().alphaTest());
        assertEquals(3F, split.pose().get("body").position().x());
        final var merged = actor.sample(.25F, new BedrockActorAnimation.Frame(Map.of("has_target", true, "is_invisible", false), Map.of()), false);
        assertNotNull(merged);
        assertEquals(1, merged.draws().size());
        assertEquals(Set.of("body", "GlowChild"), merged.draws().getFirst().bones());
        assertNull(actor.sample(.5F, new BedrockActorAnimation.Frame(Map.of("has_target", true, "is_invisible", true), Map.of()), false));
        assertNotNull(actor.sample(.75F, new BedrockActorAnimation.Frame(Map.of("has_target", false, "is_invisible", false), Map.of()), false));
    }

    @Test
    void restoresQueryAdmissionWithoutReplacingWorldPlaybackOrItsNativeClock() throws Exception {
        final var actor = appearance("""
            {"render_controllers":{"controller.render.ender_crystal":{
              "geometry":"q.has_target ? Geometry.default : Geometry.default",
              "materials":[{"*":"Material.default"}],"textures":["Texture.default"]}}}
            """).playback();
        final var supported = new BedrockActorAnimation.Frame(Map.of("show_bottom", true, "has_target", false), Map.of("time_offset", 0F));
        assertNotNull(actor.sample(0, supported, false));
        assertNull(actor.sample(.5F, new BedrockActorAnimation.Frame(Map.of("show_bottom", true), Map.of("time_offset", 0F)), false));
        final var resumed = actor.sample(1.25F, supported, false);
        assertNotNull(resumed);
        assertEquals(1, resumed.draws().size());
        assertEquals(14.5F - 1.25F * 60F, resumed.pose().get("outerglass").rotation().y(), .001F);
    }

    @Test
    void retainsEffectsWithTheValidatedDrawAndDoesNotRepeatConsumedOrMutedEvents() throws Exception {
        final var definition = appearanceWithOverrides(Map.of(
                "entity/ender_crystal.entity.json", """
                    {"format_version":"1.10.0","minecraft:client_entity":{"description":{
                      "identifier":"minecraft:ender_crystal","materials":{"default":"ender_crystal"},
                      "textures":{"default":"textures/entity/endercrystal/endercrystal"},
                      "geometry":{"default":"geometry.ender_crystal"},
                      "scripts":{"animate":["effects"]},"animations":{"effects":"animation.test.effects"},
                      "sound_effects":{"cue":"random.orb"},"particle_effects":{"cue":"minecraft:basic_flame_particle"},
                      "render_controllers":["controller.render.ender_crystal"]}}}
                    """,
                "animations/effects.json", """
                    {"format_version":"1.8.0","animations":{"animation.test.effects":{
                      "animation_length":1,"loop":true,
                      "sound_effects":{"0.1":{"effect":"cue","locator":"tip"}},
                      "particle_effects":{"0.2":{"effect":"cue","locator":"tip"}}}}}
                    """));
        final var input = new BedrockActorAnimation.Frame(Map.of("show_bottom", true), Map.of());
        final var actor = definition.playback();
        assertNotNull(actor.sample(0F, input, true));
        final var first = actor.sample(.25F, input, true);
        assertNotNull(first);
        assertEquals(1, first.draws().size());
        assertEquals(1, first.sounds().size());
        assertEquals(1, first.particles().size());
        final var repeated = actor.sample(.25F, input, true);
        assertTrue(repeated.sounds().isEmpty());
        assertTrue(repeated.particles().isEmpty());
        final var muted = actor.sample(1.25F, input, false);
        assertTrue(muted.sounds().isEmpty());
        assertTrue(muted.particles().isEmpty());
        final var resumed = actor.sample(2.25F, input, true);
        assertEquals(1, resumed.sounds().size());
        assertEquals(1, resumed.particles().size());
        assertThrows(UnsupportedOperationException.class, () -> first.sounds().clear());
        assertThrows(UnsupportedOperationException.class, () -> first.particles().clear());
    }

    @Test
    void rendersTheBundledCrystalWithoutServerOverridesAndDoesNotFaceTheCamera() throws Exception {
        final var actor = appearance(null).playback();
        final var first = actor.sample(0, new BedrockActorAnimation.Frame(Map.of("show_bottom", true, "rotation_to_camera", 0F), Map.of("time_offset", 0F)), false);
        assertNotNull(first);
        assertEquals(1, first.draws().size());
        assertNotNull(first.draws().getFirst().images().getFirst());
        assertFalse(first.pose().isEmpty());
        final var turned = appearance(null).playback().sample(0, new BedrockActorAnimation.Frame(Map.of("show_bottom", false, "rotation_to_camera", 180F), Map.of("time_offset", 0F)), false);
        assertEquals(first.pose(), turned.pose());
        assertTrue(first.draws().getFirst().surface().visibility().getFirst().visible());
        assertFalse(turned.draws().getFirst().surface().visibility().getFirst().visible());
    }

    @Test
    void bundledUnsaddledCamelResolvesStandingAndSittingGraphs() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var packs = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:camel");
        final var definition = new BedrockWorldActorAppearance(packs, "minecraft:camel");
        final var queries = new HashMap<String, Object>();
        for (final var name : List.of("is_baby", "is_saddled", "is_sitting", "has_dash_cooldown", "is_in_water", "is_in_lava", "is_riding")) {
            queries.put(name, false);
        }
        queries.put("is_on_ground", true);
        for (final var name : List.of("modified_move_speed", "modified_distance_moved", "vertical_speed", "ground_speed", "target_x_rotation", "target_y_rotation")) {
            queries.put(name, 0F);
        }
        final var standing = definition.playback();
        assertNotNull(standing.sample(0, new BedrockActorAnimation.Frame(queries, Map.of()), false));
        final var first = standing.sample(.05F, new BedrockActorAnimation.Frame(queries, Map.of()), false);
        queries.put("is_sitting", true);
        final var sitting = definition.playback();
        assertNotNull(sitting.sample(0, new BedrockActorAnimation.Frame(queries, Map.of()), false));
        final var second = sitting.sample(.05F, new BedrockActorAnimation.Frame(queries, Map.of()), false);
        assertNotNull(first);
        assertNotNull(second);
        assertEquals(1, first.draws().size());
        assertEquals(1, second.draws().size());
        assertNotEquals(first.pose(), second.pose());
    }

    @Test
    void keepsTheNativeCrystalRateAcrossFrameRatesAndAnimationLoops() throws Exception {
        final var definition = appearance(null);
        for (final int framesPerSecond : List.of(20, 60, 144)) {
            final var actor = definition.playback();
            BedrockWorldActorAppearance.Frame sampled = null;
            for (int frame = 0; frame <= framesPerSecond * 3; frame++) {
                final float seconds = (float) frame / framesPerSecond;
                sampled = actor.sample(seconds, new BedrockActorAnimation.Frame(
                        Map.of("show_bottom", true, "life_time", seconds), Map.of("time_offset", 0F)), false);
            }
            assertNotNull(sampled);
            // Target 1.26.51.1 animation.ender_crystal.move rotates each nested bone
            // by -60 degrees per second and bobs at 230 degrees per second.
            for (final String bone : List.of("outerglass", "innerglass", "crystal")) {
                assertEquals(14.5F - 3F * 60F, sampled.pose().get(bone).rotation().y(), .001F);
            }
            assertEquals(16F + (float) Math.sin(Math.toRadians(3F * 230F)) * 8F,
                    sampled.pose().get("outerglass").position().y(), .001F);
        }
    }

    @Test
    void keepsTheCrystalRandomPhaseForItsPlaybackLifetime() throws Exception {
        final var actor = appearance(null).playback();
        final var first = actor.sample(0, new BedrockActorAnimation.Frame(
                Map.of("show_bottom", true, "life_time", 0F), Map.of()), false);
        final var next = actor.sample(1, new BedrockActorAnimation.Frame(
                Map.of("show_bottom", true, "life_time", 1F), Map.of()), false);
        assertNotNull(first);
        assertNotNull(next);
        for (final String bone : List.of("outerglass", "innerglass", "crystal")) {
            assertEquals(-60F, next.pose().get(bone).rotation().y() - first.pose().get(bone).rotation().y(), .02F);
        }
    }

    @Test
    void keepsJavaFallbackWhenAnOverrideNeedsAnUnsupportedQueryOrMaterial() throws Exception {
        for (final String unsupported : List.of("query.unsupported", "Material.unsupported")) {
            final var actor = appearance("{\"render_controllers\":{\"controller.render.ender_crystal\":{\"geometry\":\"Geometry.default\",\"materials\":[{\"*\":\""
                    + unsupported + "\"}],\"textures\":[\"Texture.default\"]}}}").playback();
            assertNull(actor.sample(0, new BedrockActorAnimation.Frame(Map.of("show_bottom", true), Map.of()), false));
        }
    }

    @Test
    void bundledArmorStandWigglesItsBaseplateWhileHurt() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var packs = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:armor_stand");
        final var definition = new BedrockWorldActorAppearance(packs, "minecraft:armor_stand");
        final Map<String, Object> queries = new HashMap<>(Map.of("is_in_ui", false,
                "is_item_name_any", (BedrockActorAnimation.Query) _ -> false));
        // The wiggle controller reads query.frame_alpha on every frame, so the stand needs it even while unhurt.
        assertNull(definition.playback().sample(0, new BedrockActorAnimation.Frame(queries,
                Map.of("armor_stand.pose_index", 0F, "armor_stand.hurt_time", 0F)), false));
        queries.put("frame_alpha", .25F);
        final var actor = definition.playback();
        final var still = actor.sample(0, new BedrockActorAnimation.Frame(queries,
                Map.of("armor_stand.pose_index", 0F, "armor_stand.hurt_time", 0F)), false);
        assertNotNull(still);
        final var plate = still.pose().get("baseplate");
        assertEquals(0F, plate == null ? 0F : plate.rotation().y(), .001F);
        // Vanilla animation.armor_stand.wiggle: sin((hurt_time - frame_alpha) * 120) * 3 degrees of baseplate yaw.
        final var hurt = actor.sample(.05F, new BedrockActorAnimation.Frame(queries,
                Map.of("armor_stand.pose_index", 0F, "armor_stand.hurt_time", 10F)), false);
        assertNotNull(hurt);
        assertEquals((float) Math.sin(Math.toRadians(9.75F * 120F)) * 3F, hurt.pose().get("baseplate").rotation().y(), .001F);
    }

    @Test
    void bundledShulkerUsesAttachmentAndPeekVariablesForEveryFace() throws Exception {
        Assumptions.assumeTrue(BedrockWorldActorAppearance.class.getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var packs = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(), "minecraft:shulker");
        final var definition = new BedrockWorldActorAppearance(packs, "minecraft:shulker");
        final var queries = Map.<String, Object>of("variant", 0, "life_time", 0F,
                "modified_distance_moved", 0F, "target_x_rotation", 0F, "target_y_rotation", 0F);
        final float[][] positions = {{0, 0, 0}, {0, 16, 0}, {0, 7.99F, 7.99F},
            {0, 7.99F, -7.99F}, {-7.99F, 7.99F, 0}, {7.99F, 7.99F, 0}};
        final float[][] rotations = {{0, 0, 0}, {180, 0, 0}, {90, 0, 180},
            {-90, 0, 0}, {0, 0, 90}, {0, 0, -90}};
        for (int face = 0; face < 6; face++) {
            final var actor = definition.playback();
            final var closed = actor.sample(0, new BedrockActorAnimation.Frame(queries,
                    Map.of("shulker.facingdirection", (float) face, "shulker.peekamount", 0F)), false);
            final var opened = actor.sample(.05F, new BedrockActorAnimation.Frame(queries,
                    Map.of("shulker.facingdirection", (float) face, "shulker.peekamount", 1F)), false);
            assertNotNull(closed);
            assertNotNull(opened);
            assertEquals(1, opened.draws().size());
            final var base = opened.pose().get("base");
            assertEquals(positions[face][0], base.position().x(), .001F);
            assertEquals(positions[face][1], base.position().y(), .001F);
            assertEquals(positions[face][2], base.position().z(), .001F);
            assertEquals(rotations[face][0], base.rotation().x(), .001F);
            assertEquals(rotations[face][1], base.rotation().y(), .001F);
            assertEquals(rotations[face][2], base.rotation().z(), .001F);
            assertNotEquals(closed.pose().get("lid"), opened.pose().get("lid"));
        }
    }

    @Test
    void reusesUnchangedLayersButRebakesWhenArmorColorOrImageChanges() {
        final var bake = new BedrockWorldActorAppearance.LayerBake();
        final var base = solid(0xFF000000);
        final var markings = solid(0);
        final var armor = solid(0xFFFFFFFF);
        final var red = new BedrockActorTint(1F, 0F, 0F, 1F);
        final var green = new BedrockActorTint(0F, 1F, 0F, 1F);
        final var layers = new ArrayList<>(List.of(base, markings, armor));
        final var first = bake.compose(layers, red);
        layers.clear();
        assertSame(first, bake.compose(List.of(base, markings, armor), red));
        assertEquals(0xFFFF0000, first.getRGB(0, 0));
        assertEquals(0xFF00FF00, bake.compose(List.of(base, markings, armor), green).getRGB(0, 0));
        assertEquals(0xFF000000, bake.compose(List.of(base, markings, solid(0)), green).getRGB(0, 0));
    }

    @Test
    void shaderPackLayerBakeMixesEachLayerByItsAlpha() {
        final var base = solid(0xFFFF0000);
        final var second = solid(0x8000FF00);
        final var third = solid(0x800000FF);
        final var baked = BedrockWorldActorAppearance.composeLayers(List.of(base, second, third));
        assertNotNull(baked);
        final int argb = baked.getRGB(0, 0);
        assertEquals(0.25F, ((argb >>> 16) & 0xFF) / 255F, 0.01F);
        assertEquals(0.25F, ((argb >>> 8) & 0xFF) / 255F, 0.01F);
        assertEquals(0.50F, (argb & 0xFF) / 255F, 0.01F);
        assertEquals(0.625F, ((argb >>> 24) & 0xFF) / 255F, 0.01F);
        assertEquals(0xFFFF0000, BedrockWorldActorAppearance.composeLayers(List.of(base,
                new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB))).getRGB(0, 0));
        final var opaque = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        opaque.setRGB(0, 0, 0x800000FF);
        opaque.setRGB(1, 0, 0x800000FF);
        assertNotNull(BedrockWorldActorAppearance.composeLayers(List.of(base, opaque)));
    }

    @Test
    void leatherHorseArmorBakeTintsOnlyTheThirdLayerLikeColorSecondTexture() {
        // Undyed leather (#A06540) over a white horse: the armor pixel takes the tinted armor color, an armor-free
        // pixel keeps the base, and a half-transparent armor pixel lerps between untinted and tinted armor.
        final var base = new BufferedImage(3, 1, BufferedImage.TYPE_INT_ARGB);
        final var markings = new BufferedImage(3, 1, BufferedImage.TYPE_INT_ARGB);
        final var armor = new BufferedImage(3, 1, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 3; x++) {
            base.setRGB(x, 0, 0xFFFFFFFF);
        }
        armor.setRGB(0, 0, 0xFFFFFFFF);
        armor.setRGB(2, 0, 0x80FFFFFF);
        final var leather = new BedrockActorTint(0xA0 / 255F, 0x65 / 255F, 0x40 / 255F, 1F);
        final var baked = BedrockWorldActorAppearance.composeLayers(List.of(base, markings, armor), leather);
        assertNotNull(baked);
        assertEquals(0xFFA06540, baked.getRGB(0, 0));
        assertEquals(0xFFFFFFFF, baked.getRGB(1, 0));
        final int half = baked.getRGB(2, 0);
        assertEquals((0xFF + 0xA0) / 2F, (half >>> 16) & 0xFF, 1.5F);
        assertEquals((0xFF + 0x40) / 2F, half & 0xFF, 1.5F);
    }

    private static BufferedImage solid(final int argb) {
        final var image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, argb);
        return image;
    }

}
