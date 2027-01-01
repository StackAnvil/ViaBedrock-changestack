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
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/** The installed-client sneak edge: native frame 11 stops 0.05 blocks before the current add-on did. */
final class PhysicalSneakSupportTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ClientLevel floorEndingAt(final int edgeX, final int edgeZ) {
        final var level = mock(ClientLevel.class);
        when(level.getMinY()).thenReturn(-64);
        when(level.getMaxY()).thenReturn(319);
        when(level.getWorldBorder()).thenReturn(mock(WorldBorder.class));
        final var chunks = mock(ClientChunkCache.class);
        when(level.getChunkSource()).thenReturn(chunks);
        when(chunks.getChunk(anyInt(), anyInt(), eq(ChunkStatus.FULL), eq(false))).thenReturn(mock(LevelChunk.class));
        when(level.getBlockState(any(BlockPos.class))).thenAnswer(invocation -> {
            final BlockPos position = invocation.getArgument(0);
            return position.getY() == 64 && position.getX() < edgeX && position.getZ() < edgeZ
                    ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        });
        return level;
    }

    private static Entity actor(final ClientLevel level, final Vec3 corner, final AtomicReference<Vec3> motion) {
        final var actor = mock(Entity.class);
        when(actor.level()).thenReturn(level);
        when(actor.position()).thenReturn(corner.add(0.3, 0, 0.3));
        when(actor.getBoundingBox()).thenReturn(new AABB(corner.x, corner.y, corner.z, corner.x + 0.6F, corner.y + 1.8F, corner.z + 0.6F));
        when(actor.maxUpStep()).thenReturn(0.6F);
        when(actor.getDeltaMovement()).thenAnswer(_ -> motion.get());
        doAnswer(invocation -> {
            motion.set(invocation.getArgument(0));
            return null;
        }).when(actor).setDeltaMovement(any(Vec3.class));
        doAnswer(invocation -> {
            motion.set(new Vec3(invocation.<Double>getArgument(0), invocation.<Double>getArgument(1), invocation.<Double>getArgument(2)));
            return null;
        }).when(actor).setDeltaMovement(anyDouble(), anyDouble(), anyDouble());
        return actor;
    }

    private static List<Vec3> move(final ClientLevel level, final Entity actor, final Vec3 request, final boolean admitted) {
        final var collided = new ArrayList<Vec3>();
        new PhysicalReplayContext.PhysicalStep(10, Set.of(actor), actor, List.of(), () -> {
            assertEquals(true, PhysicalCollisions.sneakSupport(actor, admitted));
            PhysicalCollisions.collide(actor, request, motion -> {
                collided.add(motion);
                return motion;
            });
        }).record();
        return collided;
    }

    @Test
    void stopsTheCapturedFrameAtTheNativeInsetBoundary() {
        final var level = floorEndingAt(17, 1);
        final var motion = new AtomicReference<>(new Vec3(0, 0, 0.06467446684837341F));
        final var actor = actor(level, new Vec3(0.3499999761581421F, 65, 0.9198802232742309F), motion);
        final var collided = move(level, actor, new Vec3(0, -0.0784F, 0.06467446684837341F), true);
        assertEquals(List.of(new Vec3(0, -0.0784F, 0.014674466103315353F)), collided);
        assertEquals(new Vec3(0, 0, 0.06467446684837341F), motion.get());
    }

    @Test
    void clearsMotionWhenTheProbeRemovesTheWholeRequest() {
        final var level = floorEndingAt(1, 17);
        final var motion = new AtomicReference<>(new Vec3(0.04F, -0.0784F, 0.01F));
        final var actor = actor(level, new Vec3(1, 65, 0.2F), motion);
        assertEquals(List.of(new Vec3(0, -0.0784F, 0)), move(level, actor, new Vec3(0.04F, -0.0784F, 0), true));
        assertEquals(new Vec3(0, -0.0784F, 0), motion.get());
    }

    @Test
    void leavesUnadmittedMovesToCollision() {
        final var level = floorEndingAt(17, 1);
        final var motion = new AtomicReference<>(Vec3.ZERO);
        final var actor = actor(level, new Vec3(0.3499999761581421F, 65, 0.9198802232742309F), motion);
        final var request = new Vec3(0, -0.0784F, 0.06467446684837341F);
        assertEquals(List.of(request), move(level, actor, request, false));
        verify(actor, never()).setDeltaMovement(any(Vec3.class));
        verify(actor, never()).setDeltaMovement(anyDouble(), anyDouble(), anyDouble());
    }

}
