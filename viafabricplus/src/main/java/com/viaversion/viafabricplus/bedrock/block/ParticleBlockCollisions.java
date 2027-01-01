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
package com.viaversion.viafabricplus.bedrock.block;

import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Block collisions for Java particle movement during one particle tick. BlockCollisions walks one block past the swept
 * box on every side and reads every cell of that layer, but it keeps a face cell only for a state with
 * hasLargeCollisionShape, an edge cell only for a moving piston, and no corner cell, unless a custom block's collision
 * leaves its block, which joins any outer cell. The custom block hooks resolve the session for each of those states. This walks the same cells in the same order and returns the same
 * shapes, but it reads an outer cell only where that cell holds such a state, and an inner cell only where it holds a
 * block other than air, whose collision shape is always empty. Rising smoke sweeps mostly air, so most inner cells are
 * never read. A section that holds blocks is scanned into bit sets, which the section keeps until one of its blocks
 * changes, it reads chunk data, or the custom block snapshot that decides the custom flags changes. An empty section
 * needs no scan.
 */
public final class ParticleBlockCollisions {

    private static final byte LARGE = 1;
    private static final byte PISTON = 2;
    private static final byte LARGE_CUSTOM = 4;
    /** A section that holds only air. */
    private static final long[] NONE = new long[0];
    /** In a scanned section, the bits of cells with large states come first and the bits of cells other than air follow. */
    private static final int SOLID = 64;
    @Nullable
    private static ParticleBlockCollisions current;

    private final Level level;
    // Whether any custom block's collision leaves its block, so that MixinCustomBlockCollisions applies.
    @Nullable
    private final Predicate<BlockState> extendedCollisions = BedrockCustomBlocks.extendedCollisions();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final Object generation = BedrockCustomBlocks.generation();
    private final Reference2ByteOpenHashMap<BlockState> flags = new Reference2ByteOpenHashMap<>();
    @Nullable
    private BlockGetter chunk;
    private long chunkKey = Long.MIN_VALUE;
    @Nullable
    private BlockGetter sectionChunk;
    private int sectionY;
    private long @Nullable [] sectionCells;

    private ParticleBlockCollisions(final Level level) {
        this.level = level;
        this.flags.defaultReturnValue((byte) -1);
    }

    /** Opens the scope for one particle tick on the render thread. */
    public static void begin(final @Nullable Level level) {
        current = level == null ? null : new ParticleBlockCollisions(level);
    }

    public static void end() {
        current = null;
    }

    /** The block collisions of {@code box}, or null when BlockCollisions has to walk it. */
    @Nullable
    public static List<VoxelShape> collect(final Level level, final CollisionContext context, final AABB box) {
        final ParticleBlockCollisions scope = current;
        return scope != null && scope.level == level ? scope.walk(context, box) : null;
    }

    @Nullable
    private List<VoxelShape> walk(final CollisionContext context, final AABB box) {
        final int x0 = Mth.floor(box.minX - 1.0E-7) - 1;
        final int x1 = Mth.floor(box.maxX + 1.0E-7) + 1;
        final int y0 = Mth.floor(box.minY - 1.0E-7) - 1;
        final int y1 = Mth.floor(box.maxY + 1.0E-7) + 1;
        final int z0 = Mth.floor(box.minZ - 1.0E-7) - 1;
        final int z1 = Mth.floor(box.maxZ + 1.0E-7) + 1;
        List<VoxelShape> shapes = List.of();
        VoxelShape swept = null;
        // Cursor3D order: x changes fastest, then y, then z.
        for (int z = z0; z <= z1; z++) {
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    final int type = (x == x0 || x == x1 ? 1 : 0) + (y == y0 || y == y1 ? 1 : 0) + (z == z0 || z == z1 ? 1 : 0);
                    if (type == 3 && this.extendedCollisions == null) {
                        continue;
                    }
                    final BlockGetter chunk = this.chunk(x >> 4, z >> 4);
                    if (chunk == null) {
                        continue;
                    }
                    final long[] cells = this.section(chunk, y);
                    if (cells == null) {
                        if (type != 0) {
                            return null;
                        }
                    } else {
                        final int index = (y & 15) << 8 | (z & 15) << 4 | (x & 15);
                        if (cells == NONE || (cells[(type == 0 ? SOLID : 0) + (index >> 6)] & 1L << index) == 0) {
                            continue;
                        }
                    }
                    final BlockState state = chunk.getBlockState(this.pos.set(x, y, z));
                    if (type != 0) {
                        final byte flags = this.flags(state);
                        // A custom block whose collision leaves its block joins every outer cell, as MixinCustomBlockCollisions does.
                        if ((flags & LARGE_CUSTOM) == 0 && (type == 3 || type == 1 && (flags & LARGE) == 0 || type == 2 && (flags & PISTON) == 0)) {
                            continue;
                        }
                    }
                    final VoxelShape shape = context.getCollisionShape(state, this.level, this.pos);
                    final VoxelShape moved;
                    if (shape == Shapes.block()) {
                        if (!box.intersects(x, y, z, x + 1D, y + 1D, z + 1D)) {
                            continue;
                        }
                        moved = shape.move(this.pos);
                    } else {
                        moved = shape.move(this.pos);
                        if (moved.isEmpty()) {
                            continue;
                        }
                        if (swept == null) {
                            swept = Shapes.create(box);
                        }
                        if (!Shapes.joinIsNotEmpty(moved, swept, BooleanOp.AND)) {
                            continue;
                        }
                    }
                    if (shapes.isEmpty()) {
                        shapes = new ArrayList<>(2);
                    }
                    shapes.add(moved);
                }
            }
        }
        return shapes;
    }

    /**
     * The positions in a section whose state has a large shape or is a moving piston, followed by those whose state is
     * not air, or null for an unknown chunk.
     */
    private long @Nullable [] section(final BlockGetter getter, final int y) {
        // A walk visits each section for many cells in a row.
        if (getter == this.sectionChunk && y >> 4 == this.sectionY) {
            return this.sectionCells;
        }
        this.sectionCells = this.lookup(getter, y);
        this.sectionChunk = getter;
        this.sectionY = y >> 4;
        return this.sectionCells;
    }

    private long @Nullable [] lookup(final BlockGetter getter, final int y) {
        // Unknown chunk types take the full walk.
        if (!(getter instanceof ChunkAccess chunkAccess)) {
            return null;
        }
        final int index = chunkAccess.getSectionIndexFromSectionY(y >> 4);
        if (index < 0 || index >= chunkAccess.getSectionsCount()) {
            return NONE;
        }
        final LevelChunkSection section = chunkAccess.getSection(index);
        if (!(section instanceof Cache cache)) {
            return this.scan(section);
        }
        final Cached cached = cache.viaFabricPlusBedrock$largeCollisions();
        if (cached != null && cached.generation() == this.generation) {
            return cached.positions();
        }
        final long[] positions = this.scan(section);
        cache.viaFabricPlusBedrock$largeCollisions(new Cached(this.generation, positions));
        return positions;
    }

    private long[] scan(final LevelChunkSection section) {
        if (section.hasOnlyAir()) {
            return NONE;
        }
        final long[] positions = new long[2 * SOLID];
        // The palette can still list states that are gone, which only costs a flag lookup per cell.
        final boolean large = section.maybeHas(state -> this.flags(state) != 0);
        for (int i = 0; i < 4096; i++) {
            final BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);
            if (state.isAir()) {
                continue;
            }
            positions[SOLID + (i >> 6)] |= 1L << i;
            if (large && this.flags(state) != 0) {
                positions[i >> 6] |= 1L << i;
            }
        }
        return positions;
    }

    private byte flags(final BlockState state) {
        byte flags = this.flags.getByte(state);
        if (flags < 0) {
            flags = (byte) ((state.hasLargeCollisionShape() ? LARGE : 0) | (state.is(Blocks.MOVING_PISTON) ? PISTON : 0));
            if (this.extendedCollisions != null && this.extendedCollisions.test(state)) {
                flags |= LARGE_CUSTOM;
            }
            this.flags.put(state, flags);
        }
        return flags;
    }

    @Nullable
    private BlockGetter chunk(final int chunkX, final int chunkZ) {
        final long key = (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
        if (key != this.chunkKey) {
            this.chunk = this.level.getChunkForCollisions(chunkX, chunkZ);
            this.chunkKey = key;
        }
        return this.chunk;
    }

    /** Large-collision positions that a section keeps, implemented on LevelChunkSection. */
    public interface Cache {
        @Nullable
        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        Cached viaFabricPlusBedrock$largeCollisions();

        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        void viaFabricPlusBedrock$largeCollisions(@Nullable Cached cached);
    }

    public record Cached(Object generation, long[] positions) {
    }

}
