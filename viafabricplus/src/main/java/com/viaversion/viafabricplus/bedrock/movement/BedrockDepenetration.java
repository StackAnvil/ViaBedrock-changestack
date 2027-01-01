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

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;

import java.util.ArrayList;
import java.util.List;

/**
 * Native 1.26.60.5 MoveTowardsClosestSpace push (per-actor body 0x1436273e0). It works on float boxes and changes only
 * the horizontal motion.
 */
public final class BedrockDepenetration {

    private static final float EPSILON = 1.1920929E-7F;
    private static final float MIN_LENGTH = 1.0E-4F;
    private static final float MAGNITUDE = 0.1F;

    private BedrockDepenetration() {
    }

    /** The collision boxes native fetches: the body grown by one block on x and z. */
    public static AABB searchArea(final AABB body) {
        return new AABB(body.minX - 1D, body.minY, body.minZ - 1D, body.maxX + 1D, body.maxY, body.maxZ + 1D);
    }

    /**
     * Returns the push for a body among the collision boxes of its search area, or {@link Vec2#ZERO} when the body
     * overlaps no box. {@link Vec2#x} is the x push and {@link Vec2#y} is the z push.
     */
    public static Vec2 push(final AABB body, final List<AABB> boxes) {
        final float bodyMinX = (float) body.minX;
        final float bodyMinY = (float) body.minY;
        final float bodyMinZ = (float) body.minZ;
        final float bodyMaxX = (float) body.maxX;
        final float bodyMaxY = (float) body.maxY;
        final float bodyMaxZ = (float) body.maxZ;
        final List<AABB> obstacles = new ArrayList<>();
        float centerX = 0F;
        float centerZ = 0F;
        int overlapping = 0;
        for (final AABB box : boxes) {
            final float minX = (float) box.minX;
            final float minZ = (float) box.minZ;
            final float maxX = (float) box.maxX;
            final float maxZ = (float) box.maxZ;
            if (bodyMaxX <= minX || maxX <= bodyMinX || bodyMaxY <= (float) box.minY || (float) box.maxY <= bodyMinY
                    || bodyMaxZ <= minZ || maxZ <= bodyMinZ) {
                obstacles.add(box);
                continue;
            }
            centerZ = centerZ + (maxZ - minZ) * 0.5F + minZ;
            centerX = centerX + (maxX - minX) * 0.5F + minX;
            overlapping++;
        }
        if (overlapping == 0) {
            return Vec2.ZERO;
        }
        // The body's footprint is placed on the mean center of the boxes it overlaps, and each axis moves away from it.
        centerX *= 1F / overlapping;
        centerZ *= 1F / overlapping;
        final float halfX = (bodyMaxX - bodyMinX) * 0.5F;
        final float halfZ = (bodyMaxZ - bodyMinZ) * 0.5F;
        float x = (bodyMinX + halfX) - centerX;
        float z = (bodyMinZ + halfZ) - centerZ;
        if (Math.abs(z) < EPSILON && Math.abs(x) < EPSILON) {
            x = 1F;
            z = 1F;
        }
        final Footprint footprint = new Footprint(Math.min(centerX - halfX, centerX + halfX), Math.max(centerX - halfX, centerX + halfX),
                Math.min(bodyMinY, bodyMaxY), Math.max(bodyMinY, bodyMaxY),
                Math.min(centerZ - halfZ, centerZ + halfZ), Math.max(centerZ - halfZ, centerZ + halfZ));
        // Each axis tries its own side, then the opposite side, with the other axis kept on the center.
        x = footprint.free(obstacles, Math.signum(x), 0F) ? x : footprint.free(obstacles, -Math.signum(x), 0F) ? -x : 0F;
        z = footprint.free(obstacles, 0F, Math.signum(z)) ? z : footprint.free(obstacles, 0F, -Math.signum(z)) ? -z : 0F;
        if (Math.abs(x) < EPSILON && Math.abs(z) < EPSILON) {
            return Vec2.ZERO;
        }
        final float length = (float) Math.sqrt(z * z + x * x);
        if (length < MIN_LENGTH) {
            return Vec2.ZERO;
        }
        return new Vec2(x / length * MAGNITUDE, z / length * MAGNITUDE);
    }

    /** Native adds the push only while the motion on that axis is slower than it, and caps the sum at its size. */
    public static double accumulate(final double motion, final float push) {
        final float limit = Math.abs(push);
        if (!(Math.abs(motion) < limit)) {
            return motion;
        }
        final double sum = motion + push;
        return limit < sum ? limit : Math.max(sum, -limit);
    }

    private record Footprint(float minX, float maxX, float minY, float maxY, float minZ, float maxZ) {

        /** Whether the footprint, stretched one block along x or z by the given signs, misses every obstacle. */
        boolean free(final List<AABB> obstacles, final float x, final float z) {
            final float minX = this.minX + Math.min(x, 0F);
            final float maxX = this.maxX + Math.max(x, 0F);
            final float minZ = this.minZ + Math.min(z, 0F);
            final float maxZ = this.maxZ + Math.max(z, 0F);
            for (final AABB box : obstacles) {
                if ((float) box.minX < maxX && minX < (float) box.maxX && (float) box.minY < this.maxY && this.minY < (float) box.maxY
                        && (float) box.minZ < maxZ && minZ < (float) box.maxZ) {
                    return false;
                }
            }
            return true;
        }
    }

}
