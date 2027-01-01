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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockCustomActorModelTest {

    @Test
    void preservesDistinctAuthoredNamesAndResetsSharedModelsBeforeEachActor() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.actor","texture_width":16,"texture_height":16},
              "bones":[{"name":"root","pivot":[0,0,0]},
                {"name":"root_bone","pivot":[0,0,0]},
                {"name":"rootbone","pivot":[0,0,0]}]}]}
            """).getFirst();
        final var model = BedrockGeometry.actorModel(geometry);
        final var zero = new BedrockBoneAnimation.Vector(0, 0, 0);
        final var one = new BedrockBoneAnimation.Vector(1, 1, 1);
        model.pose(Map.of("root_bone", new BedrockBoneAnimation.Transform(zero,
                new BedrockBoneAnimation.Vector(0, 45, 0), one, false),
                "rootbone", new BedrockBoneAnimation.Transform(zero,
                    new BedrockBoneAnimation.Vector(0, 90, 0), one, false)));
        assertEquals((float) Math.toRadians(45), model.model().root().getChild("root_bone").yRot, .00001F);
        assertEquals((float) Math.toRadians(90), model.model().root().getChild("rootbone").yRot, .00001F);
        assertEquals(0F, model.model().root().getChild("root").yRot);
        model.pose(Map.of());
        assertEquals(0F, model.model().root().getChild("root_bone").yRot);
        assertEquals(0F, model.model().root().getChild("rootbone").yRot);
    }

    @Test
    void scalesLocatorOffsetsAroundTheActorOriginAndPreservesWorldTranslation() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
            {"minecraft:geometry":[{"description":{"identifier":"geometry.actor","texture_width":16,"texture_height":16},
              "bones":[{"name":"hand","pivot":[0,16,0]}]}]}
            """).getFirst();
        final var model = BedrockGeometry.actorModel(geometry);
        final var locator = new BedrockModelLocators.Locator("hand", 4, 0, 0, 0, 0, 0, false);
        final Vec3 origin = new Vec3(10, 20, 30);
        final var ordinary = model.worldLocator(locator, origin, 180, 1);
        final var scaled = model.worldLocator(locator, origin, 180, 2);
        assertEquals((ordinary.m30() - 10) * 2 + 10, scaled.m30(), .00001F);
        assertEquals((ordinary.m31() - 20) * 2 + 20, scaled.m31(), .00001F);
        assertEquals((ordinary.m32() - 30) * 2 + 30, scaled.m32(), .00001F);
        final var normal = scaled.transformDirection(new Vector3f(1, 0, 0));
        assertEquals(2F, normal.length(), .00001F);
        final var scriptScaled = model.worldLocator(locator, origin, 180, 2,
                new BedrockBoneAnimation.Vector(3, 4, 5));
        assertEquals((scaled.m30() - 10) * 3 + 10, scriptScaled.m30(), .00001F);
        assertEquals((scaled.m31() - 20) * 4 + 20, scriptScaled.m31(), .00001F);
        assertEquals((scaled.m32() - 30) * 5 + 30, scriptScaled.m32(), .00001F);
        assertEquals(6F, scriptScaled.transformDirection(new Vector3f(1, 0, 0)).length(), .00001F);
        assertEquals(8F, scriptScaled.transformDirection(new Vector3f(0, 1, 0)).length(), .00001F);
    }

}
