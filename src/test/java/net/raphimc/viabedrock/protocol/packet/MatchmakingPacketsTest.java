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
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.io.NbtUtf8;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.ResourcePackFixtures;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MatchmakingState;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.MatchmakingQueue;
import net.raphimc.viabedrock.protocol.storage.NativeToastQueue;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class MatchmakingPacketsTest {

    @Test
    void directServerCannotStartMatchmakingOrAnnounceCancellation() throws Exception {
        final var fixture = new Fixture();
        when(fixture.user.get(MatchmakingQueue.class)).thenReturn(null);
        fixture.receive(1, "Parkour", null, null);
        fixture.receive(6, "Parkour", null, null);
        MatchmakingPackets.handleExit(fixture.user);
        verifyNoInteractions(fixture.toasts);
    }

    @Test
    void cancellationReadsEachOptionalFieldIndependently() throws Exception {
        final var fixture = new Fixture();
        fixture.receive(3, "Parkour", null, null);
        fixture.receive(3, "Parkour", "Alex", null);
        fixture.receive(3, "Parkour", null, true);
        fixture.receive(3, "Parkour", "Sam", false);
        final var messages = inOrder(fixture.toasts);
        for (String message : List.of("The queue was canceled", "Alex canceled the queue", "You left the queue", "Sam canceled the queue")) {
            messages.verify(fixture.toasts).add(new NativeToastQueue.Toast(message, ""));
        }
    }

    @Test
    void malformedStateCannotDismissAnActiveQueue() throws Exception {
        final var fixture = new Fixture();
        fixture.queue.enter("Parkour", 0);
        assertThrows(IllegalArgumentException.class, () -> fixture.receive(255, "", null, null));
        assertThrows(IllegalArgumentException.class, () -> fixture.receive(2, "x".repeat(101), null, null));
        assertThrows(IllegalArgumentException.class, () -> fixture.receive(3, "", "x".repeat(41), false));
        assertThrows(IllegalArgumentException.class, () -> fixture.receive(3, "", null, null, (byte) 1));
        assertTrue(fixture.queue.inQueue());
        verifyNoInteractions(fixture.toasts);
    }

    @Test
    void stateToastsUseTheNativeKeysAndArguments() throws Exception {
        final LanguageTable texts = texts();
        assertNull(MatchmakingPackets.message(MatchmakingState.Matchmaking, "Bed Wars", null, texts),
                "the queue popup replaces the in-queue toast");
        assertEquals("Loading Bed Wars!",
                MatchmakingPackets.message(MatchmakingState.MatchFound, "Bed Wars", null, texts));
        assertEquals("The queue was canceled",
                MatchmakingPackets.message(MatchmakingState.Canceled, "Bed Wars", null, texts));
        assertEquals("You left the queue",
                MatchmakingPackets.message(MatchmakingState.Canceled, "Bed Wars", new MatchmakingPackets.Options("", true), texts));
        assertEquals("Alex canceled the queue",
                MatchmakingPackets.message(MatchmakingState.Canceled, "Bed Wars", new MatchmakingPackets.Options("Alex", false), texts));
        assertEquals("The party has left the queue",
                MatchmakingPackets.message(MatchmakingState.PlayerLeftParty, "Bed Wars", null, texts));
        assertEquals("You left the server, the queue is canceled",
                MatchmakingPackets.message(MatchmakingState.PlayerLeftServer, "Bed Wars", new MatchmakingPackets.Options("", true), texts));
        assertEquals("Alex left the server, the queue is canceled",
                MatchmakingPackets.message(MatchmakingState.PlayerLeftServer, "Bed Wars", new MatchmakingPackets.Options("Alex", false), texts));
        assertEquals("The queue was canceled",
                MatchmakingPackets.message(MatchmakingState.PlayerLeftServer, "Bed Wars", null, texts));
        assertEquals("The server shut down, the queue is canceled",
                MatchmakingPackets.message(MatchmakingState.ServerShutdown, "Bed Wars", null, texts));
        assertEquals("The queue timed out",
                MatchmakingPackets.message(MatchmakingState.TimedOut, "Bed Wars", null, texts));
        assertEquals("Rejoining the queue with your party",
                MatchmakingPackets.message(MatchmakingState.RequeueAsParty, "Bed Wars", null, texts));
        assertNull(MatchmakingPackets.message(MatchmakingState.Idle, "Bed Wars", null, texts));
    }

    private static LanguageTable texts() throws Exception {
        return ResourcePackFixtures.storage(List.of(pack(String.join("\n",
                "matchmaking.toast.inQueue=In queue: %s",
                "matchmaking.toast.loading=Loading %s!",
                "matchmaking.toast.canceled=The queue was canceled",
                "matchmaking.toast.queueCanceled=You left the queue",
                "matchmaking.toast.canceledByPlayer=%s canceled the queue",
                "matchmaking.toast.partyLeftQueue=The party has left the queue",
                "matchmaking.toast.localPlayerLeftServer=You left the server, the queue is canceled",
                "matchmaking.toast.playerLeftServer=%s left the server, the queue is canceled",
                "matchmaking.toast.serverShutdown=The server shut down, the queue is canceled",
                "matchmaking.toast.timedOut=The queue timed out",
                "matchmaking.toast.requeueAsParty=Rejoining the queue with your party")))).resources().language("en_US");
    }

    private static ResourcePack pack(final String lang) throws Exception {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"Matchmaking texts\"}}");
        content.put("texts/en_US.lang", NbtUtf8.encode(lang));
        return new ResourcePack(content);
    }

    private static final class Fixture {

        private final UserConnection user = mock(UserConnection.class);
        private final MatchmakingQueue queue = new MatchmakingQueue();
        private final NativeToastQueue toasts = mock(NativeToastQueue.class);
        private final PacketHandler handler;

        private Fixture() throws Exception {
            final var resources = mock(ResourcePackStorage.class);
            final var channels = mock(ChannelStorage.class);
            when(channels.hasChannel(anyString())).thenReturn(true);
            when(this.user.get(ChannelStorage.class)).thenReturn(channels);
            when(resources.getUiContextGeneration()).thenReturn(1);
            final var language = texts();
            when(resources.getTexts()).thenReturn(language);
            when(this.user.get(ResourcePackStorage.class)).thenReturn(resources);
            when(this.user.get(MatchmakingQueue.class)).thenReturn(this.queue);
            when(this.user.get(NativeToastQueue.class)).thenReturn(this.toasts);
            final var protocol = mock(BedrockProtocol.class);
            MatchmakingPackets.register(protocol);
            final var registered = ArgumentCaptor.forClass(PacketHandler.class);
            verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.MATCHMAKING_STATE), isNull(), registered.capture());
            this.handler = registered.getValue();
        }

        private void receive(final int state, final String destination, final String player, final Boolean local, final byte... tail) throws Exception {
            final var payload = Unpooled.buffer();
            try {
                payload.writeByte(state);
                BedrockTypes.STRING.write(payload, destination);
                payload.writeBoolean(true).writeBoolean(player != null);
                if (player != null) {
                    BedrockTypes.STRING.write(payload, player);
                }
                payload.writeBoolean(local != null);
                if (local != null) {
                    payload.writeBoolean(local);
                }
                payload.writeBytes(tail);
                this.handler.handle(new PacketWrapperImpl(ClientboundBedrockPackets.MATCHMAKING_STATE, payload, this.user));
                assertEquals(0, payload.readableBytes());
            } finally {
                payload.release();
            }
        }

    }

}
