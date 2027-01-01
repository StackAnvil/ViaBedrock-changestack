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

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BedrockMinecartLoadTest {

    @Test
    void displayOffsetMovesTheLoadInScaledSixteenthsAboveTheCartOrigin() {
        final PoseStack poses = new PoseStack();
        BedrockWorldActorRenderer.poseCartLoad(poses, 90F, 1F, 6, -1, 0F);
        final var center = poses.last().pose().transformPosition(new Vector3f(.5F));
        assertEquals(0F, center.x(), 1E-6F);
        assertEquals(.63125F, center.y(), 1E-6F);
        assertEquals(0F, center.z(), 1E-6F);
        assertEquals(.75F, poses.last().pose().transformDirection(new Vector3f(1, 0, 0)).length(), 1E-6F);
    }

    @Test
    void theLastFuseTickExpandsTheBlockWithoutShiftingItsCenter() {
        final PoseStack poses = new PoseStack();
        BedrockWorldActorRenderer.poseCartLoad(poses, 0F, 1F, -2, 0, 1F);
        assertEquals(.25625F, poses.last().pose().transformPosition(new Vector3f(.5F)).y(), 1E-6F);
        assertEquals(.975F, poses.last().pose().transformDirection(new Vector3f(0, 1, 0)).length(), 1E-6F);
    }

}
