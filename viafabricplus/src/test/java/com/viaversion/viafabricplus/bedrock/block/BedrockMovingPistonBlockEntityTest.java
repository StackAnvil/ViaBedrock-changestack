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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class BedrockMovingPistonBlockEntityTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void pendingEntitiesHaveSafeEmptyCollisionAndOffsetsInEveryDirection() {
        final BlockGetter level = mock(BlockGetter.class);
        for (final Direction facing : Direction.values()) {
            final var state = Blocks.MOVING_PISTON.defaultBlockState().setValue(MovingPistonBlock.FACING, facing);
            final var piston = new BedrockMovingPistonBlockEntity(BlockPos.ZERO, state);
            assertTrue(piston.getCollisionShape(level, BlockPos.ZERO).isEmpty());
            assertDoesNotThrow(() -> piston.getXOff(0.5F));
            assertDoesNotThrow(() -> piston.getYOff(0.5F));
            assertDoesNotThrow(() -> piston.getZOff(0.5F));
            assertSame(facing, piston.getDirection());
            assertTrue(piston.getMovedState().isAir());
            assertTrue(piston.awaitingData());
            assertEquals(0F, piston.getProgress(1F));
        }
    }

}
