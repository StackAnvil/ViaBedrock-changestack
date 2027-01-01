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

import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockGuiActorAppearanceTest {

    @Test
    void samplesVariantSelectionAndPoseInSeparatePersistentPerspectives() throws Exception {
        final var library = BedrockResourceLibrary.read(Map.of(
            "library/vanilla/entity/probe.json", bytes("""
                {"minecraft:client_entity":{"description":{"identifier":"test:probe",
                 "materials":{"default":"npc"},"geometry":{"default":"geometry.probe"},
                 "textures":{"first":"textures/first","second":"textures/second"},
                 "animations":{"pose":"animation.probe"},"scripts":{"initialize":["v.counter=0;"],
                   "pre_animation":["v.counter=v.counter+1;"],"animate":["pose"]},
                 "render_controllers":["controller.render.PROBE"]}}}
                """),
            "library/vanilla/animations/probe.json", bytes("""
                {"animations":{"animation.probe":{"loop":true,"bones":{"head":{
                  "position":["v.counter",0,0],"rotation":["q.target_x_rotation","q.target_y_rotation",0]}}}}}
                """),
            "library/vanilla/render_controllers/probe.json", bytes("""
                {"render_controllers":{"controller.render.probe":{
                  "arrays":{"textures":{"Array.skins":["Texture.first","Texture.second"]}},
                  "geometry":"Geometry.default","materials":[{"*":"Material.default"}],
                  "textures":["Array.skins[q.variant + q.mark_variant]"],"part_visibility":[{"*":"q.is_in_ui"}]}}}
                """),
            "library/vanilla/materials/probe.material", bytes("""
                {"materials":{"npc:entity_alphatest":{}}}
                """)));
        final var first = BedrockGuiActorAppearance.load(library, "test:probe");
        final var second = BedrockGuiActorAppearance.load(library, "test:probe");
        try (var context = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID())) {
            final var a = sample(context, first, 0, 0, 0);
            final var b = sample(context, first, 1, 1, 0);
            final var c = sample(context, second, 0, 0, 1);
            assertEquals(1, a.pose().get("head").position().x());
            assertEquals(2, b.pose().get("head").position().x());
            assertEquals(1, c.pose().get("head").position().x());
            assertEquals(12, b.pose().get("head").rotation().x());
            assertEquals(-8, b.pose().get("head").rotation().y());
            assertNotEquals(a.draws().surfaces().getFirst().textures().getFirst(), b.draws().surfaces().getFirst().textures().getFirst());
            assertEquals(b.draws(), c.draws());
            assertTrue(b.draws().surfaces().getFirst().visibility().getFirst().visible());
            assertTrue(b.draws().surfaces().getFirst().materials().values().stream().allMatch(name -> first.materials().material(name).isPresent()));
        }
        assertThrows(IllegalStateException.class, () -> first.sample(2, null, 0, 0, 0, 0));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_NPC_ASSETS", matches = ".+")
    void resolvesEveryLicensedNpcVariantWithItsNativeGeometryTextureAndMaterial() throws Exception {
        final var library = BedrockBuiltinAssets.load().library();
        final var appearance = BedrockGuiActorAppearance.load(library, "minecraft:npc");
        final var selected = new HashSet<String>();
        try (var context = new BedrockGuiActorContext(UUID.randomUUID(), UUID.randomUUID())) {
            for (int variant = 0; variant < 60; variant++) {
                final var frame = sample(context, appearance, variant / 60F, variant, 0);
                assertEquals(1, frame.draws().surfaces().size());
                final var draw = frame.draws().surfaces().getFirst();
                assertTrue(selected.add(draw.textures().getFirst()));
                assertFalse(appearance.model(draw.geometry()).bones().isEmpty());
                assertNotNull(appearance.image(draw.textures().getFirst()));
                assertTrue(draw.materials().values().stream().allMatch(name -> appearance.materials().material(name).isPresent()));
                assertFalse(frame.pose().isEmpty());
            }
        }
    }

    private static BedrockGuiActorAppearance.Frame sample(final BedrockGuiActorContext context,
            final BedrockGuiActorAppearance appearance, final float seconds, final int variant, final int markVariant) {
        context.camera(12, -8);
        return context.scoped(() -> {
            try {
                return appearance.sample(seconds, null, variant, markVariant, 12, -8);
            } catch (final IOException error) {
                throw new UncheckedIOException(error);
            }
        });
    }

    private static byte[] bytes(final String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

}
