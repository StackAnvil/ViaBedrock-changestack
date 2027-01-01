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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.packet.mapping.PacketMapping;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ClientSettingsStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.NativeHudBossBars;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BossEventAcknowledgementTest {

    private static final long LOCAL_PLAYER = 36357902279722580L;
    // Galaxite's 1.26.60 load probe for the local player, and the official client's replies.
    private static final String ADD = "a899caa2b9d49581010003c2a77203c2a772000000000000";
    private static final String REMOVE = "a899caa2b9d4958101020000000000000000";
    private static final String PLAYER_ADDED = "a899caa2b9d49581010103c2a77203c2a772000000000100";
    private static final String PLAYER_REMOVED = "a899caa2b9d4958101030000000000000100";
    private static final String UPDATE_PERCENT = "a899caa2b9d49581010400000000003f0000";

    @Test
    void malformedBossEventsLeaveRegistrationAndProgressIntact() throws Exception {
        final var fixture = new Fixture(LOCAL_PLAYER);
        final var bars = fixture.user.get(NativeHudBossBars.class);
        fixture.receive(ADD + "00");
        fixture.receive(ADD.substring(0, ADD.length() - 2));
        assertNull(bars.get(LOCAL_PLAYER));
        assertTrue(fixture.sent.isEmpty());

        fixture.receive(ADD);
        fixture.receive(UPDATE_PERCENT + "00");
        fixture.receive("a899caa2b9d49581010400000000c07f0000");
        fixture.receive(REMOVE + "00");
        assertEquals(0F, bars.get(LOCAL_PLAYER).progress());
        assertEquals(List.of(PLAYER_ADDED), fixture.sent);

        fixture.receive(UPDATE_PERCENT);
        assertEquals(0.5F, bars.get(LOCAL_PLAYER).progress());
        fixture.receive(REMOVE);
        assertNull(bars.get(LOCAL_PLAYER));
        assertEquals(List.of(PLAYER_ADDED, PLAYER_REMOVED), fixture.sent);
    }

    @Test
    void ignoresBossRegistrationBeforeSpawnButAcceptsLaterAdds() throws Exception {
        final var fixture = new Fixture(LOCAL_PLAYER);
        final var bars = fixture.user.get(NativeHudBossBars.class);
        when(fixture.player.isInitiallySpawned()).thenReturn(false);
        fixture.receive(ADD);
        when(fixture.player.isInitiallySpawned()).thenReturn(true);
        fixture.receive(UPDATE_PERCENT);
        assertNull(bars.get(LOCAL_PLAYER));
        fixture.receive(REMOVE);
        assertTrue(fixture.sent.isEmpty());

        fixture.receive(ADD);
        assertNotNull(bars.get(LOCAL_PLAYER));
        assertEquals(List.of(PLAYER_ADDED), fixture.sent);
    }

    @Test
    void keepsTheBarSmoothAndChangesColorOnlyOnStyleUpdates() throws Exception {
        final var fixture = new Fixture(LOCAL_PLAYER);
        final String actor = "a899caa2b9d4958101";
        fixture.receive(actor + "00014101420000003f0301");
        final var bar = fixture.user.get(NativeHudBossBars.class).get(LOCAL_PLAYER);

        assertEquals(0, bar.overlay());
        fixture.receive(actor + "060000000000000203");
        assertEquals(3, bar.color());
        assertEquals(0, bar.overlay());

        fixture.receive(actor + "070000000000000103");
        assertEquals(1, bar.color());
        assertEquals(0, bar.overlay());

        fixture.receive(actor + "0700000000000002ff");
        assertEquals(2, bar.color());
        assertEquals(0, bar.overlay());
        assertEquals(1, fixture.sent.size());
    }

    @Test
    void filtersDisplayedNamesButAcknowledgesBothOriginalNames() throws Exception {
        final var fixture = new Fixture(LOCAL_PLAYER);
        final var settings = mock(ClientSettingsStorage.class);
        doReturn(settings).when(fixture.user).get(ClientSettingsStorage.class);
        when(settings.textFiltering()).thenReturn(true);
        final String actor = "a899caa2b9d4958101";
        final var bars = fixture.user.get(NativeHudBossBars.class);

        fixture.receive(actor + "00014101420000003f0300");
        assertEquals(List.of("B"), bars.names());
        assertEquals(List.of(actor + "0101410142000000000100"), fixture.sent);

        fixture.receive(actor + "0501430144000000000000");
        assertEquals(List.of("D"), bars.names());
        fixture.receive(actor + "05014500000000000000");
        assertEquals(List.of("E"), bars.names());

        when(settings.textFiltering()).thenReturn(false);
        fixture.receive(actor + "0501460147000000000000");
        assertEquals(List.of("F"), bars.names());
    }

    private static final class Fixture {

        private final List<String> sent = new ArrayList<>();
        private final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
        private final UserConnection user = mock(UserConnection.class);
        private final TestProtocol protocol = new TestProtocol();

        private Fixture(final long trackedActor) {
            final var tracker = mock(EntityTracker.class);
            when(tracker.getClientPlayer()).thenReturn(this.player);
            when(this.player.isInitiallySpawned()).thenReturn(true);
            when(tracker.getEntityByUid(trackedActor)).thenReturn(mock(Entity.class));
            final Map<Class<?>, Object> storage = Map.of(
                    EntityTracker.class, tracker,
                    NativeHudBossBars.class, new NativeHudBossBars(),
                    ChannelStorage.class, new ChannelStorage());
            ConnectionFixtures.bindStorage(this.user, storage);
            when(this.user.has(any())).thenAnswer(call -> storage.containsKey(call.getArgument(0)));
            final var info = mock(ProtocolInfo.class, RETURNS_DEEP_STUBS);
            when(info.getClientState()).thenReturn(State.PLAY);
            when(this.user.getProtocolInfo()).thenReturn(info);
        }

        private void receive(final String payload) throws Exception {
            final var input = Unpooled.wrappedBuffer(HexFormat.of().parseHex(payload));
            try {
                final var packet = spy(new PacketWrapperImpl(ClientboundBedrockPackets.BOSS_EVENT, input, this.user));
                final var reply = spy(new PacketWrapperImpl(ServerboundBedrockPackets.BOSS_EVENT, null, this.user));
                doAnswer(send -> {
                    final var buffer = Unpooled.buffer();
                    try {
                        reply.writeToBuffer(buffer);
                        assertEquals(ServerboundBedrockPackets.BOSS_EVENT.getId(), Types.VAR_INT.readPrimitive(buffer));
                        final byte[] bytes = new byte[buffer.readableBytes()];
                        buffer.readBytes(bytes);
                        this.sent.add(HexFormat.of().formatHex(bytes));
                    } finally {
                        buffer.release();
                    }
                    return null;
                }).when(reply).sendToServer(BedrockProtocol.class);
                doReturn(reply).when(packet).create(ServerboundBedrockPackets.BOSS_EVENT);
                final var mapping = this.protocol.mapping(packet);
                mapping.applyType(packet);
                mapping.handler().handle(packet);
                assertTrue(packet.isCancelled());
                assertFalse(input.isReadable());
            } finally {
                input.release();
            }
        }

    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            HudPackets.register(this);
        }

        private PacketMapping mapping(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }

    }

}
