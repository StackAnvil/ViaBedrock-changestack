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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.provider.SkinProvider;
import net.raphimc.viabedrock.protocol.storage.SkinChangeStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class PlayerSkinPacketTest {

    @Test
    void malformedDefaultSkinCannotReplaceTheSkinOrRejectPendingChanges() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        OtherPlayerPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.PLAYER_SKIN), isNull(), handler.capture());

        final var user = mock(UserConnection.class);
        final var info = mock(ProtocolInfo.class);
        when(info.protocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
        when(info.serverProtocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
        when(user.getProtocolInfo()).thenReturn(info);
        final var changes = mock(SkinChangeStorage.class);
        when(user.get(SkinChangeStorage.class)).thenReturn(changes);
        final var skins = mock(SkinProvider.class);
        final var providers = new ViaProviders();
        providers.register(SkinProvider.class, skins);
        final var manager = mock(ViaManager.class);
        when(manager.getProviders()).thenReturn(providers);

        final var uuid = UUID.randomUUID();
        final var skin = new SkinData("", "", null, List.of(), null, "", "", "", false, false, false, false,
                "", "", "wide", "#00000000", List.of(), List.of(), false, "", "");
        final var input = Unpooled.buffer();
        try (var via = mockStatic(Via.class)) {
            via.when(Via::getManager).thenReturn(manager);
            BedrockTypes.UUID.write(input, uuid);
            BedrockTypes.SKIN.write(input, skin);
            BedrockTypes.STRING.write(input, "Default");
            BedrockTypes.STRING.write(input, "Previous");
            final int size = input.readableBytes();
            input.writeByte(0);
            for (final int length : new int[]{size + 1, size - 1, size}) {
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.PLAYER_SKIN, input.slice(0, length), user);
                handler.getValue().handle(packet);
                assertTrue(packet.isCancelled());
                if (length != size) {
                    verifyNoInteractions(skins, changes);
                }
            }
            verify(skins).setSkin(eq(user), eq(uuid), any(SkinData.class));
            verify(changes).receivedDefault(uuid);
        } finally {
            input.release();
        }
    }

}
