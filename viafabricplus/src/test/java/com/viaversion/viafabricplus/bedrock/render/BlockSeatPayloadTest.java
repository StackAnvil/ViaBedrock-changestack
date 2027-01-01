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

import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BlockSeatPayloadTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void uprightSeatRetainsBodyControlUntilTheSeatIsRemoved() {
        final Avatar player = mock(Avatar.class);
        final UUID id = UUID.randomUUID();
        when(player.getUUID()).thenReturn(id);
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeUUID(id).writeByte(0);
            BlockSeatPayload.SeatState.CODEC.decode(buffer).apply(player);
            assertTrue(BlockSeatPayload.seated(player));
            assertFalse(BlockSeatPayload.riding(player));
            buffer.writeUUID(id).writeByte(-1);
            BlockSeatPayload.SeatState.CODEC.decode(buffer).apply(player);
            assertFalse(BlockSeatPayload.seated(player));
        } finally {
            buffer.release();
        }
    }

    @Test
    void poseEndsOnDismountReplacementOrTheRealRide() {
        final UUID id = UUID.randomUUID();
        final Avatar player = mock(Avatar.class);
        final Avatar returning = mock(Avatar.class);
        when(player.getUUID()).thenReturn(id);
        when(returning.getUUID()).thenReturn(id);
        final var seated = new BlockSeatPayload.Posture(id, true);
        seated.apply(player);
        assertTrue(BlockSeatPayload.riding(player));
        assertFalse(BlockSeatPayload.riding(returning));
        new BlockSeatPayload.Posture(id, false).apply(player);
        assertFalse(BlockSeatPayload.riding(player));
        seated.apply(player);
        when(player.isPassenger()).thenReturn(true, false);
        assertFalse(BlockSeatPayload.riding(player));
        assertFalse(BlockSeatPayload.riding(player));
    }

    @Test
    void aRideBetweenFramesClearsTheBlockPoseBeforeDismount() {
        final Avatar player = mock(Avatar.class);
        final UUID id = UUID.randomUUID();
        when(player.getUUID()).thenReturn(id);
        new BlockSeatPayload.Posture(id, true).apply(player);
        BlockSeatPayload.mounted(player);
        assertFalse(BlockSeatPayload.riding(player));
    }

    @Test
    void finishesThePendingMoveAndReplacesThePreviousBodyAndHeadAngles() {
        final var actor = mock(LivingEntity.class);
        final var uuid = UUID.randomUUID();
        when(actor.getUUID()).thenReturn(uuid);
        final var interpolation = mock(InterpolationHandler.class);
        when(actor.getInterpolation()).thenReturn(interpolation);
        final var position = new Vec3(-1.5, 110.1, 5.5);
        when(interpolation.target()).thenReturn(PositionAndRotation.of(position, 90F, -20F));
        new BlockSeatPayload(UUID.randomUUID()).apply(actor);
        verifyNoInteractions(interpolation);

        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeUUID(uuid);
            BlockSeatPayload.CODEC.decode(buffer).apply(actor);
        } finally {
            buffer.release();
        }
        verify(interpolation).cancel();
        verify(actor).snapTo(position, 90F, -20F);
        verify(actor).setYHeadRot(90F);
        verify(actor).resetFallDistance();
        assertEquals(90F, actor.yHeadRotO);
        assertEquals(90F, actor.yBodyRotO);
        assertEquals(90F, actor.yBodyRot);
    }

    @Test
    void alreadySnappedProxyDropsItsIndependentSpawnAngle() {
        final var actor = mock(Interaction.class);
        final var uuid = UUID.randomUUID();
        when(actor.getUUID()).thenReturn(uuid);
        when(actor.getYRot()).thenReturn(90F);
        when(actor.getInterpolation()).thenReturn(InterpolationHandler.NO_OP);
        new SpawnBodyYawPayload(uuid, 20F).apply(actor);
        assertEquals(20F, SpawnBodyYawPayload.customYaw(actor));
        new BlockSeatPayload(uuid).apply(actor);
        assertEquals(90F, SpawnBodyYawPayload.customYaw(actor));
    }

}
