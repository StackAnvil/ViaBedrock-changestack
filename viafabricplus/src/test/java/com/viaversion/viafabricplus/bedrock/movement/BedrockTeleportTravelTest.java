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
package com.viaversion.viafabricplus.bedrock.movement;

import net.pistonmaster.stackanvil.movement.PhysicalReplayHistory;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkSource;
import net.raphimc.viabedrock.api.model.ChunkColumnState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class BedrockTeleportTravelTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void heldFramesTravelWhenTheCorrectionReplaysThemAfterTheChunkArrives() {
        final AtomicBoolean loaded = new AtomicBoolean();
        final Entity player = mock(Entity.class);
        final Level level = mock(Level.class);
        final ChunkSource chunks = mock(ChunkSource.class);
        when(player.level()).thenReturn(level);
        when(player.getBlockX()).thenReturn(15000);
        when(player.getBlockZ()).thenReturn(-15001);
        when(level.getChunkSource()).thenReturn(chunks);
        when(chunks.hasChunk(anyInt(), anyInt())).thenAnswer(call -> loaded.get()
                && call.getArgument(0, Integer.class) == 937 && call.getArgument(1, Integer.class) == -938);
        final var f = new Fixture(() -> BedrockTeleportTravel.waitsForChunk(player));
        f.tick(40);
        f.tick(41);
        assertEquals(List.of(true, true), f.observations);
        loaded.set(true);
        assertTrue(f.history.markDirty(40));
        assertTrue(f.history.replay());
        assertEquals(List.of(true, true, false, false), f.observations);
    }

    @AfterEach
    void forgetColumns() {
        BedrockTeleportTravel.clearColumns();
    }

    @Test
    void bedrockColumnEndsTheHoldBeforeJavaReceivesTheChunk() {
        final Entity player = mock(Entity.class);
        final Level level = mock(Level.class);
        final ChunkSource chunks = mock(ChunkSource.class);
        when(player.level()).thenReturn(level);
        when(player.getBlockX()).thenReturn(15000);
        when(player.getBlockZ()).thenReturn(-15001);
        when(level.getChunkSource()).thenReturn(chunks);
        // Java lacks the chunk throughout, as while ViaBedrock waits for the column's requested subchunks.
        when(chunks.hasChunk(anyInt(), anyInt())).thenReturn(false);
        final var f = new Fixture(() -> BedrockTeleportTravel.waitsForChunk(player));
        f.tick(40);
        BedrockTeleportTravel.acceptColumn(level, new ChunkColumnState(938, -938, true));
        f.tick(41);
        // Native resumes in the first frame after the LevelChunk of its own column.
        BedrockTeleportTravel.acceptColumn(level, new ChunkColumnState(937, -938, true));
        f.tick(42);
        assertEquals(List.of(true, true, false), f.observations);
        BedrockTeleportTravel.acceptColumn(level, new ChunkColumnState(937, -938, false));
        f.tick(43);
        BedrockTeleportTravel.acceptColumn(level, new ChunkColumnState(937, -938, true));
        when(player.level()).thenReturn(mock(Level.class, call -> call.getMethod().getName().equals("getChunkSource") ? chunks : null));
        f.tick(44);
        // An unloaded column and a column of the previous level hold the player again.
        assertEquals(List.of(true, true, false, true, true), f.observations);
    }

    @Test
    void replaysTheTeleportFilterWithoutSuppressingLaterOrdinaryFrames() {
        final var f = new Fixture();
        f.travel.markTeleported();
        f.tick(40);
        f.tick(41);
        assertEquals(List.of(true, false), f.observations);
        assertTrue(f.history.markDirty(40));
        assertTrue(f.history.replay());
        assertEquals(List.of(true, false, true, false), f.observations);
        assertFalse(f.travel.skipsTravel());
    }

    @Test
    void retainsTheNewerExternalTeleportWhenAnEarlierFrameIsReplayed() {
        final var f = new Fixture();
        f.tick(40);
        f.travel.markTeleported();
        f.tick(41);
        f.tick(42);
        assertTrue(f.history.markDirty(40));
        assertTrue(f.history.replay());
        assertEquals(List.of(false, true, false, false, true, false), f.observations);
        assertFalse(f.travel.skipsTravel());
    }

    @Test
    void retiresTheMarkerWhenPhysicalExecutionThrows() {
        final var travel = new BedrockTeleportTravel();
        final var failure = new IllegalStateException();
        travel.markTeleported();
        assertSame(failure, assertThrows(IllegalStateException.class, () -> travel.runTick(() -> {
            assertTrue(travel.skipsTravel());
            throw failure;
        })));
        assertFalse(travel.skipsTravel());
    }

    private static final class Fixture {
        private final BedrockTeleportTravel travel = new BedrockTeleportTravel();
        private final BooleanSupplier observed;
        private final List<Boolean> observations = new ArrayList<>();
        private final PhysicalReplayHistory<PhysicalState> history = new PhysicalReplayHistory<>(4,
                this::capture, _ -> this.capture(), PhysicalState::restore,
                (previous, next) -> next.changesSince(previous)::apply, _ -> true, _ -> {
                }, _ -> {
                });

        private Fixture() {
            this.observed = this.travel::skipsTravel;
        }

        private Fixture(final BooleanSupplier observed) {
            this.observed = observed;
        }

        private PhysicalState capture() {
            final var state = PhysicalState.builder(this.travel);
            this.travel.capture(state);
            return state.build();
        }

        private void tick(final long frame) {
            this.history.begin(frame);
            final Runnable step = () -> this.travel.runTick(() -> this.observations.add(this.observed.getAsBoolean()));
            this.history.record(step);
            step.run();
            this.history.complete(frame);
        }
    }

}
