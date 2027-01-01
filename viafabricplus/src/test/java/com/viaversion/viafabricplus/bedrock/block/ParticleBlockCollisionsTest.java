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
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

final class ParticleBlockCollisionsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void closeScope() {
        ParticleBlockCollisions.end();
    }

    @Test
    void particleSweepsMatchJavaBlockCollisions() {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        // A floor whose sections hold no large shapes, so sweeps read only the cells they cover.
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                blocks.put(new BlockPos(x, -21, z), Blocks.STONE.defaultBlockState());
            }
        }
        blocks.put(new BlockPos(0, -20, 0), Blocks.STONE_SLAB.defaultBlockState());
        blocks.put(new BlockPos(1, -20, 0), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        blocks.put(new BlockPos(-1, -20, 1), Blocks.MOSS_CARPET.defaultBlockState());
        // Fences and walls reach 1.5 blocks up, so a sweep above one keeps it from the outer layer.
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                blocks.put(new BlockPos(x, -1, z), Blocks.STONE.defaultBlockState());
            }
        }
        blocks.put(new BlockPos(0, 0, 0), Blocks.OAK_FENCE.defaultBlockState());
        blocks.put(new BlockPos(1, 0, 0), Blocks.COBBLESTONE_WALL.defaultBlockState());
        blocks.put(new BlockPos(-1, 1, -1), Blocks.OAK_FENCE.defaultBlockState());
        final Level level = level(blocks);
        ParticleBlockCollisions.begin(level);
        int hits = 0;
        for (final double y : new double[] {-20.15, -20.0, -19.55, -19.5, -19.45, -0.4, 0.5, 1.45}) {
            for (double x = -2.1; x <= 2.1; x += 0.35) {
                for (double z = -2.1; z <= 2.1; z += 0.35) {
                    final AABB particle = new AABB(x - 0.1, y, z - 0.1, x + 0.1, y + 0.2, z + 0.1);
                    // A falling, drifting particle and a rising one, the way smoke moves.
                    for (final AABB swept : new AABB[] {particle.expandTowards(0.03, -0.6, -0.02), particle.expandTowards(-0.01, 0.07, 0.04)}) {
                        for (final CollisionContext context : new CollisionContext[] {CollisionContext.empty(), CollisionContext.positionContext(y)}) {
                            final List<List<AABB>> expected = boxes(level.getBlockCollisionsFromContext(context, swept));
                            final List<VoxelShape> fast = ParticleBlockCollisions.collect(level, context, swept);
                            assertNotNull(fast, swept.toString());
                            assertEquals(expected, boxes(fast), swept + " " + context);
                            if (!expected.isEmpty()) {
                                hits++;
                            }
                        }
                    }
                }
            }
        }
        // Sweeps reach both floors, the slabs, the carpet, and the fences and wall.
        assertEquals(3280, hits);
    }

    @Test
    void anotherLevelOrNoTickTakesJavaWalk() {
        final Level level = level(Map.of());
        final AABB box = new AABB(0, 0, 0, 0.2, 0.2, 0.2);
        assertNull(ParticleBlockCollisions.collect(level, CollisionContext.empty(), box));
        ParticleBlockCollisions.begin(level(Map.of()));
        assertNull(ParticleBlockCollisions.collect(level, CollisionContext.empty(), box));
    }

    private static List<List<AABB>> boxes(final Iterable<VoxelShape> shapes) {
        final List<List<AABB>> boxes = new ArrayList<>();
        for (final VoxelShape shape : shapes) {
            boxes.add(shape.toAabbs());
        }
        return boxes;
    }

    private static Level level(final Map<BlockPos, BlockState> blocks) {
        final Level level = mock(Level.class);
        final Map<SectionPos, LevelChunkSection> sections = new HashMap<>();
        when(level.getChunkForCollisions(anyInt(), anyInt())).thenAnswer(call -> chunk(blocks, sections, call.getArgument(0), call.getArgument(1)));
        when(level.getBlockState(any())).thenAnswer(call -> blocks.getOrDefault(call.getArgument(0), Blocks.AIR.defaultBlockState()));
        doCallRealMethod().when(level).getBlockCollisionsFromContext(any(), any());
        return level;
    }

    private static ChunkAccess chunk(final Map<BlockPos, BlockState> blocks, final Map<SectionPos, LevelChunkSection> sections, final int chunkX, final int chunkZ) {
        final ChunkAccess chunk = mock(ChunkAccess.class);
        when(chunk.getBlockState(any())).thenAnswer(call -> blocks.getOrDefault(call.getArgument(0), Blocks.AIR.defaultBlockState()));
        when(chunk.getSectionsCount()).thenReturn(24);
        when(chunk.getSectionIndexFromSectionY(anyInt())).thenAnswer(call -> (int) call.getArgument(0) + 4);
        // Like a real section, each one keeps the cells it was scanned into.
        when(chunk.getSection(anyInt())).thenAnswer(call -> sections.computeIfAbsent(SectionPos.of(chunkX, (int) call.getArgument(0) - 4, chunkZ), position -> {
            final int sectionY = position.y();
            final LevelChunkSection section = mock(LevelChunkSection.class, withSettings().extraInterfaces(ParticleBlockCollisions.Cache.class));
            final AtomicReference<ParticleBlockCollisions.Cached> cached = new AtomicReference<>();
            final ParticleBlockCollisions.Cache cache = (ParticleBlockCollisions.Cache) section;
            when(cache.viaFabricPlusBedrock$largeCollisions()).thenAnswer(_ -> cached.get());
            doAnswer(write -> {
                cached.set(write.getArgument(0));
                return null;
            }).when(cache).viaFabricPlusBedrock$largeCollisions(any());
            when(section.hasOnlyAir()).thenAnswer(_ -> blocks.keySet().stream().noneMatch(block -> SectionPos.of(block).equals(position)));
            when(section.maybeHas(any())).thenAnswer(test -> blocks.entrySet().stream()
                    .anyMatch(entry -> SectionPos.of(entry.getKey()).equals(position)
                            && test.<Predicate<BlockState>>getArgument(0).test(entry.getValue())));
            when(section.getBlockState(anyInt(), anyInt(), anyInt())).thenAnswer(read -> blocks.getOrDefault(
                    new BlockPos(chunkX * 16 + (int) read.getArgument(0), sectionY * 16 + (int) read.getArgument(1), chunkZ * 16 + (int) read.getArgument(2)),
                    Blocks.AIR.defaultBlockState()));
            return section;
        }));
        return chunk;
    }

}
