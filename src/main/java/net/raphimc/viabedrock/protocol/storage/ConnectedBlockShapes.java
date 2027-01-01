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

import net.pistonmaster.stackanvil.blocks.NeighborShapes;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import net.raphimc.viabedrock.api.model.BlockState;

import java.util.BitSet;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

final class ConnectedBlockShapes {

    private ConnectedBlockShapes() {
    }

    static boolean isConnected(final BlockState state) {
        return NeighborShapes.isConnected(convert(state));
    }

    static boolean connectsHorizontally(final BlockState state) {
        return NeighborShapes.connectsHorizontally(convert(state));
    }

    /** Visits relevant positions as {@code y << 8 | z << 4 | x}, using the palette's own coordinate order. */
    static void forEachCandidate(final DataPalette palette, final IntPredicate connected,
                                 final int minX, final int maxX, final int minZ, final int maxZ,
                                 final IntConsumer update) {
        final BitSet entries = new BitSet(palette.size());
        for (int entry = 0; entry < palette.size(); entry++) {
            if (connected.test(palette.idByIndex(entry))) {
                entries.set(entry);
            }
        }
        if (entries.isEmpty()) {
            return;
        }
        // Shape updates may append palette entries. Existing positions keep their original
        // indices, so the predicate only needs to run for the entries present before this pass.
        for (int y = 0; y < 16; y++) {
            for (int z = minZ; z < maxZ; z++) {
                for (int x = minX; x < maxX; x++) {
                    if (entries.get(palette.paletteIndexAt(palette.index(x, y, z)))) {
                        update.accept((y << 8) | (z << 4) | x);
                    }
                }
            }
        }
    }

    static BlockState shape(final BlockPosition position, final BlockState state,
                            final Function<BlockPosition, BlockState> blockAt, final Predicate<BlockState> fullBlock) {
        final NeighborShapes.BlockState original = convert(state);
        final NeighborShapes.BlockState result = NeighborShapes.shape(new NeighborShapes.BlockPosition(position.x(), position.y(), position.z()),
                original, pos -> convert(blockAt.apply(new BlockPosition(pos.x(), pos.y(), pos.z()))),
                adjacent -> fullBlock.test(new BlockState(adjacent.namespace(), adjacent.identifier(), adjacent.properties())));
        return result == original ? state : new BlockState(result.namespace(), result.identifier(), result.properties());
    }

    private static NeighborShapes.BlockState convert(final BlockState state) {
        return state == null ? null : new NeighborShapes.BlockState(state.namespace(), state.identifier(), state.properties());
    }

    static boolean isFence(final BlockState state) {
        return NeighborShapes.isFence(convert(state));
    }

    static boolean isStairs(final BlockState state) {
        return NeighborShapes.isStairs(convert(state));
    }

}
