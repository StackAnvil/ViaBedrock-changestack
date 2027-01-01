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

import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.pistonmaster.stackanvil.movement.MotionFriction;

import java.util.List;

/**
 * Native SneakMovementSystem support probe from callback 0x14b328cf0.
 * It insets the body horizontally, lowers the whole body by the step height and reduces
 * unsupported X, then Z, then both together in float steps.
 */
public final class BedrockSneakSupport {

    private static final float INSET = 0.025F;
    private static final float DEPTH_SCALE = 1.01F;
    private static final float STEP = 0.05F;

    private BedrockSneakSupport() {
    }

    /** Returns the adjusted horizontal request and whether each motion axis reached the native cutoff. */
    public static Result adjust(final CollisionContact.Box body, final float stepHeight, final float requestX, final float requestZ,
                                final List<CollisionContact.Box> colliders) {
        final float depth = stepHeight * DEPTH_SCALE;
        final float minY = body.minY();
        final float maxY = body.maxY();
        final float midY = (minY + maxY) * 0.5F;
        final float lowY = minY <= maxY ? minY + 0F : midY;
        final float highY = maxY < minY ? midY : maxY;
        final float probeMinY = Math.min(lowY, highY) - depth;
        final float probeMaxY = Math.max(lowY, highY) - depth;
        final float[] x = inset(body.minX(), body.maxX());
        final float[] z = inset(body.minZ(), body.maxZ());

        float moveX = requestX;
        while (moveX != 0F && !supported(x, moveX, z, 0F, probeMinY, probeMaxY, colliders)) {
            moveX = reduce(moveX);
        }
        float moveZ = requestZ;
        while (moveZ != 0F && !supported(x, 0F, z, moveZ, probeMinY, probeMaxY, colliders)) {
            moveZ = reduce(moveZ);
        }
        while ((moveX != 0F || moveZ != 0F) && !supported(x, moveX, z, moveZ, probeMinY, probeMaxY, colliders)) {
            moveX = reduce(moveX);
            moveZ = reduce(moveZ);
        }
        return new Result(moveX, moveZ, MotionFriction.belowCutoff(moveX), MotionFriction.belowCutoff(moveZ));
    }

    private static float[] inset(final float min, final float max) {
        // Narrow bounds collapse to their midpoint instead of inverting.
        final boolean narrow = max + -INSET < min + INSET;
        final float middle = (max + min) * 0.5F;
        final float first = narrow ? middle : min + INSET;
        final float second = narrow ? middle : max + -INSET;
        return new float[]{Math.min(first, second), Math.max(first, second)};
    }

    private static float reduce(final float value) {
        if (value >= 0F) {
            final float next = value - STEP;
            return next <= 0F ? 0F : next;
        }
        final float next = value + STEP;
        return next > 0F ? 0F : next;
    }

    private static boolean supported(final float[] x, final float moveX, final float[] z, final float moveZ,
                                     final float minY, final float maxY, final List<CollisionContact.Box> colliders) {
        final float minX = Math.min(x[0] + moveX, x[1] + moveX);
        final float maxX = Math.max(x[0] + moveX, x[1] + moveX);
        final float minZ = Math.min(z[0] + moveZ, z[1] + moveZ);
        final float maxZ = Math.max(z[0] + moveZ, z[1] + moveZ);
        for (CollisionContact.Box collider : colliders) {
            if (collider.minX() < maxX && minX < collider.maxX() && collider.minY() < maxY && minY < collider.maxY()
                    && collider.minZ() < maxZ && minZ < collider.maxZ()) {
                return true;
            }
        }
        return false;
    }

    /** The native callback clears state-vector motion on an axis whose adjusted request reaches 2^-23. */
    public record Result(float x, float z, boolean clearMotionX, boolean clearMotionZ) {
    }

}
