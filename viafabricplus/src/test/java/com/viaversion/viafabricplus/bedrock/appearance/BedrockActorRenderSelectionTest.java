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

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockActorData;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityData;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import net.pistonmaster.cubeconverter.parser.bedrock.controller.BedrockControllerParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorRenderSelectionTest {

    @Test
    void readsLightingBeforeMaterialScriptsAndKeepsTheLastAssignment() throws Exception {
        final var entity = BedrockEntityData.builder("minecraft:player")
                .scripts(BedrockActorData.Scripts.builder()
                        .preAnimation(List.of("v.trace=0.25;")).build())
                .controllers(List.of(new BedrockActorData.RenderController("controller.render.actor", "")))
                .materials(Map.of("base", "entity_alphatest", "glow", "entity_emissive_alpha"))
                .textures(Map.of("default", "textures/custom"))
                .geometries(Map.of("default", "geometry.custom")).build();
        final var controller = BedrockControllerParser.parse("""
                {"render_controllers":{"controller.render.actor":{
                    "geometry":"Geometry.default","textures":["Texture.default"],
                    "materials":[
                        {"*":"v.trace=1;return Material.base;"},
                        {"Arm*":"v.trace=v.trace+1;return Material.glow;"},
                        {"*":"v.trace==2?Material.base:Material.glow"}],
                    "light_color_multiplier":"v.trace"}}}
                """).getFirst();
        final var selection = new BedrockPlayerControllers(entity, Map.of(controller.identifier(), controller));
        final var surface = selection.select(0, Map.of(), Map.of(), Map.of()).surfaces().getFirst();
        assertEquals(0.25F, surface.lightMultiplier());
        assertEquals(List.of("Arm*", "*"), List.copyOf(surface.materials().keySet()));
        assertEquals("entity_emissive_alpha", surface.materials().get("Arm*"));
        assertThrows(UnsupportedOperationException.class, () -> surface.materials().clear());
        assertEquals("entity_alphatest", surface.materials().get("*"));
    }

    @Test
    void secondarySamplersPreserveExpressionsWithoutDrawingOrChangingBodyVisibility() throws Exception {
        final var entity = BedrockEntityData.builder("minecraft:player")
                .scripts(BedrockActorData.Scripts.builder()
                        .preAnimation(List.of("v.counter=0;")).build())
                .controllers(List.of(new BedrockActorData.RenderController("first", ""),
                        new BedrockActorData.RenderController("second", "v.counter==1")))
                .materials(Map.of("default", "entity_alphatest"))
                .textures(Map.of("default", "textures/entity/steve", "custom", "textures/custom"))
                .geometries(Map.of("default", "geometry.humanoid.custom")).build();
        final var first = BedrockRenderController.builder("first")
                .material("*", "Material.default")
                .geometryExpression("Geometry.default")
                .textureExpressions(List.of("q.property('body') ? Texture.default : Texture.custom",
                        "v.counter=v.counter+1;return Texture.default;"))
                .lightColorMultiplierExpression("1").build();
        final var second = BedrockRenderController.builder("second")
                .material("*", "Material.default")
                .geometryExpression("Geometry.default")
                .texture("Texture.custom")
                .lightColorMultiplierExpression("v.counter").build();
        final var selection = new BedrockPlayerControllers(entity, Map.of("first", first, "second", second));
        final var custom = selection.select(0, Map.of("body", false), Map.of(), Map.of());
        assertFalse(custom.bodyVisible());
        assertEquals(2, custom.surfaces().size());
        assertTrue(custom.surfaces().stream().noneMatch(BedrockPlayerControllers.Surface::nativeBody));
        assertEquals(1F, custom.surfaces().getLast().lightMultiplier());
        final var body = selection.select(1, Map.of("body", true), Map.of(), Map.of());
        assertTrue(body.bodyVisible());
        assertEquals(1, body.surfaces().size());
        assertEquals(1F, body.surfaces().getFirst().lightMultiplier());
    }

    @Test
    void selectsAllSurfacesAfterAnimationAndScaleInAnIndependentPerspective() throws Exception {
        final var definition = JsonParser.parseString("""
                {"minecraft:client_entity":{"description":{"identifier":"minecraft:player",
                 "animations":{"pose":"controller.pose"},
                 "scripts":{"initialize":["v.counter=0;"],
                 "pre_animation":["v.counter=v.counter+1;v.view=c.is_first_person;"],
                 "scale":"v.counter=v.counter+10;return 0.9375;","animate":["pose"]}}}}
                """).getAsJsonObject();
        final var controllers = JsonParser.parseString("""
                {"animation_controllers":{"controller.pose":{"states":{"default":{
                 "on_entry":["v.pick=1;"]}}}}}
                """).getAsJsonObject();
        final var graph = BedrockActorAnimation.read(BedrockResourceLibrary.read(Map.of(
                "library/vanilla/entity/player.entity.json", definition.toString().getBytes(StandardCharsets.UTF_8),
                "library/vanilla/animation_controllers/pose.json", controllers.toString().getBytes(StandardCharsets.UTF_8))), BedrockClassicOptions.EMPTY);
        final var entity = BedrockEntityData.builder("minecraft:player")
                .scripts(BedrockActorData.Scripts.builder()
                        .initialize(List.of("v.counter=999;"))
                        .preAnimation(List.of("v.pick=0;")).build())
                .controllers(List.of(new BedrockActorData.RenderController("controller.hands", "v.view && v.counter==11"),
                        new BedrockActorData.RenderController("controller.body", "!v.view")))
                .materials(Map.of("default", "entity_alphatest"))
                .textures(Map.of("default", "textures/entity/steve"))
                .geometries(Map.of("default", "geometry.humanoid.custom", "hands", "geometry.hands")).build();
        final var handsController = BedrockRenderController.builder("controller.hands")
                .material("*", "Material.default")
                .geometryExpression("Array.models[v.pick]")
                .textureExpressions(List.of("Texture.default", "Texture.default"))
                .geometries(List.of(new BedrockRenderController.Array("Array.models", List.of("Geometry.default", "Geometry.hands"))))
                .ignoreLighting(true)
                .lightColorMultiplierExpression("v.counter/11")
                .uvAnimation(new BedrockRenderController.UvAnimation("v.pick/4", "0", "0.5", "1"))
                .partVisibility(List.of(new BedrockRenderController.BoneVisibility("*", "0"), new BedrockRenderController.BoneVisibility("right*", "v.view"))).build();
        final var bodyController = BedrockRenderController.builder("controller.body")
                .material("*", "Material.default")
                .geometryExpression("Geometry.default")
                .texture("Texture.default")
                .lightColorMultiplierExpression("1").build();
        final var selection = new BedrockPlayerControllers(entity, Map.of("controller.hands", handsController, "controller.body", bodyController));
        final var body = graph.playback();
        final var hands = body.fork();
        body.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of(), Map.of("is_first_person", 0)));
        hands.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of(), Map.of("is_first_person", 1)));
        hands.scale();
        final var draws = hands.renderControllers(selection);
        assertFalse(draws.bodyVisible());
        assertEquals(1, draws.surfaces().size());
        final var surface = draws.surfaces().getFirst();
        assertEquals(2, surface.textures().size());
        assertThrows(UnsupportedOperationException.class, () -> surface.textures().clear());
        assertEquals("geometry.hands", surface.geometry());
        assertTrue(surface.ignoreLighting());
        assertEquals(1F, surface.lightMultiplier());
        assertEquals(new BedrockPlayerControllers.Uv(.25F, 0, .5F, 1), surface.uv());
        assertTrue(surface.visibility().get(1).visible());
        assertTrue(surface.visibility().get(1).matches("rightArm"));
        assertEquals(draws, hands.renderControllers(selection));
        final var original = body.renderControllers(selection);
        assertTrue(original.bodyVisible());
        assertEquals(1, original.surfaces().size());
        assertTrue(original.surfaces().getFirst().nativeBody());
        assertEquals(draws, hands.renderControllers(selection));
    }

}
