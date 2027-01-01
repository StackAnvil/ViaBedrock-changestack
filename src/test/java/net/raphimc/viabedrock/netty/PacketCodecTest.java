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
package net.raphimc.viabedrock.netty;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import org.junit.jupiter.api.Test;

import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class PacketCodecTest {

    @Test
    void unboundSenderLogsOnlyTheHeaderAndTheNextFrameStillDecodes() {
        final var channel = new EmbeddedChannel(new PacketCodec());
        try (var via = mockStatic(ViaBedrock.class)) {
            final var platform = mock(ViaBedrockPlatform.class);
            final var logger = mock(Logger.class);
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            when(platform.getLogger()).thenReturn(logger);

            // Packet 9, sender 3, target 2. None of the trailing bytes should be interpreted as another frame.
            assertFalse(channel.writeInbound(Unpooled.wrappedBuffer(new byte[]{(byte) 0x89, 0x58, 9, 17, 25})));
            verify(logger).log(Level.WARNING, "Dropping Bedrock packet 9 (Text) from unbound sender subclient 3 to target subclient 2");
            verifyNoMoreInteractions(logger);
            assertTrue(channel.writeInbound(Unpooled.wrappedBuffer(new byte[]{9, 42})));
            final ByteBuf packet = channel.readInbound();
            try {
                assertEquals(2, packet.readableBytes());
                assertEquals(9, packet.readUnsignedByte());
                assertEquals(42, packet.readUnsignedByte());
            } finally {
                packet.release();
            }
        } finally {
            channel.finishAndReleaseAll();
        }
    }

}
