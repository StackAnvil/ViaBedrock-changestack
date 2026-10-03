package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldClockTrackerTest {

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
            assertEquals(List.of(new WorldClockTracker.ClockUpdate("minecraft:overworld", 96_000L, false)),
                tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, sync, null), 7_000));
            assertTrue(tracker.updateLegacyDayCycle(201L, true).isEmpty());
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
            tracker.updateLegacyDayCycle(120L, false).orElseThrow());
        assertTrue(tracker.updateLegacyDayCycle(10_000L, false).isEmpty());
        assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 48_021L, false),
            tracker.updateLegacyDayCycle(20_000L, true).orElseThrow());
        assertEquals(new WorldClockTracker.ClockUpdate("minecraft:overworld", 48_052L, true),
            tracker.updateLegacyDayCycle(20_031L, false).orElseThrow());
    }

    @Test
    void appliesNewServerTimeWhilePausedAndKeepsUnrelatedExplicitClocksIndependent() throws Exception {
        final WorldClockTracker tracker = new WorldClockTracker();
        tracker.setLegacyTime(100L, 12_445L, true);
        assertEquals(12_445L, tracker.updateLegacyDayCycle(100L, false).orElseThrow().time());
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
                tracker.updateLegacyDayCycle(25_000L, true).orElseThrow());
            assertEquals(-5_960L, tracker.updateLegacyDayCycle(25_040L, false).orElseThrow().time());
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
            assertTrue(tracker.updateLegacyDayCycle(200L, false).isEmpty());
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
                    new WorldClockTracker.ClockUpdate("minecraft:overworld", 1_000, false)),
                    tracker.readUpdates(new PacketWrapperImpl(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS, sync, null)));
            assertEquals(0, sync.readableBytes());
            assertTrue(tracker.updateLegacyDayCycle(300L, true).isEmpty());
        } finally {
            sync.release();
        }
    }

}
