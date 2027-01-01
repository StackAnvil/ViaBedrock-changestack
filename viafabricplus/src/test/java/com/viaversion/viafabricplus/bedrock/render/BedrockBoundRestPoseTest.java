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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableBindings;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import java.util.Map;
import java.util.Set;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

final class BedrockBoundRestPoseTest {

    @Test
    void matchesEquippedNativeShieldDuringIdleBlockingAndRelease() {
        final float[][] expected = {new float[]{-0.996614575F, 0.0435131304F, -0.0697565526F, 0F, 0.0448290072F, 0.998842955F, -0.0174098928F, 0F, 0.0689182878F, -0.0204780698F, -0.997412086F, 0F, -6.5F, 23.2999992F, 8.10000038F, 1F},
            new float[]{-0.989029765F, -0.130208239F, -0.0697565526F, 0F, -0.129299313F, 0.991452813F, -0.0174098928F, 0F, 0.0714272335F, -0.00819942728F, -0.997412086F, 0F, -6F, 20.1000004F, 9.60000038F, 1F},
            new float[]{-0.787373841F, -0.501612425F, 0.358367801F, 0F, -0.599795341F, 0.757645726F, -0.257329673F, 0F, -0.142436057F, -0.417561978F, -0.897415161F, 0F, -6.5F, 23.2999992F, 8.10000038F, 1F},
            new float[]{-0.688307822F, -0.630717754F, 0.358367801F, 0F, -0.722246826F, 0.641982019F, -0.257329673F, 0F, -0.0677632987F, -0.435952008F, -0.897415161F, 0F, -6F, 20.1000004F, 9.60000038F, 1F}};
        for (int variant = 0; variant < 2; variant++) {
            final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.bound_rest","texture_width":64,"texture_height":64},
                  "bones":[{"name":"shield","pivot":[1,15.5,3],"rotation":%s}]}]}
                """.formatted(variant == 0 ? "[0,0,0]" : "[15,25,35]")).getFirst();
            final var model = BedrockGeometry.animatedModel(geometry, Map.of());
            final var owner = new Matrix4f().translation(6, 9, 0);
            final var bindings = new BedrockAttachableBindings.Resolved(Set.of("shield"), Map.of("shield", "leftitem"));
            // Official 1.26.51.1/build51061372, protocol2193, actual equipped bone snapshots.
            for (final int state : new int[]{0, 1, 0}) {
                final var position = state == 0 ? new BedrockBoneAnimation.Vector(-13.5F, -5.8F, 5.1F)
                        : new BedrockBoneAnimation.Vector(-13F, -2.6F, 6.6F);
                final var pose = Map.of("shield", new BedrockBoneAnimation.Transform(position,
                        new BedrockBoneAnimation.Vector(1, 176, state == 0 ? -2.5F : 7.5F),
                        new BedrockBoneAnimation.Vector(1, 1, 1), false));
                model.pose(pose);
                model.bind(Map.of(), Map.of("leftitem", owner), bindings);
                assertArrayEquals(expected[variant * 2 + state], model.boneMatrices().get("shield").get(new float[16]), .000004F);
            }
            assertArrayEquals(new Matrix4f().translation(6, 9, 0).get(new float[16]), owner.get(new float[16]));
        }
    }

}
