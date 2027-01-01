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
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ArrowShakePayloadTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void impactAndStopOnlyChangeTheMatchingLiveProjectile() {
        final var arrow = mock(AbstractArrow.class);
        final var uuid = UUID.randomUUID();
        when(arrow.getUUID()).thenReturn(uuid);
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeUUID(uuid).writeVarInt(7);
            ArrowShakePayload.CODEC.decode(buffer).apply(arrow);
            assertEquals(7, arrow.shakeTime);
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }

        new ArrowShakePayload(UUID.randomUUID(), 3).apply(arrow);
        assertEquals(7, arrow.shakeTime);
        new ArrowShakePayload(uuid, 0).apply(arrow);
        assertEquals(0, arrow.shakeTime);
        when(arrow.isRemoved()).thenReturn(true);
        new ArrowShakePayload(uuid, 7).apply(arrow);
        assertEquals(0, arrow.shakeTime);
    }

}
