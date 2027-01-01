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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.function.Function;

/**
 * Finds the water block that a boat is placed on. Java places a boat from its own fluid ray and sends only an air use,
 * but a native 1.26.60.5 client sends a block use on the water block it looks at (face up, with the hit point) before
 * its air use, and BDS places the boat from that block use.
 */
public final class BoatPlacement {

    private BoatPlacement() {
    }

    public static boolean isBoat(final String itemIdentifier) {
        return itemIdentifier != null && (itemIdentifier.equals("minecraft:boat") || itemIdentifier.endsWith("_boat")
                || itemIdentifier.endsWith("_raft"));
    }

    /**
     * Walks the blocks along the view ray in order and returns the first water block, or {@code null} when the ray meets
     * another non-air block first or leaves the reach.
     *
     * @param eye    the eye position
     * @param yaw    the view yaw in degrees
     * @param pitch  the view pitch in degrees
     * @param reach  the ray length
     * @param blocks the namespaced block identifier at a position
     */
    public static Hit waterHit(final Position3f eye, final float yaw, final float pitch, final float reach,
                               final Function<BlockPosition, String> blocks) {
        final double yawRadians = Math.toRadians(yaw);
        final double pitchRadians = Math.toRadians(pitch);
        final double dx = -Math.sin(yawRadians) * Math.cos(pitchRadians);
        final double dy = -Math.sin(pitchRadians);
        final double dz = Math.cos(yawRadians) * Math.cos(pitchRadians);
        int x = (int) Math.floor(eye.x());
        int y = (int) Math.floor(eye.y());
        int z = (int) Math.floor(eye.z());
        final int stepX = dx > 0 ? 1 : -1;
        final int stepY = dy > 0 ? 1 : -1;
        final int stepZ = dz > 0 ? 1 : -1;
        final double deltaX = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dx);
        final double deltaY = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dy);
        final double deltaZ = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dz);
        double nextX = dx == 0 ? Double.POSITIVE_INFINITY : (stepX > 0 ? x + 1 - eye.x() : eye.x() - x) * deltaX;
        double nextY = dy == 0 ? Double.POSITIVE_INFINITY : (stepY > 0 ? y + 1 - eye.y() : eye.y() - y) * deltaY;
        double nextZ = dz == 0 ? Double.POSITIVE_INFINITY : (stepZ > 0 ? z + 1 - eye.z() : eye.z() - z) * deltaZ;
        while (true) {
            final double distance;
            final int face;
            if (nextX <= nextY && nextX <= nextZ) {
                distance = nextX;
                x += stepX;
                nextX += deltaX;
                face = stepX > 0 ? 4 : 5;
            } else if (nextY <= nextZ) {
                distance = nextY;
                y += stepY;
                nextY += deltaY;
                face = stepY > 0 ? 0 : 1;
            } else {
                distance = nextZ;
                z += stepZ;
                nextZ += deltaZ;
                face = stepZ > 0 ? 2 : 3;
            }
            if (distance > reach) {
                return null;
            }
            final BlockPosition position = new BlockPosition(x, y, z);
            final String block = blocks.apply(position);
            if ("minecraft:water".equals(block) || "minecraft:flowing_water".equals(block)) {
                final Position3f click = new Position3f((float) (eye.x() + dx * distance - x), (float) (eye.y() + dy * distance - y),
                        (float) (eye.z() + dz * distance - z));
                return new Hit(position, face, click);
            }
            if (block != null && !"minecraft:air".equals(block)) {
                return null;
            }
        }
    }

    /** A block use target: the block, its Java face id (0 down, 1 up, 2 north, 3 south, 4 west, 5 east) and the hit point. */
    public record Hit(BlockPosition position, int face, Position3f click) {
    }

}
