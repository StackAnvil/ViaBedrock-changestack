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
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BlockActorSyncPayloadTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void fallingBlockAppearsOnlyAfterTheTimeoutUnlessTheSectionFinishesFirst() {
        final var waiting = new BlockActorSyncPayload.Visibility(7);
        assertFalse(waiting.visible(150_000_007L));
        assertTrue(waiting.visible(150_000_008L));
        final var ready = new BlockActorSyncPayload.Visibility(7);
        ready.accept((byte) 1);
        assertTrue(ready.visible(8));
        ready.accept((byte) 2);
        ready.accept((byte) 0);
        assertFalse(ready.visible(250_000_000L));
    }

    @Test
    void landingMessagePreservesNegativeActorAndSectionCoordinates() {
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeBlockPos(new BlockPos(-17, -31, 32)).writeLong(-4294967286L).writeByte(2);
            final var message = BlockActorSyncPayload.CODEC.decode(buffer);
            assertEquals(new BlockActorSyncPayload(new BlockPos(-17, -31, 32), -4294967286L, (byte) 2), message);
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

}
