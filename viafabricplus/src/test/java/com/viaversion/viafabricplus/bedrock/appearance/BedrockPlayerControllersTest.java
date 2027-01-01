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
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockActorData;
import net.pistonmaster.cubeconverter.resource.BedrockNames;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityData;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class BedrockPlayerControllersTest {

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void selectsAndRemovesThePropertyDrivenHatAfterPreAnimation(final boolean combined) throws Exception {
        final BedrockPlayerControllers controllers = controllers(combined);
        final var hidden = controllers.select(0, Map.of(), Map.of(), Map.of());
        assertTrue(hidden.bodyVisible());
        assertTrue(hidden.surfaces().isEmpty());

        final var visible = controllers.select(1, Map.of("example:hat", 1, "example:animated", true), Map.of(), Map.of());
        assertEquals(1, visible.surfaces().size());
        assertEquals("geometry.hat.second", visible.surfaces().getFirst().geometry());
        assertEquals("textures/hat_second", visible.surfaces().getFirst().textures().getFirst());
        assertEquals(0.5F, visible.surfaces().getFirst().uv().offsetY());
        assertEquals(0.5F, visible.surfaces().getFirst().uv().scaleY());

        final var changed = controllers.select(2, Map.of("example:hat", 0), Map.of(), Map.of());
        assertEquals("geometry.hat.first", changed.surfaces().getFirst().geometry());
        assertEquals(BedrockPlayerControllers.Uv.IDENTITY, changed.surfaces().getFirst().uv());
        assertTrue(controllers.select(3, Map.of(), Map.of(), Map.of()).surfaces().isEmpty());
    }

    @Test
    void honorsServerPlayerVisibilityWithoutReplacingThePlayerSkinTexture() throws Exception {
        final var invisible = controllers(false).select(0, Map.of("example:hat", 1), Map.of("mark_variant", 255), Map.of());
        assertFalse(invisible.bodyVisible());
        assertTrue(invisible.surfaces().isEmpty());

        final var complete = controllers(false).select(1, Map.of("example:hat", 1), Map.of(), Map.of(), Map.of(), true);
        assertTrue(complete.bodyVisible());
        assertEquals(2, complete.surfaces().size());
        assertTrue(complete.surfaces().getFirst().nativeBody());
        assertFalse(complete.surfaces().getLast().nativeBody());
    }

    @Test
    void evaluatesLongScriptsAndSplitExpressionsInOnePersistentActorScope() throws Exception {
        final String increments = "v.counter=v.counter+1;".repeat(240);
        final var scripts = BedrockActorData.Scripts.builder()
                .initialize(List.of("v.counter=0;"))
                .preAnimation(List.of(
                increments + "v.visible=q.property('visible') ?",
                "v.counter==q.property('expected') : 0;"
        )).build();
        final var controllers = controllers(scripts);
        assertTrue(controllers.select(0, Map.of("visible", true, "expected", 240), Map.of(), Map.of()).bodyVisible());
        assertTrue(controllers.select(1, Map.of("visible", true, "expected", 480), Map.of(), Map.of()).bodyVisible());
        assertFalse(controllers.select(2, Map.of("visible", false), Map.of(), Map.of()).bodyVisible());
    }

    @Test
    void evaluatesAttachableContextVisibilityAndParentSetupInPersistentScopes() throws Exception {
        final var entity = BedrockEntityData.builder("test:worn")
                .scripts(BedrockActorData.Scripts.builder()
                        .preAnimation(List.of("v.first_person=c.is_first_person;")).build())
                .controllers(List.of(new BedrockActorData.RenderController("test:controller", "")))
                .materials(Map.of("default", "entity_alphatest"))
                .textures(Map.of("default", "textures/worn"))
                .geometries(Map.of("default", "geometry.worn")).build();
        final var controller = BedrockRenderController.builder("test:controller")
                .material("*", "Material.default")
                .geometryExpression("Geometry.default")
                .texture("Texture.default")
                .lightColorMultiplierExpression("1")
                .partVisibility(List.of(new BedrockRenderController.BoneVisibility("*", "!v.first_person && !q.is_invisible"),
                        new BedrockRenderController.BoneVisibility("detail", "v.parent_value == 7"))).build();
        final var renderer = new BedrockPlayerControllers(entity, Map.of(controller.identifier(), controller));
        renderer.parentSetup(List.of("v.parent_value = context.parent_value;"), Map.of("parent_value", 7));
        final var thirdPerson = renderer.select(0, Map.of(), Map.of("is_invisible", false), Map.of(), Map.of("is_first_person", 0));
        assertTrue(thirdPerson.surfaces().getFirst().visibility().getFirst().visible());
        assertTrue(thirdPerson.surfaces().getFirst().visibility().getLast().visible());
        final var firstPerson = renderer.select(1, Map.of(), Map.of("is_invisible", false), Map.of(), Map.of("is_first_person", 1));
        assertFalse(firstPerson.surfaces().getFirst().visibility().getFirst().visible());
        assertTrue(firstPerson.surfaces().getFirst().visibility().getLast().visible());
        final var invisible = renderer.select(2, Map.of(), Map.of("is_invisible", true), Map.of(), Map.of("is_first_person", 0));
        assertFalse(invisible.surfaces().getFirst().visibility().getFirst().visible());
    }

    @Test
    void resolvesOnlyDeclaredControllersWhenCreatingAnEquipmentScope() throws Exception {
        final var entity = BedrockEntityData.builder("test:item")
                .controllers(List.of(new BedrockActorData.RenderController("test:used", "")))
                .materials(Map.of("default", "entity_alphatest"))
                .textures(Map.of("default", "textures/item"))
                .geometries(Map.of("default", "geometry.item")).build();
        final var controller = BedrockRenderController.builder("test:used")
                .material("*", "Material.default")
                .geometryExpression("Geometry.default")
                .texture("Texture.default")
                .lightColorMultiplierExpression("1")
                .partVisibility(List.of(new BedrockRenderController.BoneVisibility("root", "1"))).build();
        final var definitions = new CountingControllers();
        definitions.put(controller.identifier(), controller);
        for (int index = 0; index < 2048; index++) {
            definitions.put("test:unused_" + index, controller);
        }
        for (int lifetime = 0; lifetime < 12; lifetime++) {
            final var scope = new BedrockPlayerControllers(entity, definitions);
            final var selection = scope.select(0, Map.of(), Map.of(), Map.of());
            assertEquals(1, selection.surfaces().size());
            assertTrue(selection.surfaces().getFirst().visibility().getFirst().matches("root"));
        }
        assertEquals(12, definitions.lookups);
        assertEquals(0, definitions.scans);
    }

    @Test
    void evaluatesControllerColorsAndDefaultsMissingChannelsToWhite() throws Exception {
        final var entity = BedrockEntityData.builder("test:actor")
                .controllers(List.of(new BedrockActorData.RenderController("test:c", "")))
                .materials(Map.of("default", "entity_alphatest"))
                .textures(Map.of("default", "textures/actor"))
                .geometries(Map.of("default", "geometry.actor")).build();
        final var controller = BedrockRenderController.builder("test:c")
                .material("*", "Material.default")
                .geometryExpression("Geometry.default")
                .texture("Texture.default").build();
        final var color = BedrockControllerColor.read(JsonParser.parseString(
                "{\"a\":\"0.7\",\"r\":\"this\"}").getAsJsonObject());
        final var selection = new BedrockPlayerControllers(entity, Map.of("test:c", controller),
                Map.of(), Map.of("test:c", color)).select(0, Map.of(), Map.of(), Map.of());
        assertEquals(new BedrockActorTint(1, 1, 1, .7F), selection.surfaces().getFirst().color());
        assertNull(new BedrockPlayerControllers(entity, Map.of("test:c", controller))
                .select(0, Map.of(), Map.of(), Map.of()).surfaces().getFirst().color());
    }

    private static BedrockPlayerControllers controllers(final boolean combined) {
        final var scripts = BedrockActorData.Scripts.builder()
                .initialize(List.of("v.show_hat = 0;"))
                .preAnimation(List.of(
                "v.visible = q.mark_variant != 255;",
                "v.show_hat = q.has_property('example:hat'); v.hat = q.property('example:hat');",
                combined ? "v.frames = q.has_property('example:animated') && q.property('example:animated') ? 2 : 1;"
                        : "v.animated = q.has_property('example:animated') && q.property('example:animated'); v.frames = v.animated ? 2 : 1;"
        )).build();
        return controllers(scripts);
    }

    private static BedrockPlayerControllers controllers(final BedrockActorData.Scripts scripts) {
        final var entity = BedrockEntityData.builder("minecraft:player")
                .scripts(scripts)
                .controllers(List.of(
                    new BedrockActorData.RenderController("controller.render.body", "v.visible"),
                    new BedrockActorData.RenderController("controller.render.hat", "v.visible && v.show_hat")
        ))
                .materials(Map.of("default", "entity_alphatest"))
                .textures(Map.of("default", "textures/entity/steve", "first", "textures/hat_first", "second", "textures/hat_second"))
                .geometries(Map.of("default", "geometry.humanoid.custom", "first", "geometry.hat.first", "second", "geometry.hat.second")).build();
        final var body = BedrockRenderController.builder("controller.render.body")
                .material("*", "Material.default")
                .geometryExpression("Geometry.default")
                .texture("Texture.default")
                .lightColorMultiplierExpression("1.0").build();
        final var hat = BedrockRenderController.builder("controller.render.hat")
                .material("*", "Material.default")
                .geometryExpression("Array.models[v.hat]")
                .texture("Array.textures[v.hat]")
                .textures(List.of(new BedrockRenderController.Array("Array.textures", List.of("Array.hats", "Texture.first")),
                        new BedrockRenderController.Array("Array.hats", List.of("Texture.first", "Texture.second"))))
                .geometries(List.of(new BedrockRenderController.Array("Array.models", List.of("Geometry.first", "Geometry.second"))))
                .lightColorMultiplierExpression("1.0").build();
        return new BedrockPlayerControllers(entity, Map.of(body.identifier(), body, hat.identifier(), hat), Map.of(hat.identifier(),
                new BedrockPlayerControllers.UvAnimation("0", "math.mod(math.floor(q.life_time * 7), v.frames) / v.frames", "1", "1 / v.frames")));
    }

    @Test
    void samplesTintAndUvOverridesByTheControllerReference() throws Exception {
        final var actor = BedrockEntityData.builder("test:mixed")
                .controllers(List.of(new BedrockActorData.RenderController("controller.render.BODY", "")))
                .textures(Map.of("default", "textures/armor"))
                .geometries(Map.of("default", "geometry.armor")).build();
        final var body = BedrockRenderController.builder("controller.render.body")
                .geometryExpression("Geometry.default").texture("Texture.default")
                .lightColorMultiplierExpression("1").build();
        final var renderer = new BedrockPlayerControllers(actor, BedrockNames.index(Map.of(body.identifier(), body)),
                Map.of(body.identifier(), new BedrockPlayerControllers.UvAnimation("0", ".5", "1", "1")),
                Map.of(body.identifier(), new BedrockControllerColor(".25", "1", "1", "1")));
        final var draw = renderer.select(0, Map.of(), Map.of(), Map.of(), Map.of(), true).surfaces().getFirst();
        assertEquals(.5F, draw.uv().offsetY());
        assertEquals(.25F, draw.color().red());
    }

    private static final class CountingControllers extends HashMap<String, BedrockRenderController> {
        private int scans;
        private int lookups;

        @Override
        public BedrockRenderController get(final Object key) {
            this.lookups++;
            return super.get(key);
        }

        @Override
        public Set<Map.Entry<String, BedrockRenderController>> entrySet() {
            this.scans++;
            return super.entrySet();
        }
    }

}
