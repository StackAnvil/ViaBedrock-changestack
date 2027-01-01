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

import com.viaversion.viafabricplus.bedrock.render.BedrockActorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockServerEntityAnimationTest {

    @Test
    void hiddenActorsUseCurrentQueriesToGatePoseAndEffectsSeparately() throws Exception {
        final var content = content();
        content.putString("entity/actor.json", """
            {"minecraft:client_entity":{"description":{"identifier":"fixture:actor",
             "animations":{"idle":"animation.idle"},"sound_effects":{"step":"mob.step"},
             "scripts":{"animate":["idle"],"should_update_bones_and_effects_offscreen":"q.mark_variant == 206",
             "should_update_effects_offscreen":"q.variant == 5"}}}}
            """);
        content.putString("animations/actor.json", """
            {"animations":{"animation.idle":{"loop":true,"animation_length":4,
             "bones":{"root":{"position":[0,"q.anim_time",0]}},"sound_effects":{"0.5":{"effect":"step"}}}}}
            """);
        final var graph = BedrockActorAnimation.serverEntity(stack(content), "fixture:actor");
        for (int mode : new int[]{0, 5, 206}) {
            final var playback = graph.playback();
            final var sounds = new ArrayList<BedrockActorAnimation.SoundCue>();
            playback.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
            final var frame = new BedrockActorAnimation.Frame(Map.of("mark_variant", mode, "variant", mode), Map.of());
            final var hidden = playback.sample(1, frame, true, sounds::add, null, true);
            assertEquals(mode == 206 ? 1F : 0F, hidden.get("root").position().y());
            assertEquals(mode == 0 ? 0 : 1, sounds.size());
            final float resumed = playback.sample(2, frame).get("root").position().y();
            assertEquals(mode == 0 ? 1F : 2F, resumed);
            playback.suspend();
            assertEquals(resumed, playback.sample(15, frame).get("root").position().y());
        }
    }

    @Test
    void bannerScaleFollowsTheCameraRangeInBothDirections() throws Exception {
        final var content = content();
        content.putString("entity/actor.json", """
            {"minecraft:client_entity":{"description":{"identifier":"fixture:actor","scripts":{
              "scale":"1 - q.camera_distance_range_lerp(16, 40)"}}}}
            """);
        final var playback = BedrockActorAnimation.serverEntity(stack(content), "fixture:actor").playback();
        for (int distance : new int[]{8, 16, 22, 40, 65}) {
            playback.sample(distance, new BedrockActorFrame(distance, 0, 0, distance, 0).input(null));
            final float scale = distance <= 16 ? 1F : distance == 22 ? .75F : 0F;
            assertEquals(scale, playback.scale().x());
            assertEquals(scale, playback.expression("q.camera_distance_range_lerp(40,16)", -1));
        }
    }

    @Test
    void preservesLegacyControllerOrderAndEvaluatesScriptVariablesAndWeightedEntries() throws Exception {
        final var content = content();
        content.putString("entity/actor.json", """
            {"format_version":"1.8.0","minecraft:client_entity":{"description":{
              "identifier":"fixture:actor","animation_controllers":[{"legacy":"controller.fixture"}],
              "animations":{"pose":"animation.pose","weight":"animation.weight","__legacy_controller_0":"animation.weight"},
              "scripts":{"pre_animation":["v.bias=4;","v.weight=q.property('fixture:weight');"]}}}}
            """);
        content.putString("animations/actor.json", """
            {"format_version":"1.8.0","animations":{
              "animation.pose":{"loop":true,"bones":{"root":{"position":["v.bias",0,0]}}},
              "animation.weight":{"loop":true,"bones":{"root":{"rotation":[0,90,0]}}}}}
            """);
        content.putString("animation_controllers/actor.json", """
            {"format_version":"1.10.0","animation_controllers":{"controller.fixture":{
              "states":{"default":{"animations":["pose",{"weight":"v.weight"}]}}}}}
            """);
        final var graph = BedrockActorAnimation.serverEntity(stack(content), "fixture:actor");
        final var first = graph.playback();
        final var second = graph.playback();
        final var a = first.sample(0, input(0, .25F));
        final var b = second.sample(0, input(0, .75F));
        assertEquals(4F, a.get("root").position().x());
        assertEquals(22.5F, a.get("root").rotation().y());
        assertEquals(67.5F, b.get("root").rotation().y());
        assertEquals(.25F, first.expression("v.weight", -1));
        assertEquals(.75F, second.expression("v.weight", -1));
    }

    @Test
    void transitionsPerActorAndRetainsVariablesForRenderControllerUvAndVisibility() throws Exception {
        final var content = content();
        content.putString("entity/actor.json", """
            {"minecraft:client_entity":{"description":{"identifier":"fixture:actor",
              "animations":{"driver":"controller.animation.fixture","up":"animation.up","down":"animation.down"},
              "scripts":{"initialize":["v.offset=0;"],"animate":["driver"]},"render_controllers":["controller.render.fixture"]}}}
            """);
        content.putString("animations/actor.json", """
            {"format_version":"1.8.0","animations":{
              "animation.up":{"loop":true,"bones":{"root":{"rotation":[0,20,0]}}},
              "animation.down":{"loop":true,"bones":{"root":{"rotation":[0,80,0]}}}}}
            """);
        content.putString("animation_controllers/actor.json", """
            {"format_version":"1.10.0","animation_controllers":{"controller.animation.fixture":{"states":{
              "default":{"animations":["up"],"transitions":[{"other":"q.property('fixture:weight') > 0.5"}]},
              "other":{"on_entry":["v.offset=0.75;"],"animations":["down"]}}}}}
            """);
        content.putString("render_controllers/actor.json", """
            {"render_controllers":{"controller.render.fixture":{"part_visibility":[{"root":"v.offset == 0"}]}}}
            """);
        final var graph = BedrockActorAnimation.serverEntity(stack(content), "fixture:actor");
        final var a = graph.playback();
        final var b = graph.playback();
        a.sample(0, input(0, 0));
        b.sample(0, input(0, 0));
        assertEquals(80F, a.sample(1, input(1, 1)).get("root").rotation().y());
        assertEquals(20F, b.sample(1, input(1, 0)).get("root").rotation().y());
        assertEquals(.75F, a.expression("v.offset", -1));
        assertFalse(a.visibility().visible("root"));
        assertTrue(b.visibility().visible("root"));
        assertEquals(0F, b.expression("v.offset", -1));
    }

    @Test
    void retainsFiniteHeldAndLoopedClocksAndCameraFacingChannels() throws Exception {
        final var content = content();
        content.putString("entity/actor.json", """
            {"minecraft:client_entity":{"description":{"identifier":"fixture:actor",
              "animations":{"held":"animation.held","repeat":"animation.repeat"},
              "scripts":{"animate":["held","repeat"]}}}}
            """);
        content.putString("animations/actor.json", """
            {"format_version":"1.8.0","animations":{
              "animation.held":{"loop":"hold_on_last_frame","animation_length":2,
                "bones":{"root":{"position":[0,"q.anim_time",0],"scale":{"0":[1,2,3],"2":[3,4,5]}}}},
              "animation.repeat":{"loop":true,"animation_length":2,
                "bones":{"tail":{"rotation":["q.life_time*20","q.anim_time*10","q.rotation_to_camera(1)-q.body_y_rotation"]}}}}}
            """);
        final var playback = BedrockActorAnimation.serverEntity(stack(content), "fixture:actor").playback();
        playback.sample(0, new BedrockActorFrame(0, 30, 1, 0, 1).input(null));
        final var pose = playback.sample(2.5F, new BedrockActorFrame(2.5F, 30, 1, 0, 1).input(null));
        assertEquals(2F, pose.get("root").position().y());
        assertEquals(3F, pose.get("root").scale().x());
        assertEquals(50F, pose.get("tail").rotation().x());
        assertEquals(5F, pose.get("tail").rotation().y());
        assertEquals(-75F, pose.get("tail").rotation().z());
        assertSame(pose, playback.sample(2.5F, new BedrockActorFrame(2.5F, 30, 1, 0, 1).input(null)));
    }

    @Test
    void cameraRotationMatchesTheDirectionToAnActorTheCameraFaces() {
        // Camera one block east of and above the actor, looking west and 45 degrees down at it. Pack scripts such as
        // Lifeboat's lobby signs compare these queries to detect that the camera aims at the actor.
        final var frame = new BedrockActorFrame(0, 0, 1, 1, 0);
        final var camera = BedrockActorFrame.cameraRotation(45F, 90F);
        assertEquals(frame.rotationToCamera(1) + 180F, (float) camera.evaluate(List.of(1)));
        assertEquals(-frame.rotationToCamera(0), (float) camera.evaluate(List.of(0)), 0.0001F);
    }

    @Test
    void preservesNativeCameraAxisAndUnwrappedAngles() {
        final double[][] cases = {{0, 0, 1, 0}, {1, 0, 0, -90}, {-1, 0, 0, 90}, {0, 0, -1, -180}, {-1, 0, -1, -225}, {0, 0, 0, -90}};
        for (final var row : cases) {
            assertEquals((float) row[3], new BedrockActorFrame(0, 0, row[0], row[1], row[2]).rotationToCamera(1));
        }
        assertEquals(-45F, new BedrockActorFrame(0, 0, 0, 1, 1).rotationToCamera(0));
        assertEquals(45F, new BedrockActorFrame(0, 0, 0, -1, 1).rotationToCamera(0));
        assertEquals(0F, new BedrockActorFrame(0, 0, 1, 1, 1).rotationToCamera(2));
    }

    @Test
    void usesPackOverridesAndRetainsStaticScaleAndPositionWithoutTheLength() throws Exception {
        final var lower = content();
        lower.putString("entity/actor.json", """
            {"minecraft:client_entity":{"description":{"identifier":"fixture:actor","animations":{"idle":"animation.idle"},"scripts":{"animate":["idle"]}}}}
            """);
        lower.putString("animations/actor.json", """
            {"format_version":"1.8.0","animations":{"animation.idle":{"loop":true,"bones":{"root":{"scale":1}}}}}
            """);
        final var higher = content();
        higher.putString("animations/replacement.json", """
            {"format_version":"1.8.0","animations":{"animation.idle":{"loop":"hold_on_last_frame","bones":{"root":{"position":[0,32.5,-16.25],"scale":2}}}}}
            """);
        final var stack = new ResourcePackStorage(List.of(new ResourcePack(higher), new ResourcePack(lower)));
        final var graph = BedrockActorAnimation.serverEntity(stack, "fixture:actor");
        final var pose = graph.playback().sample(0, input(0, 0)).get("root");
        assertEquals(32.5F, pose.position().y());
        assertEquals(-16.25F, pose.position().z());
        assertEquals(2F, pose.scale().x());
        assertNull(BedrockActorAnimation.serverEntity(stack, "fixture:missing"));
    }

    @Test
    void preparedAnimationsServeTheFirstActorAndExpireWithThePack() throws Exception {
        final var content = new CountingContent();
        content.putString("manifest.json", content().getString("manifest.json"));
        for (final String identifier : List.of("fixture:actor", "fixture:other")) {
            content.putString("entity/" + identifier.substring(identifier.indexOf(':') + 1) + ".json", """
                    {"minecraft:client_entity":{"description":{"identifier":"%s",
                      "animations":{"idle":"animation.idle"},
                      "scripts":{"initialize":["v.count=0;"],"pre_animation":["v.count=v.count+1;"],"animate":["idle"]}}}}
                    """.formatted(identifier));
        }
        final String animation = """
                {"animations":{"animation.idle":{"loop":true,"bones":{"root":{"rotation":["v.count*%d",0,0]}}}}}
                """;
        content.putString("animations/actor.json", animation.formatted(1));
        final var packs = stack(content);
        content.animationReads = 0;
        BedrockActorAnimation.prepareServerEntities(packs);
        final int firstReads = content.animationReads;
        assertTrue(firstReads > 0);
        final var first = BedrockActorAnimation.serverEntity(packs, "fixture:actor").playback();
        final var second = BedrockActorAnimation.serverEntity(packs, "fixture:other").playback();
        assertEquals(firstReads, content.animationReads);
        assertEquals(1F, first.sample(0, input(0, 0)).get("root").rotation().x());
        assertEquals(2F, first.sample(1, input(1, 0)).get("root").rotation().x());
        assertEquals(1F, second.sample(0, input(0, 0)).get("root").rotation().x());

        final var replacement = new CountingContent();
        for (final String file : content.files("", ".json")) {
            replacement.putString(file, content.getString(file));
        }
        replacement.putString("animations/actor.json", animation.formatted(3));
        final var replacementStack = stack(replacement);
        replacement.animationReads = 0;
        final var replaced = BedrockActorAnimation.serverEntity(replacementStack, "fixture:actor").playback();
        assertEquals(3F, replaced.sample(0, input(0, 0)).get("root").rotation().x());
        assertEquals(firstReads, replacement.animationReads);
        assertEquals(2F, first.expression("v.count", -1));
        assertEquals(1F, second.expression("v.count", -1));
    }

    @Test
    void preparesAttachableDescriptionsOnceAcrossItemChangesAndRetiresThemWithThePack() throws Exception {
        final var content = new CountingContent();
        content.putString("manifest.json", content().getString("manifest.json"));
        for (int item = 0; item < 96; item++) {
            content.putString("attachables/item_" + item + ".json", """
                {"minecraft:attachable":{"description":{"identifier":"fixture:item_%d",
                  "animations":{"pose":"animation.item"},"scripts":{"animate":["pose"]}}}}
                """.formatted(item));
        }
        content.putString("animations/item.json", """
                {"animations":{"animation.item":{"loop":true,"bones":{"root":{"position":[1,0,0]}}}}}
                """);
        final var override = content();
        override.putString("attachables/override.json", """
                {"minecraft:attachable":{"description":{"identifier":"fixture:item_0",
                  "animations":{"pose":"animation.override"},"scripts":{"animate":["pose"]}}}}
                """);
        override.putString("animations/override.json", """
                {"animations":{"animation.override":{"loop":true,"bones":{"root":{"position":[3,0,0]}}}}}
                """);
        final var packs = new ResourcePackStorage(List.of(new ResourcePack(override), new ResourcePack(content)));
        content.attachableReads = 0;
        content.animationReads = 0;
        BedrockActorAnimation.prepareEquipment(packs);
        final int descriptionReads = content.attachableReads;
        final int animationReads = content.animationReads;
        assertEquals(96, descriptionReads);
        assertTrue(animationReads > 0);
        for (int item = 0; item < 12; item++) {
            final var graph = BedrockActorAnimation.serverAttachable(packs, "fixture:item_" + item);
            assertEquals(item == 0 ? 3F : 1F, graph.playback().sample(0, input(0, 0)).get("root").position().x());
        }
        assertNull(BedrockActorAnimation.serverAttachable(packs, "fixture:absent"));
        assertEquals(descriptionReads, content.attachableReads);
        assertEquals(animationReads, content.animationReads);

        // A replacement generation restores the inherited description instead of retaining the old override.
        final var replacement = new ResourcePackStorage(List.of(new ResourcePack(content)));
        content.attachableReads = 0;
        final var graph = BedrockActorAnimation.serverAttachable(replacement, "fixture:item_0");
        assertEquals(1F, graph.playback().sample(0, input(0, 0)).get("root").position().x());
        assertEquals(96, content.attachableReads);
        assertEquals(3F, BedrockActorAnimation.serverAttachable(packs, "fixture:item_0")
                .playback().sample(0, input(0, 0)).get("root").position().x());
        assertEquals(96, content.attachableReads);
    }

    @Test
    void backgroundEquipmentPreparationDoesNotBlockCachedActorResources() throws Exception {
        final var cached = content();
        cached.putString("entity/cached.json", """
                {"minecraft:client_entity":{"description":{"identifier":"fixture:cached"}}}
                """);
        final var cachedPacks = stack(cached);
        assertNotNull(BedrockActorAnimation.serverEntity(cachedPacks, "fixture:cached"));
        final var entered = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var blocked = new InMemoryContent() {
            private boolean preparing;
            @Override
            public String getString(final String path) {
                if (this.preparing && path.startsWith("attachables/")) {
                    entered.countDown();
                    try {
                        release.await();
                    } catch (final InterruptedException interrupted) {
                        throw new IllegalStateException(interrupted);
                    }
                }
                return super.getString(path);
            }
        };
        blocked.putString("manifest.json", content().getString("manifest.json"));
        blocked.putString("attachables/item.json", """
                {"minecraft:attachable":{"description":{"identifier":"fixture:item"}}}
                """);
        final var preparingPacks = stack(blocked);
        blocked.preparing = true;
        try (var executor = Executors.newFixedThreadPool(2)) {
            final var preparation = executor.submit(() -> {
                BedrockActorAnimation.prepareEquipment(preparingPacks);
                return null;
            });
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                final var actor = executor.submit(() -> BedrockActorAnimation.serverEntity(cachedPacks, "fixture:cached"));
                assertNotNull(actor.get(5, TimeUnit.SECONDS));
            } finally {
                release.countDown();
            }
            preparation.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void aGeometrySelectedFromAnArrayKeepsItsBonesVisible() throws Exception {
        // The Hive's BedWars item merchant selects "array.geometries[query.property('hive:merchant_skin')]"
        final var content = content();
        content.putString("entity/actor.json", """
            {"minecraft:client_entity":{"description":{"identifier":"fixture:actor",
              "geometry":{"default":"geometry.default","robot":"geometry.robot"},
              "render_controllers":["controller.render.fixture"]}}}
            """);
        content.putString("render_controllers/actor.json", """
            {"render_controllers":{"controller.render.fixture":{
              "arrays":{"geometries":{"array.geometries":["Geometry.default","Geometry.robot"]}},
              "geometry":"array.geometries[q.property('fixture:weight')]"}}}
            """);
        final var playback = BedrockActorAnimation.serverEntity(stack(content), "fixture:actor").playback();
        playback.sample(0, input(0, 0));
        assertTrue(playback.visibility().visible("body"));
        playback.sample(1, input(1, 1));
        // the robot skin is not the default geometry, so its controller adds no body visibility
        assertFalse(playback.visibility().visible("body"));
    }

    private static BedrockActorAnimation.Frame input(final float time, final float weight) {
        final var actor = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1, "fixture:actor", "", 1,
                Set.of(), 0, 0, null, Map.of("fixture:weight", weight));
        return new BedrockActorFrame(time, 0, 0, 0, 1).input(actor);
    }

    private static InMemoryContent content() {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"fixture\",\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
        return content;
    }

    private static ResourcePackStorage stack(final InMemoryContent content) {
        return new ResourcePackStorage(List.of(new ResourcePack(content)));
    }

    private static final class CountingContent extends InMemoryContent {
        private int animationReads;
        private int attachableReads;

        @Override
        public String getString(final String path) {
            if (path.startsWith("attachables/")) {
                this.attachableReads++;
            }
            return super.getString(path);
        }

        @Override
        public byte[] get(final String path) {
            if (path.startsWith("animations/")) {
                this.animationReads++;
            }
            return super.get(path);
        }
    }

}
