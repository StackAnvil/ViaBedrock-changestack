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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class UpdateAbilitiesPacketTest {

    @Test
    void onlyCompleteUpdatesCanReplaceTheTargetPlayersAbilities() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        OtherPlayerPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.UPDATE_ABILITIES), eq(ClientboundPackets26_4.PLAYER_ABILITIES), handler.capture());

        final var user = mock(UserConnection.class);
        final var info = mock(ProtocolInfo.class);
        when(info.protocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
        when(info.serverProtocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
        when(user.getProtocolInfo()).thenReturn(info);
        final var tracker = mock(EntityTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        final var remote = mock(PlayerEntity.class);
        when(tracker.getEntityByUid(47L)).thenReturn(remote);
        final ByteBuf bytes = Unpooled.buffer();
        try {
            final var abilities = new PlayerAbilities(47L, (byte) 1, (byte) 0);
            BedrockTypes.PLAYER_ABILITIES.write(bytes, abilities);
            final int size = bytes.readableBytes();
            this.receive(handler.getValue(), user, bytes.slice(0, size - 1));
            this.receive(handler.getValue(), user, bytes.writeByte(0).duplicate());
            bytes.writerIndex(size).setFloatLE(size - Float.BYTES, Float.NaN);
            this.receive(handler.getValue(), user, bytes.duplicate());
            bytes.writerIndex(10);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(bytes, -1);
            this.receive(handler.getValue(), user, bytes.duplicate());
            verifyNoInteractions(remote);

            BedrockTypes.PLAYER_ABILITIES.write(bytes.clear(), abilities);
            this.receive(handler.getValue(), user, bytes.duplicate());
            final var applied = ArgumentCaptor.forClass(PlayerAbilities.class);
            verify(remote).setAbilities(applied.capture());
            assertEquals(47L, applied.getValue().entityUniqueId());
            assertEquals(0.1F, applied.getValue().getFloatValue(AbilitiesIndex.WalkSpeed));
            when(tracker.getEntityByUid(47L)).thenReturn(null);
            this.receive(handler.getValue(), user, bytes.duplicate());
            verifyNoMoreInteractions(remote);
        } finally {
            bytes.release();
        }
    }

    private void receive(final PacketHandler handler, final UserConnection user, final ByteBuf input) throws Exception {
        final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_ABILITIES, input, user);
        handler.handle(packet);
        assertTrue(packet.isCancelled());
    }

}
