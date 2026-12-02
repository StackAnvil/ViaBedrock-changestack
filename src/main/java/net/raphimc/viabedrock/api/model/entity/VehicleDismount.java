/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.protocol.model.Position3f;

/**
 * Chooses where the local player stands after asking to leave a vehicle. The native client picks this spot itself and
 * sends it with the stop-riding interact, so the server keeps the player there instead of correcting it.
 * <p>
 * Native 1.26.60.5 captures of stationary boats and minecarts try the vehicle position offset by one block north, south,
 * north-east, south-east, north-west, south-west, east and west, then the vehicle position itself, whatever the vehicle or
 * rider yaw. The offsets keep the vehicle's exact x and z. A spot needs a floor in the vehicle's block layer: the collision
 * top of that block, or the block below when it is empty. A full block or a missing floor rejects the spot. The player's
 * collision box must also fit there.
 */
public final class VehicleDismount {

    private static final int[][] OFFSETS = {{0, -1}, {0, 1}, {1, -1}, {1, 1}, {-1, -1}, {-1, 1}, {1, 0}, {-1, 0}, {0, 0}};
    private static final float CONTACT_TOLERANCE = 1.0E-5F;

    private VehicleDismount() {
    }

    /**
     * @param vehicle the vehicle position
     * @param width   the player's collision width
     * @param height  the player's collision height
     * @param shapes  block-local collision boxes
     * @return the player's feet position, or {@code null} when no spot fits
     */
    public static Position3f exit(final Position3f vehicle, final float width, final float height, final ActorStepSounds.ShapeLookup shapes) {
        final int layer = floor(vehicle.y());
        for (final int[] offset : OFFSETS) {
            final float x = vehicle.x() + offset[0];
            final float z = vehicle.z() + offset[1];
            final float floorHeight = floorHeight(shapes, floor(x), layer, floor(z));
            if (Float.isInfinite(floorHeight) || floorHeight >= 1F) {
                continue;
            }
            final float y = layer + floorHeight;
            if (fits(shapes, x - width / 2F, y, z - width / 2F, x + width / 2F, y + height, z + width / 2F)) {
                return new Position3f(x, y, z);
            }
        }
        return null;
    }

    private static float floorHeight(final ActorStepSounds.ShapeLookup shapes, final int x, final int y, final int z) {
        final float top = top(shapes.boxesAt(x, y, z));
        if (!Float.isInfinite(top)) {
            return top;
        }
        final float below = top(shapes.boxesAt(x, y - 1, z));
        return below >= 1F ? below - 1F : Float.NEGATIVE_INFINITY;
    }

    private static float top(final float[] boxes) {
        float top = Float.NEGATIVE_INFINITY;
        if (boxes != null) {
            for (int i = 0; i < boxes.length; i += 6) {
                top = Math.max(top, boxes[i + 4]);
            }
        }
        return top;
    }

    private static boolean fits(final ActorStepSounds.ShapeLookup shapes, final float minX, final float minY, final float minZ,
                                final float maxX, final float maxY, final float maxZ) {
        final float lowX = minX + CONTACT_TOLERANCE;
        final float lowY = minY + CONTACT_TOLERANCE;
        final float lowZ = minZ + CONTACT_TOLERANCE;
        final float highX = maxX - CONTACT_TOLERANCE;
        final float highY = maxY - CONTACT_TOLERANCE;
        final float highZ = maxZ - CONTACT_TOLERANCE;
        for (int x = floor(lowX); x <= floor(highX); x++) {
            for (int y = floor(lowY) - 1; y <= floor(highY); y++) {
                for (int z = floor(lowZ); z <= floor(highZ); z++) {
                    final float[] boxes = shapes.boxesAt(x, y, z);
                    if (boxes == null) {
                        continue;
                    }
                    for (int i = 0; i < boxes.length; i += 6) {
                        if (boxes[i] + x < highX && boxes[i + 3] + x > lowX && boxes[i + 1] + y < highY && boxes[i + 4] + y > lowY
                                && boxes[i + 2] + z < highZ && boxes[i + 5] + z > lowZ) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    private static int floor(final float value) {
        return (int) Math.floor(value);
    }

}
