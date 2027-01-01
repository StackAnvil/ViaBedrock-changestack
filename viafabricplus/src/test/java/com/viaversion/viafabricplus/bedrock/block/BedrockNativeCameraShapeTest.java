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
package com.viaversion.viafabricplus.bedrock.block;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.pistonmaster.stackanvil.blocks.CustomBlockOffset;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BedrockNativeCameraShapeTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void convertsNativeWorldBoundsToLocalCameraShapeWithoutTheCarrier() {
        final var geometry = new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(.125, .0625, .25, .375, .5625, .875)), CustomBlockOffset.NONE);
        assertEquals(new AABB(.125, .0625, .25, .375, .5625, .875),
                BedrockCustomBlocks.cameraShape(geometry, new BlockPos(-17, -64, 93)).bounds());
        assertTrue(BedrockCustomBlocks.cameraShape(geometry, new BlockPos(16777216, 64, 16777216)).isEmpty());
        assertTrue(BedrockCustomBlocks.cameraShape(NativeBlockGeometry.EMPTY, new BlockPos(-17, -64, 93)).isEmpty());
    }

    @Test
    void combinesDisjointPlanesBeforeTheCameraShapeDropsEmptyVolumes() {
        final var geometry = new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(0, 0, 0, 0, 1, 1),
                new CustomBlockVisual.Box(1, 0, 0, 1, 1, 1)), CustomBlockOffset.NONE);
        assertEquals(new AABB(0, 0, 0, 1, 1, 1), BedrockCustomBlocks.cameraShape(geometry, new BlockPos(8, 64, -9)).bounds());
    }

}
