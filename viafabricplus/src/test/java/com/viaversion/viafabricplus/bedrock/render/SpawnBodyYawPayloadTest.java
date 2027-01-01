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
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class SpawnBodyYawPayloadTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void firstIdleUpdateLimitsTheBodyWithoutMovingTheHeadOrReplacingThePreviousSample() {
        final var actor = mock(Mob.class);
        final var uuid = UUID.randomUUID();
        when(actor.getUUID()).thenReturn(uuid);
        when(actor.getMaxHeadYRot()).thenReturn(75);
        new SpawnBodyYawPayload(uuid, 180F).apply(actor);
        SpawnBodyYawPayload.constrainIdleBody(actor);
        assertEquals(-75F, actor.yBodyRot);
        assertEquals(180F, actor.yBodyRotO);
        assertEquals(0F, actor.yHeadRot);

        actor.yHeadRot = 170F;
        actor.yBodyRot = -170F;
        SpawnBodyYawPayload.constrainIdleBody(actor);
        assertEquals(-170F, actor.yBodyRot);
        actor.yHeadRot = 0F;
        actor.yBodyRot = 90F;
        when(actor.isPassenger()).thenReturn(true, false);
        SpawnBodyYawPayload.constrainIdleBody(actor);
        assertEquals(90F, actor.yBodyRot);
        when(actor.getY()).thenReturn(1D, 0D);
        SpawnBodyYawPayload.constrainIdleBody(actor);
        assertEquals(90F, actor.yBodyRot);
        SpawnBodyYawPayload.constrainIdleBody(actor);
        assertEquals(75F, actor.yBodyRot);
    }

    @Test
    void initializesBothBodySamplesWithoutTurningTheHeadOrFacing() {
        final var actor = mock(LivingEntity.class);
        final var uuid = UUID.randomUUID();
        when(actor.getUUID()).thenReturn(uuid);
        when(actor.getYRot()).thenReturn(90F);
        actor.yHeadRot = 75F;
        actor.yBodyRot = 90F;
        actor.yBodyRotO = 90F;
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeUUID(uuid).writeFloat(12.8375F);
            SpawnBodyYawPayload.CODEC.decode(buffer).apply(actor);
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
        assertEquals(12.8375F, actor.yBodyRotO);
        assertEquals(12.8375F, actor.yBodyRot);
        assertEquals(75F, actor.yHeadRot);
        verify(actor, never()).setYRot(anyFloat());
        new SpawnBodyYawPayload(UUID.randomUUID(), 45F).apply(actor);
        new SpawnBodyYawPayload(uuid, Float.NaN).apply(actor);
        assertEquals(12.8375F, actor.yBodyRot);
    }

    @Test
    void customActorReturnsToMovementAfterTurningOffscreen() {
        final var actor = mock(Interaction.class);
        final var uuid = UUID.randomUUID();
        when(actor.getUUID()).thenReturn(uuid);
        when(actor.getYRot()).thenReturn(-72F);
        new SpawnBodyYawPayload(uuid, 12F).apply(actor);
        assertEquals(12F, SpawnBodyYawPayload.customYaw(actor));
        when(actor.getYRot()).thenReturn(30F);
        SpawnBodyYawPayload.discardTurnedActors();
        when(actor.getYRot()).thenReturn(-72F);
        assertEquals(-72F, SpawnBodyYawPayload.customYaw(actor));
    }

}
