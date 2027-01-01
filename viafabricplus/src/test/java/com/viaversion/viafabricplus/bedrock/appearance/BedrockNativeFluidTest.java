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

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockNativeFluidTest {

    @Test
    void preservesAllMappedLiquidLevelsAndRejectsNonliquidDictionaryStates() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (final var block : new Block[]{Blocks.WATER, Blocks.LAVA}) {
            for (final var state : block.getStateDefinition().getPossibleStates()) {
                assertSame(state.getFluidState(), BedrockNativeBlocks.decodeFluid(Block.getId(state)));
            }
        }
        assertSame(Fluids.EMPTY.defaultFluidState(), BedrockNativeBlocks.decodeFluid(-1));
        assertNull(BedrockNativeBlocks.decodeFluid(null));
        assertNull(BedrockNativeBlocks.decodeFluid(Integer.MAX_VALUE));
        assertNull(BedrockNativeBlocks.decodeFluid(Block.getId(Blocks.BEDROCK.defaultBlockState())));
        assertNull(BedrockNativeBlocks.decodeFluid(Block.getId(Blocks.OAK_SLAB.defaultBlockState())));
        assertNull(BedrockNativeBlocks.fluidState(null, 0, 0, 0));
    }

}
