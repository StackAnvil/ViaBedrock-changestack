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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.particles.ParticleCollision;

import com.viaversion.viafabricplus.bedrock.block.BedrockCustomBlocks;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Collision boxes for particle sweeps during one frame. A cell holds what {@code level.getBlockCollisions(null, cell)}
 * returns, in the same order. That query walks the 5 by 5 by 5 blocks around the cell, and a particle sweep asks for up
 * to 27 cells. Only a block whose collision can leave its own block reaches another cell, and Java marks those states
 * with hasLargeCollisionShape, which includes every dynamic shape. So a cell reads only its own block unless a nearby
 * section holds such a state, and a full walk computes shapes only for those blocks.
 */
final class BedrockParticleTerrain implements BedrockParticleCollision.Terrain {

    private static final int MAX_CELLS = 4096;
    private static final byte LARGE = 1;
    private static final byte PISTON = 2;
    private static final byte LARGE_CUSTOM = 4;
    // State flags outlive a frame while the custom block snapshot stays the same. Each frame builds a new terrain, and
    // resolving every palette state through the custom block hooks again took about 1% of render time.
    private static WeakReference<Object> flagsGeneration = new WeakReference<>(null);
    private static Reference2ByteOpenHashMap<BlockState> sharedFlags;

    private final Level level;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final Long2ObjectOpenHashMap<List<ParticleCollision.Box>> cells = new Long2ObjectOpenHashMap<>();
    private final Long2BooleanOpenHashMap sections = new Long2BooleanOpenHashMap();
    private final Reference2ByteOpenHashMap<BlockState> flags;
    // A custom block with large collision also joins edge and corner cells, as MixinCustomBlockCollisions does.
    private final Predicate<BlockState> extendedCollisions;
    private final boolean extendedCollision;
    private BlockGetter chunk;
    private long chunkKey = Long.MIN_VALUE;

    BedrockParticleTerrain(final Level level) {
        this.level = level;
        final Object generation = BedrockCustomBlocks.generation();
        if (sharedFlags == null || flagsGeneration.get() != generation) {
            sharedFlags = new Reference2ByteOpenHashMap<>();
            sharedFlags.defaultReturnValue((byte) -1);
            flagsGeneration = new WeakReference<>(generation);
        }
        this.flags = sharedFlags;
        this.extendedCollisions = BedrockCustomBlocks.extendedCollisions();
        this.extendedCollision = this.extendedCollisions != null;
    }

    @Override
    public List<ParticleCollision.Box> boxes(final int x, final int y, final int z) {
        final long key = BlockPos.asLong(x, y, z);
        final var cached = this.cells.get(key);
        if (cached != null) {
            return cached;
        }
        final List<ParticleCollision.Box> boxes = new ArrayList<>();
        if (!this.largeNearby(x, y, z)) {
            final BlockState state = this.state(x, y, z);
            if (state != null) {
                this.add(boxes, state, x, y, z, x, y, z);
            }
        } else {
            // Cursor3D order: x changes fastest, then y, then z.
            for (int blockZ = z - 2; blockZ <= z + 2; blockZ++) {
                for (int blockY = y - 2; blockY <= y + 2; blockY++) {
                    for (int blockX = x - 2; blockX <= x + 2; blockX++) {
                        final int type = (Math.abs(blockX - x) == 2 ? 1 : 0) + (Math.abs(blockY - y) == 2 ? 1 : 0) + (Math.abs(blockZ - z) == 2 ? 1 : 0);
                        if (type == 3 && !this.extendedCollision) {
                            continue;
                        }
                        final BlockState state = this.state(blockX, blockY, blockZ);
                        if (state == null) {
                            continue;
                        }
                        final byte flags = this.flags(state);
                        if (type != 0 && (flags & LARGE_CUSTOM) == 0) {
                            if (type == 3) {
                                continue;
                            }
                            if (type == 1 && (flags & LARGE) == 0) {
                                continue;
                            }
                            if (type == 2 && (flags & PISTON) == 0) {
                                continue;
                            }
                        }
                        // Another block's collision reaches this cell only when it can leave its own block.
                        if ((flags & (LARGE | LARGE_CUSTOM)) == 0 && (blockX != x || blockY != y || blockZ != z)) {
                            continue;
                        }
                        this.add(boxes, state, blockX, blockY, blockZ, x, y, z);
                    }
                }
            }
        }
        final var result = List.copyOf(boxes);
        if (this.cells.size() < MAX_CELLS) {
            this.cells.put(key, result);
        }
        return result;
    }

    /** Adds a block's collision boxes when they overlap the cell, as BlockCollisions does. */
    private void add(final List<ParticleCollision.Box> boxes, final BlockState state,
                     final int blockX, final int blockY, final int blockZ, final int x, final int y, final int z) {
        final VoxelShape shape = CollisionContext.empty().getCollisionShape(state, this.level, this.cursor.set(blockX, blockY, blockZ));
        if (shape == Shapes.block()) {
            if (blockX == x && blockY == y && blockZ == z) {
                boxes.add(new ParticleCollision.Box(x, y, z, x + 1, y + 1, z + 1));
            }
            return;
        }
        final VoxelShape moved = shape.move(blockX, blockY, blockZ);
        if (moved.isEmpty() || !Shapes.joinIsNotEmpty(moved, Shapes.create(new AABB(x, y, z, x + 1D, y + 1D, z + 1D)), BooleanOp.AND)) {
            return;
        }
        for (final AABB box : moved.toAabbs()) {
            boxes.add(new ParticleCollision.Box((float) box.minX, (float) box.minY, (float) box.minZ,
                    (float) box.maxX, (float) box.maxY, (float) box.maxZ));
        }
    }

    /** Whether any section the cell's 5 by 5 by 5 walk touches may hold a block that leaves its own block. */
    private boolean largeNearby(final int x, final int y, final int z) {
        for (int sectionX = (x - 2) >> 4; sectionX <= (x + 2) >> 4; sectionX++) {
            for (int sectionZ = (z - 2) >> 4; sectionZ <= (z + 2) >> 4; sectionZ++) {
                for (int sectionY = (y - 2) >> 4; sectionY <= (y + 2) >> 4; sectionY++) {
                    final long key = SectionPos.asLong(sectionX, sectionY, sectionZ);
                    final boolean large;
                    if (this.sections.containsKey(key)) {
                        large = this.sections.get(key);
                    } else {
                        large = this.sectionMayHoldLarge(sectionX, sectionY, sectionZ);
                        this.sections.put(key, large);
                    }
                    if (large) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean sectionMayHoldLarge(final int sectionX, final int sectionY, final int sectionZ) {
        final BlockGetter getter = this.chunk(sectionX, sectionZ);
        if (getter == null) {
            return false;
        }
        // Unknown chunk types take the full walk.
        if (!(getter instanceof ChunkAccess chunkAccess)) {
            return true;
        }
        final int index = chunkAccess.getSectionIndexFromSectionY(sectionY);
        if (index < 0 || index >= chunkAccess.getSectionsCount()) {
            return false;
        }
        final var section = chunkAccess.getSection(index);
        // The palette can still list states that are gone, which only costs a full walk.
        return !section.hasOnlyAir() && section.maybeHas(state -> (this.flags(state) & (LARGE | LARGE_CUSTOM)) != 0);
    }

    private BlockState state(final int x, final int y, final int z) {
        final BlockGetter chunk = this.chunk(x >> 4, z >> 4);
        return chunk == null ? null : chunk.getBlockState(this.cursor.set(x, y, z));
    }

    private BlockGetter chunk(final int chunkX, final int chunkZ) {
        final long key = (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
        if (key != this.chunkKey) {
            this.chunk = this.level.getChunkForCollisions(chunkX, chunkZ);
            this.chunkKey = key;
        }
        return this.chunk;
    }

    /** Collision flags for a state, resolved once per custom block snapshot because custom block hooks look up the session. */
    private byte flags(final BlockState state) {
        byte flags = this.flags.getByte(state);
        if (flags >= 0) {
            return flags;
        }
        flags = (byte) ((state.hasLargeCollisionShape() ? LARGE : 0) | (state.is(Blocks.MOVING_PISTON) ? PISTON : 0));
        if (this.extendedCollision && this.extendedCollisions.test(state)) {
            flags |= LARGE_CUSTOM;
        }
        this.flags.put(state, flags);
        return flags;
    }

}
