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

import net.pistonmaster.stackanvil.particles.ParticleCollision;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class BedrockParticleTerrainTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void cellsMatchJavaBlockCollisionsIncludingTallShapesFromNeighbors() {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                blocks.put(new BlockPos(x, -1, z), Blocks.STONE.defaultBlockState());
            }
        }
        // Fences and walls reach 1.5 blocks up, so they collide in the cell above them.
        blocks.put(new BlockPos(0, 0, 0), Blocks.OAK_FENCE.defaultBlockState());
        blocks.put(new BlockPos(1, 0, 0), Blocks.COBBLESTONE_WALL.defaultBlockState());
        blocks.put(new BlockPos(-1, 0, 1), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        blocks.put(new BlockPos(2, 1, -1), Blocks.OAK_STAIRS.defaultBlockState());
        blocks.put(new BlockPos(-2, 0, -2), Blocks.GLASS.defaultBlockState());
        // A lower floor whose sections hold no tall shapes, so its cells read only their own block.
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                blocks.put(new BlockPos(x, -21, z), Blocks.STONE.defaultBlockState());
            }
        }
        blocks.put(new BlockPos(0, -20, 0), Blocks.STONE_SLAB.defaultBlockState());
        final ChunkAccess chunk = mock(ChunkAccess.class);
        when(chunk.getBlockState(any())).thenAnswer(call -> blocks.getOrDefault(call.getArgument(0), Blocks.AIR.defaultBlockState()));
        when(chunk.getSectionsCount()).thenReturn(24);
        when(chunk.getSectionIndexFromSectionY(anyInt())).thenAnswer(call -> (int) call.getArgument(0) + 4);
        when(chunk.getSection(anyInt())).thenAnswer(call -> {
            final int sectionY = (int) call.getArgument(0) - 4;
            final LevelChunkSection section = mock(LevelChunkSection.class);
            when(section.maybeHas(any())).thenAnswer(test -> blocks.entrySet().stream()
                    .anyMatch(entry -> entry.getKey().getY() >> 4 == sectionY && test.<Predicate<BlockState>>getArgument(0).test(entry.getValue())));
            return section;
        });
        final Level level = mock(Level.class);
        when(level.getChunkForCollisions(anyInt(), anyInt())).thenReturn(chunk);
        when(level.getBlockState(any())).thenAnswer(call -> chunk.getBlockState(call.getArgument(0)));
        doCallRealMethod().when(level).getBlockCollisions(any(), any());
        doCallRealMethod().when(level).getBlockCollisionsFromContext(any(), any());
        final var terrain = new BedrockParticleTerrain(level);
        int nonEmpty = 0;
        for (int x = -3; x <= 3; x++) {
            for (final int y : new int[] {-22, -21, -20, -19, -2, -1, 0, 1, 2}) {
                for (int z = -3; z <= 3; z++) {
                    final List<ParticleCollision.Box> expected = new ArrayList<>();
                    for (final var shape : level.getBlockCollisions(null, new AABB(x, y, z, x + 1D, y + 1D, z + 1D))) {
                        for (final AABB box : shape.toAabbs()) {
                            expected.add(new ParticleCollision.Box((float) box.minX, (float) box.minY, (float) box.minZ,
                                (float) box.maxX, (float) box.maxY, (float) box.maxZ));
                        }
                    }
                    assertEquals(expected, terrain.boxes(x, y, z), x + " " + y + " " + z);
                    assertEquals(expected, terrain.boxes(x, y, z));
                    if (!expected.isEmpty()) {
                        nonEmpty++;
                    }
                }
            }
        }
        // Both floors, the fence, wall, slab, stairs and glass, the fence and wall tops one cell up, and the low slab.
        assertEquals(49 + 7 + 49 + 1, nonEmpty);
    }

}
