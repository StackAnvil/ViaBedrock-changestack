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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class WorldTemplateSettingsTest {

    private final UserConnection user = mock(UserConnection.class);
    private final GameSessionStorage session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);

    @Test
    void onlyAnExactUnlockEventReleasesTheTemplateWithoutChangingCommandAccess() throws Exception {
        this.session.setWorldTemplateOptionLocked(true);
        this.receive(1, 0);
        assertFalse(this.session.areCommandsEnabled());
        this.session.setCommandsEnabled(true);
        this.receive(2, 0);
        this.receive(3);
        this.receive(3, 1);
        this.receive(3, 0, 0);
        assertTrue(this.session.isWorldTemplateOptionLocked());
        this.receive(3, 0);
        assertFalse(this.session.isWorldTemplateOptionLocked());
        assertTrue(this.session.areCommandsEnabled());
    }

    private void receive(final int... fields) throws Exception {
        final var type = ClientboundBedrockPackets.SIMPLE_EVENT;
        final var protocol = mock(BedrockProtocol.class);
        PlayPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(type), isNull(), handler.capture());
        when(this.user.get(GameSessionStorage.class)).thenReturn(this.session);
        final ByteBuf bytes = Unpooled.buffer();
        try {
            for (int field : fields) {
                bytes.writeByte(field);
            }
            final var packet = new PacketWrapperImpl(type, bytes, this.user);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
        } finally {
            bytes.release();
        }
    }

}
