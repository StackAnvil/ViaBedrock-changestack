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
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.ServerboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v1_21_7to1_21_9.packet.ServerboundConfigurationPackets1_21_9;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.EventLoop;
import net.raphimc.viabedrock.ViaBedrock;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.raphimc.viabedrock.api.resourcepack.http.ConvertedResourcePackCache;
import net.raphimc.viabedrock.api.resourcepack.http.ResourcePackHttpServer;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ResourcePackAction;
import net.raphimc.viabedrock.protocol.storage.JavaResourcePackBatch;
import net.raphimc.viabedrock.protocol.storage.JavaResourcePackGate;
import net.raphimc.viabedrock.protocol.storage.NativeResourcePublication;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class JavaResourcePackPublicationTest {

    private final Map<Class<?>, Object> stored = new HashMap<>();
    private final List<PacketType> sent = new ArrayList<>();
    private final List<UUID> pushed = new ArrayList<>();
    private final UserConnection user = this.user();
    private final ResourcePackHttpServer server = mock(ResourcePackHttpServer.class);
    private final ResourcePackStorage storage = mock(ResourcePackStorage.class);
    private final ConvertedResourcePackCache.Pack base = pack();

    @Test
    void aJoinWithCustomBlocksPushesTheBaseSupplementAndPayloadForOneReload() throws Exception {
        final var supplement = pack();
        final var payload = pack();
        when(this.storage.getCustomBlockVisuals()).thenReturn(Map.of(1, mock(CustomBlockVisual.class)));
        when(this.server.prepare(this.storage)).thenReturn(CompletableFuture.completedFuture(supplement));
        final List<Boolean> joined = new ArrayList<>();
        this.run(() -> {
            // The stack response put the batch, and the registered native channel requested the payload.
            this.batch().expectNativePayload();
            ResourcePackPackets.loadJavaResourcePacks(this.user, null, joined::add);
            assertEquals(List.of(), this.sent, "the base waits for the payload that is still being prepared");
            pushNativePayload(this.user, payload);
        });
        // Java receives all three packs before its first download finishes, so it applies them in one reload.
        assertEquals(List.of(ClientboundConfigurationPackets26_4.RESOURCE_PACK_POP, ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH,
                ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH, ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH), this.sent);
        assertEquals(List.of(this.base.id(), supplement.id(), payload.id()), this.pushed);
        assertFalse(this.user.has(JavaResourcePackBatch.class));

        final PacketHandler response = new ResponseProtocol().response;
        for (final UUID id : List.of(payload.id(), this.base.id(), supplement.id())) {
            this.report(response, id);
        }
        assertEquals(List.of(true), joined);
        verify(this.storage).setLoadedOnJavaClient();
        assertFalse(this.user.has(JavaResourcePackGate.class));
    }

    @Test
    void aPayloadPreparedAfterThePacksWerePushedStillReachesJava() throws Exception {
        final var payload = pack();
        when(this.storage.getCustomBlockVisuals()).thenReturn(Map.of());
        this.run(() -> {
            ResourcePackPackets.loadJavaResourcePacks(this.user, null, loaded -> { });
            assertEquals(List.of(this.base.id()), this.pushed);
            // The client registered the native channel only now, so its payload costs a second reload.
            pushNativePayload(this.user, payload);
        });
        assertEquals(List.of(this.base.id(), payload.id()), this.pushed);
    }

    @Test
    void aStaleSupplementCannotBePublishedAboveTheReplacementBase() throws Exception {
        this.assertIgnoredSupplement(false);
    }

    @Test
    void aStaleSupplementFailureCannotKickTheReplacementJoin() throws Exception {
        this.assertIgnoredSupplement(true);
    }

    private void assertIgnoredSupplement(final boolean failed) throws Exception {
        final var future = new CompletableFuture<ConvertedResourcePackCache.Pack>();
        when(this.storage.getCustomBlockVisuals()).thenReturn(Map.of(1, mock(CustomBlockVisual.class)));
        when(this.server.prepare(this.storage)).thenReturn(future);
        final List<Boolean> joined = new ArrayList<>();
        try (var protocol = mockStatic(BedrockProtocol.class)) {
            this.run(() -> {
                ResourcePackPackets.loadJavaResourcePacks(this.user, null, joined::add);
                this.stored.put(ResourcePackStorage.class, mock(ResourcePackStorage.class));
                if (failed) {
                    future.completeExceptionally(new IllegalStateException("Old conversion failed"));
                } else {
                    future.complete(pack());
                }
            });
            protocol.verifyNoInteractions();
        }
        verify(this.server, never()).addConnection(any(), any(), any());
        assertEquals(List.of(), this.sent);
        assertTrue(joined.isEmpty());
    }

    private void run(final Body body) throws Exception {
        this.stored.put(ResourcePackStorage.class, this.storage);
        this.stored.put(JavaResourcePackBatch.class, new JavaResourcePackBatch(this.storage, new JavaResourcePackBatch.Push(this.base, UUID.randomUUID())));
        this.stored.put(NativeResourcePublication.class, new NativeResourcePublication(this.storage));
        when(this.server.getUrl()).thenReturn("http://localhost/packs");
        try (var via = mockStatic(ViaBedrock.class);
             var packets = mockStatic(PacketWrapper.class)) {
            via.when(ViaBedrock::getResourcePackServer).thenReturn(this.server);
            packets.when(() -> PacketWrapper.create(any(PacketType.class), same(this.user))).thenAnswer(call -> {
                final PacketType type = call.getArgument(0);
                final PacketWrapper wrapper = spy(new PacketWrapperImpl(type, null, this.user));
                doAnswer(ignored -> this.record(type, wrapper)).when(wrapper).scheduleSend(BedrockProtocol.class);
                doAnswer(ignored -> this.record(type, wrapper)).when(wrapper).send(BedrockProtocol.class);
                return wrapper;
            });
            body.run();
        }
    }

    private Object record(final PacketType type, final PacketWrapper wrapper) throws Exception {
        this.sent.add(type);
        if (type == ClientboundConfigurationPackets26_4.RESOURCE_PACK_PUSH) {
            this.pushed.add(wrapper.get(Types.UUID, 0));
        }
        return null;
    }

    private JavaResourcePackBatch batch() {
        return (JavaResourcePackBatch) this.stored.get(JavaResourcePackBatch.class);
    }

    @SuppressWarnings("unchecked")
    private UserConnection user() {
        final UserConnection user = mock(UserConnection.class);
        final Channel channel = mock(Channel.class);
        final EventLoop eventLoop = mock(EventLoop.class);
        final ProtocolInfo protocolInfo = mock(ProtocolInfo.class);
        when(user.getChannel()).thenReturn(channel);
        when(user.getProtocolInfo()).thenReturn(protocolInfo);
        when(protocolInfo.getServerState()).thenReturn(State.CONFIGURATION);
        when(channel.eventLoop()).thenReturn(eventLoop);
        when(channel.isActive()).thenReturn(true);
        doAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return null;
        }).when(eventLoop).execute(any(Runnable.class));
        when(user.get(any())).thenAnswer(call -> this.stored.get(call.<Class<?>>getArgument(0)));
        when(user.has(any())).thenAnswer(call -> this.stored.containsKey(call.<Class<?>>getArgument(0)));
        when(user.remove(any())).thenAnswer(call -> this.stored.remove(call.<Class<?>>getArgument(0)));
        doAnswer(call -> {
            final StorableObject object = call.getArgument(0);
            this.stored.put(object.getClass(), object);
            return null;
        }).when(user).put(any());
        return user;
    }

    private static void pushNativePayload(final UserConnection user, final ConvertedResourcePackCache.Pack payload) throws Exception {
        final var push = ResourcePackPackets.class.getDeclaredMethod("pushNativePayload", UserConnection.class,
                NativeResourcePublication.class, ConvertedResourcePackCache.Pack.class, Throwable.class);
        push.setAccessible(true);
        push.invoke(null, user, user.get(NativeResourcePublication.class), payload, null);
    }

    private void report(final PacketHandler response, final UUID id) throws Exception {
        final var input = Unpooled.buffer();
        try {
            Types.UUID.write(input, id);
            Types.VAR_INT.write(input, ResourcePackAction.SUCCESSFULLY_LOADED.ordinal());
            final var wrapper = new PacketWrapperImpl(ServerboundConfigurationPackets1_21_9.RESOURCE_PACK, input, this.user);
            response.handle(wrapper);
            assertTrue(wrapper.isCancelled());
        } finally {
            input.release();
        }
    }

    private static ConvertedResourcePackCache.Pack pack() {
        return new ConvertedResourcePackCache.Pack(null, new byte[0], 0, "zip-hash", UUID.randomUUID(), Map.of());
    }

    @FunctionalInterface
    private interface Body {

        void run() throws Exception;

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
