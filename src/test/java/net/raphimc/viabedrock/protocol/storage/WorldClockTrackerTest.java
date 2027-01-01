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
package net.raphimc.viabedrock.protocol.storage;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestion;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorldClockTrackerTest {

    @Test
    void commandSuggestionsFollowRegistryAndMarkerChangesWithoutMovingTheClock() throws Exception {
        final var tracker = new WorldClockTracker();
        final var user = mock(UserConnection.class);
        when(user.get(WorldClockTracker.class)).thenReturn(tracker);
        final var dispatcher = new CommandDispatcher<UserConnection>();
        dispatcher.register(LiteralArgumentBuilder.<UserConnection>literal("set").then(CommandsStorage.timeMarker("marker")));
        final ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeByte(1).writeByte(1).writeByte(7);
            BedrockTypes.STRING.write(bytes, "minecraft:overworld");
            BedrockTypes.VAR_INT.write(bytes, 6000);
            bytes.writeBoolean(false).writeByte(1);
            marker(bytes, 3, "minecraft:noon", true);
            update(tracker, bytes);
            assertEquals(List.of("minecraft:noon"), suggestions(dispatcher, user, "set noon"));
            bytes.writeByte(2).writeByte(7).writeByte(2);
            marker(bytes, 4, "custom:dusk", false);
            marker(bytes, 5, "minecraft:day", true);
            update(tracker, bytes);
            assertEquals(List.of("minecraft:day", "minecraft:noon"), suggestions(dispatcher, user, "set mine"));
            bytes.writeByte(3).writeByte(7).writeByte(1).writeByte(3);
            update(tracker, bytes);
            assertEquals(List.of("custom:dusk", "minecraft:day"), suggestions(dispatcher, user, "set "));
            assertEquals(6020L, tracker.currentClocks(20).get(0).time());
            bytes.writeByte(1).writeByte(0);
            update(tracker, bytes);
            assertTrue(suggestions(dispatcher, user, "set ").isEmpty());
        } finally {
            bytes.release();
        }
    }

    @Test
    void malformedUpdatesCannotReplaceTheLastCompleteClock() throws Exception {
        final var tracker = new WorldClockTracker();
        final ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeByte(1).writeByte(1).writeByte(7);
            BedrockTypes.STRING.write(bytes, "minecraft:overworld");
            BedrockTypes.VAR_INT.write(bytes, 18000);
            bytes.writeBoolean(true).writeByte(0);
            update(tracker, bytes);
            bytes.writeByte(1).writeByte(1).writeByte(7);
            BedrockTypes.STRING.write(bytes, "x".repeat(129));
            bytes.writeByte(0).writeBoolean(false).writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> update(tracker, bytes));
            assertEquals(18000L, tracker.currentClocks(20).get(0).time());
            bytes.clear().writeByte(0).writeByte(2).writeByte(7).writeByte(0).writeBoolean(false).writeByte(7);
            assertThrows(InformativeException.class, () -> update(tracker, bytes));
            assertEquals(18000L, tracker.currentClocks(20).get(0).time());
        } finally {
            bytes.release();
        }
    }

    private static void marker(final ByteBuf bytes, final int id, final String name, final boolean periodic) {
        bytes.writeByte(id);
        BedrockTypes.STRING.write(bytes, name);
        BedrockTypes.VAR_INT.write(bytes, 6000);
        bytes.writeBoolean(periodic);
        if (periodic) {
            bytes.writeIntLE(24000);
        }
    }

    private static void update(final WorldClockTracker tracker, final ByteBuf bytes) throws Exception {
        tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, bytes, mock(UserConnection.class, RETURNS_DEEP_STUBS)));
        assertEquals(0, bytes.readableBytes());
        bytes.clear();
    }

    private static List<String> suggestions(final CommandDispatcher<UserConnection> dispatcher, final UserConnection user, final String input) {
        return dispatcher.getCompletionSuggestions(dispatcher.parse(input, user)).join().getList().stream().map(Suggestion::getText).toList();
    }

    @Test
    void daylightRuleFreezesExplicitOverworldAcrossSyncsAndResumesWithoutPausedElapsedTicks() throws Exception {
        final var tracker = new WorldClockTracker();
        final ByteBuf payload = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(payload, 1);
            BedrockTypes.UNSIGNED_VAR_INT.write(payload, 2);
            for (int i = 0; i < 2; i++) {
                BedrockTypes.UNSIGNED_VAR_LONG.write(payload, 42L + i);
                BedrockTypes.STRING.write(payload, i == 0 ? "minecraft:overworld" : "test:season");
                BedrockTypes.VAR_INT.write(payload, i == 0 ? 13_000 : 6_000);
                Types.BOOLEAN.write(payload, false);
                BedrockTypes.UNSIGNED_VAR_INT.write(payload, 0);
            }
            tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, payload, null), 100);
            assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 13_000L, true),
                tracker.updateDayCycle(0L, 100, false).orElseThrow());
            assertEquals(List.of(new WorldClockTracker.ClockUpdate("minecraft:overworld", 13_000L, true),
                new WorldClockTracker.ClockUpdate("test:season", 6_400L, false)), tracker.currentClocks(500));

            payload.clear();
            BedrockTypes.UNSIGNED_VAR_INT.write(payload, 0);
            BedrockTypes.UNSIGNED_VAR_INT.write(payload, 1);
            BedrockTypes.UNSIGNED_VAR_LONG.write(payload, 42L);
            BedrockTypes.VAR_INT.write(payload, 13_000);
            Types.BOOLEAN.write(payload, false);
            assertEquals(List.of(new WorldClockTracker.ClockUpdate("minecraft:overworld", 13_000L, true)),
                tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, payload, null), 500));
            assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 13_000L, false),
                tracker.updateDayCycle(0L, 700, true).orElseThrow());
            assertEquals(13_010L, tracker.currentClocks(710).getFirst().time());

            payload.clear();
            BedrockTypes.UNSIGNED_VAR_INT.write(payload, 0);
            BedrockTypes.UNSIGNED_VAR_INT.write(payload, 1);
            BedrockTypes.UNSIGNED_VAR_LONG.write(payload, 42L);
            BedrockTypes.VAR_INT.write(payload, 13_100);
            Types.BOOLEAN.write(payload, true);
            tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, payload, null), 710);
            tracker.updateDayCycle(0L, 720, false);
            assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 13_100L, true),
                tracker.updateDayCycle(0L, 730, true).orElseThrow());
            assertEquals(13_100L, tracker.currentClocks(740).getFirst().time());
        } finally {
            payload.release();
        }
    }

    @Test
    void retainsLatestExplicitStateAcrossJoinAndAdvancesOnlyRunningClocks() throws Exception {
        final WorldClockTracker tracker = new WorldClockTracker();
        final ByteBuf initialization = Unpooled.buffer();
        final ByteBuf sync = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 1);
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 2);
            for (int i = 0; i < 2; i++) {
                BedrockTypes.UNSIGNED_VAR_LONG.write(initialization, 42L + i);
                BedrockTypes.STRING.write(initialization, i == 0 ? "minecraft:overworld" : "minecraft:the_end");
                BedrockTypes.VAR_INT.write(initialization, 48_000 + i);
                Types.BOOLEAN.write(initialization, i == 1);
                BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 0);
            }
            tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, initialization, null), 20);
            assertEquals(List.of(new WorldClockTracker.ClockUpdate("minecraft:overworld", 48_050L, false),
                new WorldClockTracker.ClockUpdate("minecraft:the_end", 48_001L, true)), tracker.currentClocks(70));
            BedrockTypes.UNSIGNED_VAR_INT.write(sync, 0);
            BedrockTypes.UNSIGNED_VAR_INT.write(sync, 1);
            BedrockTypes.UNSIGNED_VAR_LONG.write(sync, 42L);
            BedrockTypes.VAR_INT.write(sync, 72_000);
            Types.BOOLEAN.write(sync, true);
            tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, sync, null), 70);
            assertEquals(72_000L, tracker.currentClocks(7_000).get(0).time());
            tracker.setLegacyTime(200L, 1_000L, false);
            assertEquals(List.of(new WorldClockTracker.ClockUpdate("minecraft:the_end", 48_001L, true)), tracker.currentClocks(7_000));
            sync.clear();
            BedrockTypes.UNSIGNED_VAR_INT.write(sync, 0);
            BedrockTypes.UNSIGNED_VAR_INT.write(sync, 1);
            BedrockTypes.UNSIGNED_VAR_LONG.write(sync, 42L);
            BedrockTypes.VAR_INT.write(sync, 96_000);
            Types.BOOLEAN.write(sync, false);
            assertEquals(List.of(new WorldClockTracker.ClockUpdate("minecraft:overworld", 96_000L, true)),
                tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, sync, null), 7_000));
            assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 96_000L, false),
                tracker.updateDayCycle(201L, 7_000, true).orElseThrow());
            assertTrue(tracker.currentClocks(7_010).contains(new WorldClockTracker.ClockUpdate("minecraft:overworld", 96_010L, false)));
        } finally {
            initialization.release();
            sync.release();
        }
    }

    @Test
    void pausesAndResumesTheCurrentLegacyTimeWithoutResettingDayCounts() {
        final WorldClockTracker tracker = new WorldClockTracker();
        tracker.setLegacyTime(100L, 48_001L, true);
        assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 48_021L, true),
            tracker.updateDayCycle(120L, 0, false).orElseThrow());
        assertTrue(tracker.updateDayCycle(10_000L, 0, false).isEmpty());
        assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 48_021L, false),
            tracker.updateDayCycle(20_000L, 0, true).orElseThrow());
        assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 48_052L, true),
            tracker.updateDayCycle(20_031L, 0, false).orElseThrow());
    }

    @Test
    void appliesNewServerTimeWhilePausedAndKeepsUnrelatedExplicitClocksIndependent() throws Exception {
        final WorldClockTracker tracker = new WorldClockTracker();
        tracker.setLegacyTime(100L, 12_445L, true);
        assertEquals(12_445L, tracker.updateDayCycle(100L, 0, false).orElseThrow().time());
        tracker.setLegacyTime(500L, -6_000L, false);
        final ByteBuf initialization = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 1);
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 1);
            BedrockTypes.UNSIGNED_VAR_LONG.write(initialization, 43L);
            BedrockTypes.STRING.write(initialization, "minecraft:the_end");
            BedrockTypes.VAR_INT.write(initialization, 6_000);
            Types.BOOLEAN.write(initialization, false);
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 0);
            tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, initialization, null));
            assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", -6_000L, false),
                tracker.updateDayCycle(25_000L, 0, true).orElseThrow());
            assertEquals(-5_960L, tracker.updateDayCycle(25_040L, 0, false).orElseThrow().time());
        } finally {
            initialization.release();
        }
    }

    @Test
    void tracksClockIdsAcrossInitializationAndStateUpdates() throws Exception {
        final WorldClockTracker tracker = new WorldClockTracker();
        tracker.setLegacyTime(100L, 12_445L, true);
        final ByteBuf initialization = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 1); // initialize registry
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 2); // clocks
            BedrockTypes.UNSIGNED_VAR_LONG.write(initialization, 42L);
            BedrockTypes.STRING.write(initialization, "minecraft:overworld");
            BedrockTypes.VAR_INT.write(initialization, 18_000);
            Types.BOOLEAN.write(initialization, false);
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 2); // time markers
            BedrockTypes.UNSIGNED_VAR_LONG.write(initialization, 7L);
            BedrockTypes.STRING.write(initialization, "midnight");
            BedrockTypes.VAR_INT.write(initialization, 18_000);
            Types.BOOLEAN.write(initialization, true);
            BedrockTypes.INT_LE.write(initialization, 24_000);
            BedrockTypes.UNSIGNED_VAR_LONG.write(initialization, 8L);
            BedrockTypes.STRING.write(initialization, "one-shot");
            BedrockTypes.VAR_INT.write(initialization, 19_000);
            Types.BOOLEAN.write(initialization, false);
            BedrockTypes.UNSIGNED_VAR_LONG.write(initialization, 43L);
            BedrockTypes.STRING.write(initialization, "minecraft:the_end");
            BedrockTypes.VAR_INT.write(initialization, 6_000);
            Types.BOOLEAN.write(initialization, true);
            BedrockTypes.UNSIGNED_VAR_INT.write(initialization, 0); // time markers

            assertEquals(List.of(
                    new WorldClockTracker.ClockUpdate("minecraft:overworld", 18_000, false),
                    new WorldClockTracker.ClockUpdate("minecraft:the_end", 6_000, true)),
                    tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, initialization, null)));
            assertEquals(0, initialization.readableBytes());
            assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 18_000L, true),
                tracker.updateDayCycle(200L, 0, false).orElseThrow());
        } finally {
            initialization.release();
        }

        final ByteBuf sync = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(sync, 0); // sync state
            BedrockTypes.UNSIGNED_VAR_INT.write(sync, 2); // clocks
            BedrockTypes.UNSIGNED_VAR_LONG.write(sync, 43L);
            BedrockTypes.VAR_INT.write(sync, 6_100);
            Types.BOOLEAN.write(sync, true);
            BedrockTypes.UNSIGNED_VAR_LONG.write(sync, 42L);
            BedrockTypes.VAR_INT.write(sync, 1_000);
            Types.BOOLEAN.write(sync, false);

            assertEquals(List.of(
                    new WorldClockTracker.ClockUpdate("minecraft:the_end", 6_100, true),
                    new WorldClockTracker.ClockUpdate("minecraft:overworld", 1_000, true)),
                    tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, sync, null)));
            assertEquals(0, sync.readableBytes());
            assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 1_000L, false),
                tracker.updateDayCycle(300L, 0, true).orElseThrow());
        } finally {
            sync.release();
        }
    }

}
