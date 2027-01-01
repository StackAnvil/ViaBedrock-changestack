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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class PhysicalWorldCollisionTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ClientLevel world() {
        final var level = mock(ClientLevel.class);
        when(level.getMinY()).thenReturn(-64);
        when(level.getMaxY()).thenReturn(319);
        when(level.getWorldBorder()).thenReturn(mock(WorldBorder.class));
        when(level.getBlockState(any(BlockPos.class))).thenReturn(Blocks.AIR.defaultBlockState());
        return level;
    }

    private static Entity actor(final ClientLevel level, final AtomicReference<Vec3> position) {
        final var actor = mock(Entity.class);
        when(actor.level()).thenReturn(level);
        when(actor.position()).thenAnswer(_ -> position.get());
        when(actor.getBoundingBox()).thenAnswer(_ -> new AABB(position.get().x, position.get().y, position.get().z,
                position.get().x + 0.6, position.get().y + 1.8, position.get().z + 0.6));
        when(actor.maxUpStep()).thenReturn(0.6F);
        return actor;
    }

    @Test
    void retainsUnavailableChunkBarrierAfterArrivalAndFetchesCurrentStateAtTheReuseBoundary() {
        final var level = world();
        final var chunks = mock(ClientChunkCache.class);
        final var chunk = mock(LevelChunk.class);
        final var arrived = new AtomicBoolean();
        when(level.getChunkSource()).thenReturn(chunks);
        when(chunks.getChunk(anyInt(), anyInt(), eq(ChunkStatus.FULL), eq(false))).thenAnswer(invocation ->
                invocation.<Integer>getArgument(0) == 1 && !arrived.get() ? null : chunk);
        final var position = new AtomicReference<>(new Vec3(15, 70, 0));
        final var actor = actor(level, position);
        final var displacements = new ArrayList<Double>();
        final var step = new PhysicalReplayContext.PhysicalStep(10, Set.of(actor), actor, List.of(), () ->
                PhysicalCollisions.collide(actor, new Vec3(1, 0, 0), motion -> {
                    displacements.add(Shapes.collide(Direction.Axis.X, actor.getBoundingBox(), PhysicalCollisions.collect(level), motion.x));
                    return motion;
                }));
        step.record();
        arrived.set(true);
        clearInvocations(level, chunks);
        try (var _ = PhysicalReplayContext.enter(level, null, Set.of(actor))) {
            step.replay();
            verifyNoInteractions(chunks);
            verify(level, never()).getBlockState(any(BlockPos.class));
            position.set(new Vec3(17, 70, 0));
            step.replay();
        }
        assertEquals(3, displacements.size());
        assertEquals(0.4, displacements.get(0), 1E-9);
        assertEquals(displacements.get(0), displacements.get(1));
        assertEquals(1, displacements.get(2));
        verify(chunks, never()).getChunk(anyInt(), anyInt(), any(), eq(true));
    }

    @Test
    void collidesWithNativeBelowWorldFloorWithoutReadingOutOfHeightBlocks() {
        final var level = world();
        final var chunks = mock(ClientChunkCache.class);
        when(level.getChunkSource()).thenReturn(chunks);
        when(chunks.getChunk(anyInt(), anyInt(), eq(ChunkStatus.FULL), eq(false))).thenReturn(mock(LevelChunk.class));
        final var actor = actor(level, new AtomicReference<>(new Vec3(0, -100, 0)));
        final var clipped = new ArrayList<Double>();
        final var step = new PhysicalReplayContext.PhysicalStep(10, Set.of(actor), actor, List.of(), () ->
                PhysicalCollisions.collide(actor, new Vec3(0, -16, 0), motion -> {
                    clipped.add(Shapes.collide(Direction.Axis.Y, actor.getBoundingBox(), PhysicalCollisions.collect(level), motion.y));
                    return motion;
                }));
        step.record();
        assertEquals(List.of(-4D), clipped);
        verify(level, never()).getBlockState(any(BlockPos.class));
    }

}
