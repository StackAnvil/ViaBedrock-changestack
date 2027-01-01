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
package net.raphimc.viabedrock.api.model.scoreboard;

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.scoreboard.ScoreboardObjective.Display;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.IdentityDefinition_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ObjectiveSortOrder;
import net.raphimc.viabedrock.protocol.packet.HudPackets;
import net.raphimc.viabedrock.protocol.storage.PlayerListStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.storage.ScoreboardTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScoreboardPresentationTest {

    @Test
    void unknownCriteriaAndMalformedClearsKeepTheSidebarBound() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        HudPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        final var packet = ClientboundBedrockPackets.SET_DISPLAY_OBJECTIVE;
        verify(protocol).registerClientbound(eq(packet), eq(ClientboundPackets26_4.SET_DISPLAY_OBJECTIVE), handler.capture());

        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var tracker = new ScoreboardTracker();
        when(user.get(ScoreboardTracker.class)).thenReturn(tracker);
        final var points = new ScoreboardObjective("points", ObjectiveSortOrder.Descending);
        tracker.addObjective("points", points);
        tracker.setSidebar("points", "First");
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, "sidebar");
            BedrockTypes.STRING.write(input, "second");
            BedrockTypes.STRING.write(input, "Second");
            BedrockTypes.STRING.write(input, "other");
            BedrockTypes.VAR_INT.write(input, 0);
            final var unknown = new PacketWrapperImpl(packet, input, user);
            handler.getValue().handle(unknown);
            assertTrue(unknown.isCancelled());
            assertFalse(tracker.hasObjective("second"));
            assertSame(points, tracker.sidebar());

            input.clear();
            BedrockTypes.STRING.write(input, "sidebar");
            input.writeZero(4);
            final int size = input.writerIndex();
            input.writeByte(1);
            final var clear = new PacketWrapperImpl(packet, input, user);
            handler.getValue().handle(clear);
            assertTrue(clear.isCancelled());
            assertSame(points, tracker.sidebar());
            input.setIndex(0, size);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertNull(tracker.sidebar());
            assertSame(points, tracker.getObjective("points"));
        } finally {
            input.release();
        }
    }

    @Test
    void onlyCompleteRemovalsClearBothDisplaysAndAllowNameReuse() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        HudPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        final var packet = ClientboundBedrockPackets.REMOVE_OBJECTIVE;
        verify(protocol).registerClientbound(eq(packet), isNull(), handler.capture());

        final var user = mock(UserConnection.class);
        final var tracker = new ScoreboardTracker();
        when(user.get(ScoreboardTracker.class)).thenReturn(tracker);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var points = new ScoreboardObjective("points", ObjectiveSortOrder.Descending);
        tracker.addObjective("points", points);
        final var other = new ScoreboardObjective("other", ObjectiveSortOrder.Descending);
        tracker.addObjective("other", other);
        tracker.setSidebar("points", "First");
        points.addDisplay(user, Display.SIDEBAR);
        points.addDisplay(user, Display.PLAYERS);
        final var input = Unpooled.buffer();
        try (var packets = mockStatic(PacketWrapper.class)) {
            final var sidebar = mock(PacketWrapper.class);
            final var players = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_OBJECTIVE, user)).thenReturn(sidebar, players);
            BedrockTypes.STRING.write(input, "points");
            final int size = input.writerIndex();
            input.writeByte(0);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertSame(points, tracker.sidebar());
            input.setIndex(0, size - 1);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertSame(points, tracker.sidebar());
            verifyNoInteractions(sidebar, players);

            input.setIndex(0, size);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertNull(tracker.sidebar());
            assertFalse(tracker.hasObjective("points"));
            input.setIndex(0, size);
            handler.getValue().handle(new PacketWrapperImpl(packet, input, user));
            assertSame(other, tracker.getObjective("other"));
            verify(sidebar).write(Types.STRING, "s:points");
            verify(players).write(Types.STRING, "p:points");
            verify(sidebar).send(BedrockProtocol.class);
            verify(players).send(BedrockProtocol.class);
            tracker.addObjective("points", new ScoreboardObjective("points", ObjectiveSortOrder.Descending));
            assertNull(tracker.sidebar());
        } finally {
            input.release();
        }
    }

    @Test
    void keepsFormattedNumbersAndPlayersWithMatchingLabelsSeparateOnTheSidebar() {
        final var user = mock(UserConnection.class);
        final var packs = mock(ResourcePackStorage.class, RETURNS_DEEP_STUBS);
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        final var players = new PlayerListStorage();
        when(user.get(PlayerListStorage.class)).thenReturn(players);
        players.addPlayer(UUID.randomUUID(), 11, "Lake");
        players.addPlayer(UUID.randomUUID(), 12, "");
        when(packs.getTexts().get("commands.scoreboard.players.offlinePlayerName")).thenReturn("Player Offline");

        final var numbered = sidebarScore(user, new ScoreboardEntry(1L, 43, IdentityDefinition_Type.FakePlayer, null, "§a#1 Race"));
        final var label = sidebarScore(user, new ScoreboardEntry(2L, 24, IdentityDefinition_Type.FakePlayer, null, "Lake"));
        final var player = sidebarScore(user, new ScoreboardEntry(3L, 17, IdentityDefinition_Type.Player, 11L, null));
        final var unnamed = sidebarScore(user, new ScoreboardEntry(4L, 10, IdentityDefinition_Type.Player, 12L, null));
        assertFalse(numbered.get(Types.STRING, 0).startsWith("#"));
        assertEquals(TextUtil.stringToNbt("§a#1 Race"), numbered.get(Types.OPTIONAL_TAG, 0));
        assertNotEquals(label.get(Types.STRING, 0), player.get(Types.STRING, 0));
        assertEquals(label.get(Types.OPTIONAL_TAG, 0), player.get(Types.OPTIONAL_TAG, 0));
        assertEquals(TextUtil.stringToNbt("Player Offline"), unnamed.get(Types.OPTIONAL_TAG, 0));
    }

    private static PacketWrapper sidebarScore(final UserConnection user, final ScoreboardEntry entry) {
        final var objective = new ScoreboardObjective("round", ObjectiveSortOrder.Descending);
        final var packet = new PacketWrapperImpl(ClientboundPackets26_4.SET_SCORE, null, null);
        entry.updateJavaName(user);
        objective.writeJavaScore(packet, entry);
        return packet;
    }

    @Test
    void hiddenScoresAppearOnlyWhileBoundToTheVisiblePlayer() {
        final var user = mock(UserConnection.class);
        final var players = new PlayerListStorage();
        when(user.get(PlayerListStorage.class)).thenReturn(players);
        players.addPlayer(UUID.randomUUID(), 11, "Lake");
        final var objective = new ScoreboardObjective("round", ObjectiveSortOrder.Descending);
        final var entry = new ScoreboardEntry(42L, 56, IdentityDefinition_Type.FakePlayer, null, "#2 Race");
        try (var packets = mockStatic(PacketWrapper.class)) {
            final var added = mock(PacketWrapper.class);
            final var removed = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_SCORE, user)).thenReturn(added);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.RESET_SCORE, user)).thenReturn(removed);
            objective.addDisplay(user, Display.SIDEBAR);
            objective.addEntry(user, entry);
            assertTrue(objective.sidebarRows().isEmpty());
            verifyNoInteractions(added, removed);

            entry.updatePlayerMapping(11L);
            objective.refreshEntries(user, List.of(entry));
            verify(added).write(Types.OPTIONAL_TAG, TextUtil.stringToNbt("Lake"));
            verify(added).write(Types.VAR_INT, 56);
            assertEquals("Lake", objective.sidebarRows().getFirst().name());

            entry.updatePlayerMapping(null);
            objective.refreshEntries(user, List.of(entry));
            verify(removed).write(Types.STRING, "row:42");
            verify(added, never()).write(Types.OPTIONAL_TAG, TextUtil.stringToNbt("#2 Race"));
            assertTrue(objective.sidebarRows().isEmpty());
        }
    }

    @Test
    void listScoresFollowTheJavaProfileWhileSidebarLabelsKeepTheBedrockName() {
        final var user = mock(UserConnection.class);
        final var players = new PlayerListStorage();
        when(user.get(PlayerListStorage.class)).thenReturn(players);
        final UUID first = UUID.randomUUID();
        final UUID second = UUID.randomUUID();
        players.addPlayer(first, 11, "Alex");
        final var objective = new ScoreboardObjective("points", ObjectiveSortOrder.Descending);
        try (var packets = mockStatic(PacketWrapper.class)) {
            final var added = mock(PacketWrapper.class);
            final var sidebar = mock(PacketWrapper.class);
            final var rebound = mock(PacketWrapper.class);
            final var removed = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_SCORE, user)).thenReturn(added, sidebar, rebound);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.RESET_SCORE, user)).thenReturn(removed);

            objective.addDisplay(user, Display.PLAYERS);
            objective.addEntry(user, new ScoreboardEntry(7L, 37, IdentityDefinition_Type.Player, 11L, null));
            verify(added).write(Types.STRING, StringUtil.encodeUuid(first));
            verify(added).write(Types.STRING, "p:points");
            verify(added).write(Types.VAR_INT, 37);

            // A later ascending sidebar must not add another team prefix or restyle the list.
            objective.setPresentation(user, ObjectiveSortOrder.Ascending, true);
            objective.addDisplay(user, Display.SIDEBAR);
            verify(sidebar).write(Types.STRING, "row:7");
            verify(sidebar).write(Types.STRING, "s:points");
            verify(sidebar).write(Types.VAR_INT, -38);
            verify(sidebar).write(Types.OPTIONAL_TAG, TextUtil.stringToNbt("Alex"));
            verifyNoInteractions(rebound);
            assertEquals("Alex", objective.sidebarRows().getFirst().name());

            // A replacement profile can have the same visible name and actor ID.
            players.removePlayer(first);
            players.addPlayer(second, 11, "Alex");
            assertTrue(objective.refreshPlayers(user, Set.of(11L)));
            verify(removed).write(Types.STRING, StringUtil.encodeUuid(first));
            verify(rebound).write(Types.STRING, StringUtil.encodeUuid(second));
            objective.removeEntry(user, 7L);
            verify(removed).write(Types.STRING, StringUtil.encodeUuid(second));
            verify(removed).write(Types.STRING, "row:7");
        }
    }

    @Test
    void minimumScoreRanksFirstWhenAscendingAndKeepsItsDisplayedValue() {
        final var objective = new ScoreboardObjective("points", ObjectiveSortOrder.Ascending);
        objective.setPresentation(null, ObjectiveSortOrder.Ascending, true);
        final var packet = mock(PacketWrapper.class);
        final var entry = new ScoreboardEntry(8L, Integer.MIN_VALUE, IdentityDefinition_Type.FakePlayer, null, "low");
        entry.updateJavaName(null);
        objective.writeJavaScore(packet, entry);
        verify(packet).write(Types.VAR_INT, Integer.MAX_VALUE);
        verify(packet).write(Types.TAG, TextUtil.stringToNbt("§c-2147483648"));
    }

    @Test
    void changingDirectionResendsExistingScoresWithoutAnotherBedrockScoreUpdate() {
        final var objective = new ScoreboardObjective("points", ObjectiveSortOrder.Descending);
        final var entry = new ScoreboardEntry(7L, 42, IdentityDefinition_Type.FakePlayer, null, "red");
        final var user = mock(UserConnection.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            final var added = mock(PacketWrapper.class);
            final var ascending = mock(PacketWrapper.class);
            final var descending = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_SCORE, user)).thenReturn(added, ascending, descending);
            objective.addDisplay(user, Display.SIDEBAR);
            objective.addEntry(user, entry);
            objective.setPresentation(user, ObjectiveSortOrder.Ascending, true);
            objective.setPresentation(user, ObjectiveSortOrder.Descending, true);
            verify(ascending).write(Types.VAR_INT, -43);
            verify(ascending).write(Types.TAG, TextUtil.stringToNbt("§c42"));
            verify(descending).write(Types.VAR_INT, 42);
            verify(descending).write(Types.BOOLEAN, false);
        }
    }

    @Test
    void translatesExtendedColorsWithoutChangingScoreIdentityOrOrdering() throws Exception {
        final String rawName = "§pGold §qGreen §fName";
        final var entry = new ScoreboardEntry(9L, 17, IdentityDefinition_Type.FakePlayer, null, rawName);
        entry.updateJavaName(null);
        for (final var order : new ObjectiveSortOrder[]{ObjectiveSortOrder.Ascending, ObjectiveSortOrder.Descending}) {
            final var objective = new ScoreboardObjective("ranking", order);
            final var packet = new PacketWrapperImpl(ClientboundPackets26_4.SET_SCORE, null, null);
            objective.writeJavaScore(packet, entry);
            final var buffer = Unpooled.buffer();
            try {
                packet.writeToBuffer(buffer);
                assertEquals(ClientboundPackets26_4.SET_SCORE.getId(), Types.VAR_INT.read(buffer));
                assertEquals("row:9", Types.STRING.read(buffer));
                assertEquals("s:ranking", Types.STRING.read(buffer));
                assertEquals(order == ObjectiveSortOrder.Ascending ? -18 : 17, Types.VAR_INT.read(buffer));
                assertEquals(TextUtil.stringToNbt(rawName), Types.OPTIONAL_TAG.read(buffer));
                assertFalse(Types.BOOLEAN.read(buffer));
                assertEquals(0, buffer.readableBytes());
                assertEquals(rawName, entry.javaName());
                assertEquals(17, entry.score());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void shownAscendingScoresDisplayTheirRealValue() throws Exception {
        // Java sorts ascending objectives by the negated score, so a visible sidebar shows the Bedrock value explicitly.
        final var entry = new ScoreboardEntry(10L, 15, IdentityDefinition_Type.FakePlayer, null, "Players: 3349");
        entry.updateJavaName(null);
        final var objective = new ScoreboardObjective("sidebar", ObjectiveSortOrder.Ascending);
        objective.setPresentation(null, ObjectiveSortOrder.Ascending, true);
        final var packet = new PacketWrapperImpl(ClientboundPackets26_4.SET_SCORE, null, null);
        objective.writeJavaScore(packet, entry);
        final var buffer = Unpooled.buffer();
        try {
            packet.writeToBuffer(buffer);
            Types.VAR_INT.read(buffer);
            Types.STRING.read(buffer);
            Types.STRING.read(buffer);
            assertEquals(-16, Types.VAR_INT.read(buffer));
            Types.OPTIONAL_TAG.read(buffer);
            assertTrue(Types.BOOLEAN.read(buffer));
            assertEquals(2, Types.VAR_INT.read(buffer));
            assertEquals(TextUtil.stringToNbt("§c15"), Types.TAG.read(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void sidebarPaletteDoesNotChangeTheOwnerOrScore() throws Exception {
        final var objective = new ScoreboardObjective("ui", ObjectiveSortOrder.Descending);
        objective.setFormattingColors(null, Map.of('9', 0x3AA9FF));
        final var entry = new ScoreboardEntry(11L, 5, IdentityDefinition_Type.FakePlayer, null, "§9Player");
        entry.updateJavaName(null);
        final var packet = new PacketWrapperImpl(ClientboundPackets26_4.SET_SCORE, null, null);
        objective.writeJavaScore(packet, entry);
        assertEquals("row:11", packet.get(Types.STRING, 0));
        assertEquals(5, packet.get(Types.VAR_INT, 0));
        assertEquals(TextUtil.stringToNbt("§9Player", Map.of('9', 0x3AA9FF)), packet.get(Types.OPTIONAL_TAG, 0));
        objective.setFormattingColors(null, Map.of());
        final var ordinary = new PacketWrapperImpl(ClientboundPackets26_4.SET_SCORE, null, null);
        objective.writeJavaScore(ordinary, entry);
        assertEquals(TextUtil.stringToNbt("§9Player"), ordinary.get(Types.OPTIONAL_TAG, 0));
        assertEquals(packet.get(Types.STRING, 0), ordinary.get(Types.STRING, 0));
    }

}
