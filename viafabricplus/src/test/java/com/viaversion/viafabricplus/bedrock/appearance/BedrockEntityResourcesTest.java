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

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import com.viaversion.viafabricplus.bedrock.render.BedrockSpawnerPreview;
import org.joml.Vector3f;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import org.mockito.Mockito;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockEntityResourcesTest {

    @Test
    void spawnerFitsVisibleModelBoundsBeforeApplyingTheServerScale() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var pack = layer(Map.of(
                "entity/test.json", bytes("""
                        {"format_version":"1.10.0","minecraft:client_entity":{"description":{
                          "identifier":"test:actor","geometry":{"default":"geometry.sample"}}}}
                        """),
                "models/entity/test.geo.json", bytes("""
                        {"format_version":"1.12.0","minecraft:geometry":[{"description":{
                          "identifier":"geometry.sample","visible_bounds_width":4,"visible_bounds_height":2,
                          "texture_width":16,"texture_height":16},"bones":[{"name":"root"}]}]}
                        """)));
        final var definition = BedrockEntityResources.merge(BedrockResourceLibrary.empty(BaseGameVersion.CURRENT),
                List.of(pack), "test:actor");
        final var preview = new BedrockSpawnerPreview();
        preview.fit(definition.packs(), "test:actor", 1.5F);
        assertEquals(0.375F, preview.scale);
        final var pose = new PoseStack();
        preview.transform(pose);
        final var feet = pose.last().pose().transformPosition(new Vector3f());
        assertEquals(0.15359F, feet.y(), 0.00001F);
        assertEquals(0.7F, feet.z(), 0.00001F);

        preview.fit(definition.packs(), "test:actor", Float.NaN);
        assertEquals(0.25F, preview.scale);
        preview.scale = 0.3F;
        preview.fit(null, "test:actor", 2F);
        assertFalse(preview.hasModelBounds());
        assertEquals(0.6F, preview.scale);
    }

    @Test
    void keepsConditionalAndSharedControllerFilesAndSkipsUnrelatedActors() throws Exception {
        final var pack = layer(Map.of(
                "entity/test.json", bytes("""
                        {"format_version":"1.10.0","minecraft:client_entity":{"description":{
                          "identifier":"test:actor","render_controllers":["controller.render.base",
                            {"controller.render.extra":"query.is_baby"}]}}}
                        """),
                "render_controllers/base.json", bytes("""
                        {"render_controllers":{"controller.render.base":{"textures":["Texture.default"]}}}
                        """),
                "render_controllers/shared.json", bytes("""
                        {"render_controllers":{"controller.render.other":{},
                          "controller.render.extra":{"textures":["Texture.baby"]}}}
                        """),
                "render_controllers/unrelated.json", bytes("""
                        {"render_controllers":{"controller.render.unrelated":{}}}
                        """)));
        final var definition = BedrockEntityResources.merge(BedrockResourceLibrary.empty(BaseGameVersion.CURRENT),
                List.of(pack), "test:actor");
        final var controllers = definition.packs().getRenderControllers();
        assertEquals(List.of("Texture.default"), controllers.get("controller.render.base").textureExpressions());
        assertEquals(List.of("Texture.baby"), controllers.get("controller.render.extra").textureExpressions());
        assertNull(controllers.get("controller.render.unrelated"));
    }

    @Test
    void resolvedActorsKeepLegacyRootsAndModernScriptLiterals() throws Exception {
        final var base = layer(Map.of("entity/test.json", bytes("""
                {"format_version":"1.8.0","minecraft:client_entity":{"description":{"identifier":"test:actor",
                 "animations":{"pose":"animation.pose"},"animation_controllers":[{"walk":"controller.animation.walk"}]}}}
                """)));
        final var overlay = layer(Map.of("entity/test.json", bytes("""
                {"format_version":"1.26.0","minecraft:client_entity":{"description":{"identifier":"test:actor",
                 "scripts":{"pre_animation":["v.name='HEAD';"]}}}}
                """)));
        final var definition = BedrockEntityResources.merge(BedrockResourceLibrary.empty(BaseGameVersion.CURRENT),
                List.of(base, overlay), "test:actor");
        final var actor = definition.packs().resources().entities().get("test:actor");
        assertEquals("controller.animation.walk", actor.animationControllers().getFirst().identifier());
        assertEquals(List.of("v.name='HEAD';"), actor.scripts().preAnimation());
    }

    @Test
    void mergesAnimationOnlyOverridesAndKeepsNativePlayerControllersAndServerProvenance() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var override = layer(Map.of("animations/override.json", bytes("""
                {"format_version":"1.10.0","animations":{"animation.humanoid.base_pose":{
                 "loop":true,"bones":{"head":{"rotation":[17,0,0]}}}}}
                """)));
        final var definition = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(override), "minecraft:player");
        final var packs = definition.packs();
        assertNotNull(packs.resources().entities().get("minecraft:player"));
        assertFalse(packs.getRenderControllers().renderControllers().isEmpty());
        assertTrue(packs.getPackStackBottomToTop().stream().anyMatch(packs::isServerPack));
        final var graph = definition.animation().playback();
        final var pose = graph.sample(0, new BedrockActorAnimation.Frame(Map.of("is_alive", true),
                Map.of("is_first_person", 0F, "is_paperdoll", 0F, "map_face_icon", 0F)), false, null, null);
        assertEquals(17F, pose.get("head").rotation().x(), .001F);
    }

    @Test
    void normalizesOnlyTheRequestedActorsModelsAndHonorsHigherTextureAndControllerOverrides() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var lower = layer(Map.of("textures/entity/endercrystal/endercrystal.png", new byte[]{3}));
        final var higher = layer(Map.of(
                "textures/entity/endercrystal/endercrystal.png", new byte[]{9},
                "textures/entity/endercrystal/endercrystal_alt.png", new byte[]{8},
                "render_controllers/crystal.json", bytes("""
                 {"render_controllers":{"controller.render.ender_crystal":{
                   "geometry":"Geometry.default","materials":[{"*":"Material.default"}],"textures":["Texture.beam"]}}}
                 """)));
        final var definition = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(lower, higher), "minecraft:ender_crystal");
        final var packs = definition.packs();
        assertEquals(1, packs.getModels().entityModels().size());
        assertNotNull(packs.getModels().entityModels().get("geometry.ender_crystal"));
        final var controller = packs.getRenderControllers().renderControllers().get("controller.render.ender_crystal");
        assertEquals(1, controller.textureExpressions().size());
        final var first = packs.getPackStackTopToBottom().stream().filter(pack -> pack.content().contains("textures/entity/endercrystal/endercrystal.png")).findFirst().orElseThrow();
        assertArrayEquals(new byte[]{9}, first.content().get("textures/entity/endercrystal/endercrystal.png"));
        assertFalse(first.content().contains("textures/entity/endercrystal/endercrystal_alt.png"));
    }

    @Test
    void keepsCompleteEffectDependenciesOutsideFilteredActorGeometry() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var parent = BedrockParticleEffectTest.burst();
        final var effect = parent.getAsJsonObject("particle_effect");
        effect.add("events", JsonParser.parseString("""
                {"child":{"particle_effect":{"effect":"test:child","type":"particle"}}}
                """));
        final var child = BedrockParticleEffectTest.burst();
        child.getAsJsonObject("particle_effect").getAsJsonObject("description").addProperty("identifier", "test:child");
        final var lower = layer(Map.of(
                "entity/player.json", bytes("""
                {"minecraft:client_entity":{"description":{"identifier":"minecraft:player",
                 "animations":{"effect":"animation.test.effect"},"scripts":{"animate":["effect"]},
                 "particle_effects":{"cue":"test:burst"}}}}
                """),
                "animations/effect.json", bytes("""
                {"animations":{"animation.test.effect":{"animation_length":1,
                 "particle_effects":{"0.1":{"effect":"cue"}}}}}
                """),
                "particles/parent.json", bytes(parent.toString()), "particles/child.json", bytes(child.toString()),
                "textures/particles/test.png", new byte[]{3}));
        final var upper = layer(Map.of("textures/particles/test.tga", new byte[]{9}));
        final var definition = BedrockEntityResources.merge(BedrockBuiltinAssets.load().library(), List.of(lower, upper), "minecraft:player");
        assertTrue(definition.packs().getPackStackBottomToTop().stream()
                .noneMatch(pack -> pack.content().contains("particles/parent.json")));
        final var cues = new ArrayList<BedrockActorAnimation.ParticleCue>();
        final var actor = definition.animation().playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        actor.sample(0, frame, true, null, cues::add);
        actor.sample(.2F, frame, true, null, cues::add);
        assertEquals(1, cues.size());
        final var resources = new AtomicReference<BedrockResourceLibrary>();
        try (var _ = Mockito.mockStatic(BedrockParticlePlayback.class, invocation -> {
            resources.set(invocation.getArgument(0));
            return CompletableFuture.completedFuture(true);
        })) {
            cues.getFirst().play(Vec3.ZERO, () -> null);
        }
        final var resolved = BedrockParticleEffect.read(resources.get().particle("test:burst"));
        assertEquals(Set.of("test:child"), resolved.childEffects());
        final var emitter = BedrockParticleEffect.read(resources.get().particle("test:child"))
                .emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(2, emitter.size());
        assertArrayEquals(new byte[]{9}, resources.get().particleTexture("textures/particles/test"));
    }

    @Test
    void resolvesOcclusionFromTheAcceptedMaterialGenerationBeforeAnyDraw() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/assets/viafabricplus-bedrock/builtin/manifest.json") != null);
        final var builtin = BedrockBuiltinAssets.load().library();
        final var ordinary = BedrockEntityResources.merge(builtin, List.of(), "minecraft:ender_crystal");
        assertFalse(ordinary.ignoresOcclusion());
        final var overlay = layer(Map.of("materials/overlay.material", bytes("""
                {"materials":{"entity_alphatest:entity_nocull":{"defines":["USE_OVERLAY","ALPHA_TEST"],
                  "depthFunc":"Always"}}}
                """)));
        final var accepted = BedrockEntityResources.merge(builtin, List.of(overlay), "minecraft:ender_crystal");
        assertTrue(accepted.ignoresOcclusion());
        assertFalse(BedrockEntityResources.merge(builtin, List.of(), "minecraft:ender_crystal").ignoresOcclusion());
    }

    private static NativeActorLibrary.Layer layer(final Map<String, byte[]> resources) {
        final var files = new HashMap<>(resources);
        files.put("manifest.json", bytes("{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0]}}"));
        return new NativeActorLibrary.Layer(true, files);
    }

    private static byte[] bytes(final String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

}
