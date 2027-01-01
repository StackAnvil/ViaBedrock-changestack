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

import java.util.List;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockPlayerMaterialsTest {

    @Test
    void keepsSpectatorTranslucentAndHiddenOutlineRoutes() {
        final var state = new AvatarRenderState();
        assertTrue(BedrockPlayerRenderer.usesNativeMaterial(state, true, false));
        assertFalse(BedrockPlayerRenderer.usesNativeMaterial(state, false, false));
        assertFalse(BedrockPlayerRenderer.usesNativeMaterial(state, false, true));
        assertFalse(BedrockPlayerRenderer.usesNativeMaterial(state, true, true));
        state.isSpectator = true;
        assertFalse(BedrockPlayerRenderer.usesNativeMaterial(state, true, false));
        assertFalse(BedrockPlayerRenderer.usesNativeMaterial(state, false, true));
    }

    @Test
    void selectsNativeOpaqueNocullSkinPipelinesWithImmutableDimensionLighting() {
        final var overworld = BedrockActorRenderTypes.selectPipeline(BedrockActorMaterialDefinitions.Material.CUTOUT, false, false);
        final var nether = BedrockActorRenderTypes.selectPipeline(BedrockActorMaterialDefinitions.Material.CUTOUT, false, true);
        assertNotSame(overworld, nether);
        assertSame(overworld, BedrockActorRenderTypes.selectPipeline(BedrockActorMaterialDefinitions.Material.CUTOUT, false, false));
        for (final var pipeline : List.of(overworld, nether)) {
            assertFalse(pipeline.isCull());
            assertTrue(pipeline.getDepthStencilState().writeDepth());
            assertEquals(1, pipeline.getColorTargetStates().size());
            assertTrue(pipeline.getColorTargetStates().getFirst().blendFunction().isEmpty());
        }
        assertSame(BedrockActorRenderTypes.selectPipeline(BedrockActorMaterialDefinitions.Material.CUTOUT, true, false),
            BedrockActorRenderTypes.selectPipeline(BedrockActorMaterialDefinitions.Material.CUTOUT, true, true));
    }

}
