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
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.ServerboundPacketType;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v1_21_7to1_21_9.packet.ServerboundConfigurationPackets1_21_9;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.http.ConvertedResourcePackCache;
import net.raphimc.viabedrock.api.resourcepack.http.ResourcePackHttpServer;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ResourcePackAction;
import net.raphimc.viabedrock.protocol.storage.JavaResourcePackGate;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JavaResourcePackLifecycleTest {

    @Test
    void replacesBothPacksFromThePreviousServerBeforeAdvertisingTheDestinationBase() throws Exception {
        assertPackRequest(true);
    }

    @Test
    void keepsTheAcceptedBaseLoadedWhenAdvertisingItsBlockSupplement() throws Exception {
        assertPackRequest(false);
    }

    private static void assertPackRequest(final boolean replaceStack) throws Exception {
        final UserConnection user = mock(UserConnection.class);
        final UUID id = UUID.randomUUID();
        final UUID token = UUID.randomUUID();
        final var pack = new ConvertedResourcePackCache.Pack(null, new byte[0], 0, "exact-zip-hash", id, Map.of());
        final var server = mock(ResourcePackHttpServer.class);
        when(server.getUrl()).thenReturn("http://localhost/packs");
        final List<PacketType> sent = new ArrayList<>();
        final Map<PacketType, PacketWrapper> wrappers = new HashMap<>();
        try (var via = mockStatic(ViaBedrock.class);
             var packets = mockStatic(PacketWrapper.class)) {
            via.when(ViaBedrock::getResourcePackServer).thenReturn(server);
            packets.when(() -> PacketWrapper.create(any(PacketType.class), same(user))).thenAnswer(call -> {
                final PacketType type = call.getArgument(0);
                final PacketWrapper wrapper = spy(new PacketWrapperImpl(type, null, user));
                doAnswer(ignored -> {
                    sent.add(type);
                    return null;
                }).when(wrapper).scheduleSend(BedrockProtocol.class);
                wrappers.put(type, wrapper);
                return wrapper;
            });
            final var send = ResourcePackPackets.class.getDeclaredMethod("sendJavaResourcePack", UserConnection.class,
                    ConvertedResourcePackCache.Pack.class, UUID.class, boolean.class);
            send.setAccessible(true);
            send.invoke(null, user, pack, token, replaceStack);
        }
        assertEquals(replaceStack ? List.of(ClientboundConfigurationPackets26_4.RESOURCE_PACK_POP,
                ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH) : List.of(ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH), sent);
        if (replaceStack) {
            assertNull(wrappers.get(ClientboundConfigurationPackets26_4.RESOURCE_PACK_POP).get(Types.OPTIONAL_UUID, 0));
        }
        final PacketWrapper request = wrappers.get(ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH);
        assertEquals(id, request.get(Types.UUID, 0));
        assertEquals("http://localhost/packs?token=" + token, request.get(Types.STRING, 0));
        assertEquals("exact-zip-hash", request.get(Types.STRING, 1));
    }

    @Test
    void javaReportsReleaseTheJoinOnceAndNeverReachTheServer() throws Exception {
        final UserConnection user = mock(UserConnection.class);
        final UUID base = UUID.randomUUID();
        final List<Boolean> joined = new ArrayList<>();
        final JavaResourcePackGate gate = new JavaResourcePackGate((loaded, blocks) -> joined.add(loaded));
        gate.expect(base, null);
        when(user.get(JavaResourcePackGate.class)).thenReturn(gate);
        final var protocol = new ResponseProtocol();
        // A previous server's pack, then the base, reported again by a later reload.
        final List<Map.Entry<UUID, ResourcePackAction>> reports = List.of(Map.entry(UUID.randomUUID(), ResourcePackAction.DISCARDED),
                Map.entry(base, ResourcePackAction.ACCEPTED), Map.entry(base, ResourcePackAction.DOWNLOADED),
                Map.entry(base, ResourcePackAction.SUCCESSFULLY_LOADED), Map.entry(base, ResourcePackAction.SUCCESSFULLY_LOADED));
        for (final Map.Entry<UUID, ResourcePackAction> report : reports) {
            final var input = Unpooled.buffer();
            try {
                Types.UUID.write(input, report.getKey());
                Types.VAR_INT.write(input, report.getValue().ordinal());
                final var wrapper = new PacketWrapperImpl(ServerboundConfigurationPackets1_21_9.RESOURCE_PACK, input, user);
                protocol.response.handle(wrapper);
                // Minehut disconnected with "Illegal duplicate resource pack response" when a second report reached it.
                assertTrue(wrapper.isCancelled());
                assertFalse(input.isReadable());
            } finally {
                input.release();
            }
        }
        assertEquals(List.of(true), joined);
    }

    private static final class ResponseProtocol extends BedrockProtocol {
        private PacketHandler response;

        private ResponseProtocol() {
            ResourcePackPackets.register(this);
        }

        @Override
        public void registerServerboundTransition(final ServerboundPacketType source,
                final ServerboundBedrockPackets destination, final PacketHandler handler) {
            if (source == ServerboundConfigurationPackets1_21_9.RESOURCE_PACK) {
                this.response = handler;
            }
        }

    }

}
