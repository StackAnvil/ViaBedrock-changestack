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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockPlayerControllers;
import java.util.List;
import java.util.Map;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockActorData;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityData;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockHeldGlintMaterialsTest {

    @Test
    void followsEnchantmentChangesInTheSameItemControllerAndKeepsTextureOrder() throws Exception {
        final String primary = "textures/base";
        final String secondary = "textures/enchanted";
        final var entity = BedrockEntityData.builder("test:held")
                .controllers(List.of(new BedrockActorData.RenderController("test:item", "")))
                .materials(Map.of("default", "entity_alphatest", "enchanted", "entity_alphatest_glint"))
                .textures(Map.of("default", primary, "enchanted", secondary))
                .geometries(Map.of("default", "geometry.item")).build();
        final var controller = BedrockRenderController.builder("test:item")
                .materialAssignments(List.of(new BedrockRenderController.MaterialAssignment(
                    "*", "variable.is_patterned ? (variable.is_enchanted ? material.pattern_enchanted : material.pattern) : (variable.is_enchanted ? material.enchanted : material.default)")))
                .geometryExpression("geometry.default")
                .textureExpressions(List.of("texture.default", "texture.enchanted"))
                .lightColorMultiplierExpression("1").build();
        final var renderer = new BedrockPlayerControllers(entity, Map.of(controller.identifier(), controller));
        final var materials = BedrockActorMaterialDefinitions.read(List.of());
        int frame = 0;
        for (final float enchanted : new float[] {0, 1, 1, 0}) {
            final var selected = renderer.select(frame++, Map.of(), Map.of(), Map.of("is_enchanted", enchanted, "is_patterned", 0F),
                    Map.of("is_first_person", 1F, "item_slot", "off_hand")).surfaces().getFirst();
            assertEquals(primary, selected.textures().getFirst());
            assertEquals(secondary, selected.textures().get(1));
            final var material = materials.heldItemMaterial(selected.materials().get("*")).orElseThrow();
            assertEquals(enchanted != 0, material.glint());
            assertEquals(enchanted == 0 ? 1 : 2, material.textureCount());
            assertEquals(enchanted == 0, materials.material(selected.materials().get("*")).isPresent());
        }
    }

}
