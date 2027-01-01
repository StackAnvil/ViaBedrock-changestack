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

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.raphimc.viabedrock.api.model.ChunkColumnState;

import java.lang.ref.WeakReference;

/** Native HasTeleportedFlagComponent filters travel until the physical tick completes. */
public final class BedrockTeleportTravel {

    private static final LongSet BEDROCK_COLUMNS = new LongOpenHashSet();
    private static WeakReference<Level> columnLevel = new WeakReference<>(null);
    private boolean teleported;

    public void markTeleported() {
        this.teleported = true;
    }

    public boolean skipsTravel() {
        return this.teleported;
    }

    /**
     * Native 1.26.60.5 holds the local player, without travel or gravity, while its chunk column is missing. It reports
     * the same position with zero motion until the LevelChunk arrives and then moves on the next tick, before any of the
     * column's subchunks arrive. Java receives the column only after all of them, so the Bedrock column also ends the
     * hold. A replayed frame checks the column again, so a correction received during the wait replays the held frames
     * as normal travel.
     */
    public static boolean waitsForChunk(final Entity player) {
        final int chunkX = SectionPos.blockToSectionCoord(player.getBlockX());
        final int chunkZ = SectionPos.blockToSectionCoord(player.getBlockZ());
        return !player.level().getChunkSource().hasChunk(chunkX, chunkZ) && !hasBedrockColumn(player.level(), chunkX, chunkZ);
    }

    /** Whether ViaBedrock loaded this Bedrock column in the given level, whether or not Java has it yet. */
    public static boolean hasBedrockColumn(final Level level, final int chunkX, final int chunkZ) {
        return columnLevel.get() == level && BEDROCK_COLUMNS.contains(ChunkPos.pack(chunkX, chunkZ));
    }

    /** Columns belong to the level that was current when they arrived; a new level starts with none. */
    public static void acceptColumn(final Level level, final ChunkColumnState state) {
        if (columnLevel.get() != level) {
            clearColumns();
            columnLevel = new WeakReference<>(level);
        }
        if (state.loaded()) {
            BEDROCK_COLUMNS.add(ChunkPos.pack(state.chunkX(), state.chunkZ()));
        } else {
            BEDROCK_COLUMNS.remove(ChunkPos.pack(state.chunkX(), state.chunkZ()));
        }
    }

    public static void clearColumns() {
        BEDROCK_COLUMNS.clear();
        columnLevel = new WeakReference<>(null);
    }

    public void runTick(final Runnable tick) {
        try {
            tick.run();
        } finally {
            this.teleported = false;
        }
    }

    public void capture(final PhysicalState.Builder state) {
        state.capture(Field.TELEPORTED, this.teleported, value -> this.teleported = value);
    }

    private enum Field {

        TELEPORTED

    }

}
