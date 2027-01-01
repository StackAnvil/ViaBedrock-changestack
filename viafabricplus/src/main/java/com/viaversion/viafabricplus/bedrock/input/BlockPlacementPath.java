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
package com.viaversion.viafabricplus.bedrock.input;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Selects each held build target from the last build position, an established line and the player's motion. */
public final class BlockPlacementPath {

    private BlockPos previous;
    private BlockPos next;
    private Direction direction;
    private boolean succeeded;

    public void attempted(final BlockPos position, final boolean success, final boolean outsideHeight, final boolean sneaking) {
        // Sneaking freezes the line: it neither starts nor advances, but attempts still record their position.
        if (!sneaking && this.next == null && this.succeeded && this.previous != null && this.previous.distManhattan(position) == 1) {
            final BlockPos delta = position.subtract(this.previous);
            this.direction = Direction.getNearest(delta, Direction.UP);
            this.next = position.immutable();
        }
        if (!sneaking && success && position.equals(this.next)) {
            this.next = position.relative(this.direction);
        }
        // Ordinary failure preserves the last build position; an attempt outside the build height records it.
        if (success || outsideHeight) {
            this.previous = position.immutable();
        }
        this.succeeded |= success;
    }

    public boolean active() {
        return this.next != null;
    }

    /**
     * Native held repeat 14376b8d0 retargets a block hit. A line builds only when the ray crosses its next cell.
     * Before a line, motion above 0.1 blocks per tick builds on its dominant face, from the last build position
     * or, while sneaking, from the hit block.
     */
    public BlockHitResult select(final Vec3 origin, final BlockHitResult hit, final Vec3 motion, final boolean sneaking) {
        if (this.next != null) {
            return this.lineHit(origin, hit);
        }
        final Direction face = this.succeeded ? motionFace(motion) : null;
        return face == null ? hit : hit.withPosition(sneaking ? hit.getBlockPos() : this.previous).withDirection(face);
    }

    /** Native clips an air or entity aim against the next cell too; the visible hit keeps its world location. */
    public BlockHitResult lineHit(final Vec3 origin, final HitResult hit) {
        if (this.next == null || !intersects(this.next, origin, hit.getLocation())) {
            return null;
        }
        final BlockPos support = this.next.relative(this.direction.getOpposite());
        return hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK
            ? block.withPosition(support).withDirection(this.direction)
            : new BlockHitResult(hit.getLocation(), this.direction, support, false);
    }

    // Native compares squared float motion with 0.01 (14f0b7770); ties fall through to the Z axis.
    static Direction motionFace(final Vec3 motion) {
        final float x = (float) motion.x;
        final float y = (float) motion.y;
        final float z = (float) motion.z;
        if (z * z + (x * x + y * y) <= .01F) {
            return null;
        }
        final float ax = Math.abs(x);
        final float ay = Math.abs(y);
        final float az = Math.abs(z);
        if (ay > ax && ay > az) {
            return y > 0F ? Direction.UP : Direction.DOWN;
        }
        if (ax > ay && ax > az) {
            return x > 0F ? Direction.EAST : Direction.WEST;
        }
        return z > 0F ? Direction.SOUTH : Direction.NORTH;
    }

    // Native 1.26.60.5 segment/box SAT uses float midpoints, half extents and 0.0001 cross-axis tolerance.
    static boolean intersects(final BlockPos cell, final Vec3 origin, final Vec3 end) {
        final float ox = (float) origin.x;
        final float oy = (float) origin.y;
        final float oz = (float) origin.z;
        final float dx = ((float) end.x - ox) * .5F;
        final float dy = ((float) end.y - oy) * .5F;
        final float dz = ((float) end.z - oz) * .5F;
        final float minX = cell.getX();
        final float minY = cell.getY();
        final float minZ = cell.getZ();
        final float maxX = minX + 1F;
        final float maxY = minY + 1F;
        final float maxZ = minZ + 1F;
        final float ex = (maxX - minX) * .5F;
        final float ey = (maxY - minY) * .5F;
        final float ez = (maxZ - minZ) * .5F;
        final float x = (ox + dx) - (maxX + minX) * .5F;
        final float y = (oy + dy) - (maxY + minY) * .5F;
        final float z = (oz + dz) - (maxZ + minZ) * .5F;
        final float ax = Math.abs(dx);
        final float ay = Math.abs(dy);
        final float az = Math.abs(dz);
        return Math.abs(x) <= ax + ex && Math.abs(y) <= ay + ey && Math.abs(z) <= az + ez
                && Math.abs(dy * z - y * dz) <= ay * ez + ey * az + .0001F
                && Math.abs(dz * x - dx * z) <= az * ex + ax * ez + .0001F
                && Math.abs(dx * y - dy * x) <= ax * ey + ay * ex + .0001F;
    }

    public void clear() {
        this.previous = null;
        this.next = null;
        this.direction = null;
        this.succeeded = false;
    }

}
