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
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.scoreboard.ScoreboardEntry;
import net.raphimc.viabedrock.api.model.scoreboard.ScoreboardObjective;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.IdentityDefinition_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ObjectiveSortOrder;
import net.raphimc.viabedrock.protocol.storage.PlayerListStorage;
import net.raphimc.viabedrock.protocol.storage.ScoreboardTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScoreboardIdentityPacketTest {

    @Test
    void incompleteScoreBatchesDoNotPublishEarlierRows() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        HudPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        final var packet = ClientboundBedrockPackets.SET_SCORE;
        verify(protocol).registerClientbound(eq(packet), isNull(), handler.capture());

        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var tracker = new ScoreboardTracker();
        when(user.get(ScoreboardTracker.class)).thenReturn(tracker);
        final var points = new ScoreboardObjective("points", ObjectiveSortOrder.Descending);
        tracker.addObjective("points", points);
        final var input = Unpooled.buffer();
        try {
            input.writeByte(2);
            for (int id = 1; id <= 2; id++) {
                input.writeByte(3);
                BedrockTypes.STRING.write(input, "changefakeplayer");
                BedrockTypes.VAR_LONG.write(input, (long) id);
                BedrockTypes.STRING.write(input, "points");
                input.writeIntLE(10 * id);
                BedrockTypes.STRING.write(input, "Row " + id);
            }
            final int size = input.writerIndex();
            input.writerIndex(size - 1);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertNull(points.getEntry(1L));
            input.setIndex(0, size);
            input.setByte(0, 1);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertNull(points.getEntry(1L));
            input.setIndex(0, size);
            input.setByte(0, 2);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertEquals(10, points.getEntry(1L).score());
            assertEquals(20, points.getEntry(2L).score());
        } finally {
            input.release();
        }
    }

    @Test
    void sharedIdKeepsIndependentScoresAndRestoresOriginalOwnersAfterRemapping() {
        final var user = mock(UserConnection.class);
        final var tracker = new ScoreboardTracker();
        final var players = new PlayerListStorage();
        when(user.get(ScoreboardTracker.class)).thenReturn(tracker);
        when(user.get(PlayerListStorage.class)).thenReturn(players);
        final UUID alex = UUID.randomUUID();
        players.addPlayer(alex, 11, "Alex");
        players.addPlayer(UUID.randomUUID(), 12, "Lee");
        final var first = new ScoreboardObjective("first", ObjectiveSortOrder.Descending);
        final var second = new ScoreboardObjective("second", ObjectiveSortOrder.Descending);
        tracker.addObjective("first", first);
        tracker.addObjective("second", second);
        try (var packets = mockStatic(PacketWrapper.class)) {
            final var packet = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_SCORE, user)).thenReturn(packet);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.RESET_SCORE, user)).thenReturn(packet);
            HudPackets.changeScore(tracker, user, "first", fake(7L, 10, "old"));
            HudPackets.changeScore(tracker, user, "second", fake(7L, 15, "other"));
            HudPackets.changeScore(tracker, user, "first", fake(8L, 3, "third"));
            identities(user, 0, 2, 14, 1, 22, 16, 1, 24);
            assertEquals("Alex", first.getEntry(7).javaName());
            assertEquals("Alex", second.getEntry(7).javaName());
            assertEquals("Lee", first.getEntry(8).javaName());
            HudPackets.changeScore(tracker, user, "second", fake(7L, 21, "replacement"));
            assertEquals(10, first.getEntry(7).score());
            assertEquals(21, second.getEntry(7).score());
            assertEquals("Alex", second.getEntry(7).javaName());

            assertThrows(IllegalArgumentException.class, () -> identities(user, 1, 2, 14, 0, 16, 1, 22));
            assertThrows(IllegalArgumentException.class, () -> identities(user, 0, 1, 14, 1, 1));
            assertThrows(IllegalArgumentException.class, () -> identities(user, 0, 1, 14, 0));
            assertThrows(IllegalArgumentException.class, () -> identities(user, 1, 1, 14, 0, 1));
            assertEquals("Alex", first.getEntry(7).javaName());
            players.addPlayer(alex, 11, "Renamed");
            for (final var objective : tracker.objectives()) {
                assertTrue(objective.refreshPlayers(user, Set.of(11L)));
                assertEquals("Renamed", objective.getEntry(7).javaName());
                assertFalse(objective.refreshPlayers(user, Set.of(11L)));
            }
            identities(user, 1, 2, 14, 0, 16, 0);
            assertEquals("old", first.getEntry(7).javaName());
            assertEquals("replacement", second.getEntry(7).javaName());
            assertEquals("third", first.getEntry(8).javaName());
            HudPackets.changeScore(tracker, user, "first", fake(9L, 5, "old"));
            HudPackets.removeScoreEntries(tracker, user, 7, null);
            assertNull(second.getEntry(7));
            assertNull(first.getEntry(7));
            assertEquals(5, first.getEntry(9).score());
        }
    }

    @Test
    void identityUpdatesOnlyBindUnassignedAliases() {
        final var user = mock(UserConnection.class);
        final var tracker = new ScoreboardTracker();
        final var players = new PlayerListStorage();
        when(user.get(ScoreboardTracker.class)).thenReturn(tracker);
        when(user.get(PlayerListStorage.class)).thenReturn(players);
        players.addPlayer(UUID.randomUUID(), 11, "River");
        players.addPlayer(UUID.randomUUID(), 12, "Lake");
        final var board = new ScoreboardObjective("round", ObjectiveSortOrder.Descending);
        tracker.addObjective("round", board);

        try (var packets = mockStatic(PacketWrapper.class)) {
            final var packet = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_SCORE, user)).thenReturn(packet);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.RESET_SCORE, user)).thenReturn(packet);
            HudPackets.changeScore(tracker, user, "round", new ScoreboardEntry(1L, 37, IdentityDefinition_Type.Player, 11L, null));
            HudPackets.changeScore(tracker, user, "round", new ScoreboardEntry(2L, 22, IdentityDefinition_Type.Entity, -101L, null));
            identities(user, 0, 2, 2, 1, 24, 4, 1, 22);
            assertEquals("River", board.getEntry(1).javaName());
            assertEquals("-101", board.getEntry(2).javaName());

            HudPackets.changeScore(tracker, user, "round", fake(3L, 73, "Camp"));
            identities(user, 0, 2, 6, 1, 24, 6, 1, 22);
            assertEquals("Lake", board.getEntry(3).javaName());
            identities(user, 0, 1, 6, 1, 22);
            assertEquals("Lake", board.getEntry(3).javaName());
            HudPackets.changeScore(tracker, user, "round", new ScoreboardEntry(3L, 15, IdentityDefinition_Type.Entity, -23L, null));
            assertEquals("-23", board.getEntry(3).javaName());
        }
    }

    private static ScoreboardEntry fake(final long id, final int score, final String name) {
        return new ScoreboardEntry(id, score, IdentityDefinition_Type.FakePlayer, null, name);
    }

    private static void identities(final UserConnection user, final int... bytes) {
        final var input = Unpooled.buffer();
        try {
            for (final int value : bytes) {
                input.writeByte(value);
            }
            HudPackets.updateScoreboardIdentities(new PacketWrapperImpl(ClientboundBedrockPackets.SET_SCOREBOARD_IDENTITY, input, user));
            assertFalse(input.isReadable());
        } finally {
            input.release();
        }
    }

}
