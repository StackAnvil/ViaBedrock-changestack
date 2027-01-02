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
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Chooses where the local player stands after asking to leave a vehicle. The native client picks this spot itself and
 * sends it with the stop-riding interact, so the server keeps the player there instead of correcting it.
 * <p>
 * The order follows the vehicle's horizontal motion. Native 1.26.60.5 boats pushed east, west, south and north on ice
 * first tried the block clockwise of the motion (south, north, west and east), then counter-clockwise, the two rear
 * diagonals, the two front diagonals, behind, ahead, and finally the seat itself. A stationary boat or minecart uses
 * the west order (north, south, north-east, south-east, north-west, south-west, east, west), whatever its yaw.
 * Keep the vehicle's exact x and z. Prefer a floor in its block layer, including the top of a full block below.
 * When none fits, the rider can step onto a bank one layer higher. Both exits need room for the player's collision box.
 * <p>
 * The search starts at the rider's seat rather than the vehicle center. A native horse capture (yaw -90) left from x 50.3
 * beside a horse at x 50.5, which is its {@code minecraft:rideable} seat {@code [0, 1.1, -0.2]} turned by the vehicle yaw.
 */
public final class VehicleDismount {

    private static final float CONTACT_TOLERANCE = 1.0E-5F;
    private static final float BOAT_SEATED_FEET = 0.3F;
    private static final Set<String> BOATS = Set.of("minecraft:boat", "minecraft:chest_boat");

    /**
     * Seat offsets from the newest {@code minecraft:rideable} definitions in the 1.26.60.5 vanilla behavior packs. Strider and
     * zombie nautilus have component groups with different horizontal seats, so they keep the vehicle center there.
     */
    private static final Map<String, List<Seat>> SEATS = Map.ofEntries(
            single("minecraft:horse", 1.1F, -0.2F), single("minecraft:donkey", 0.925F, -0.2F), single("minecraft:mule", 0.975F, -0.2F),
            single("minecraft:skeleton_horse", 1.2F, -0.2F), single("minecraft:zombie_horse", 1.1F, -0.2F),
            single("minecraft:llama", 1.17F, -0.3F), single("minecraft:trader_llama", 1.17F, -0.3F),
            single("minecraft:pig", 0.63F, 0F), single("minecraft:minecart", -0.2F, 0F), single("minecraft:strider", 1.7F, 0F),
            single("minecraft:nautilus", 0.925F, 0F), single("minecraft:zombie_nautilus", 0.925F, 0F),
            Map.entry("minecraft:camel", List.of(new Seat(0, 2, 0F, 1.905F, 0.5F), new Seat(1, 2, 0F, 1.905F, -0.5F))),
            Map.entry("minecraft:camel_husk", List.of(new Seat(0, 2, 0F, 1.905F, 0.5F), new Seat(1, 2, 0F, 1.905F, -0.5F))),
            Map.entry("minecraft:happy_ghast", List.of(new Seat(0, 4, 0F, 3.8F, 1.7F), new Seat(1, 4, -1.7F, 3.8F, 0F),
                    new Seat(2, 4, 0F, 3.8F, -1.7F), new Seat(3, 4, 1.7F, 3.8F, 0F))),
            Map.entry("minecraft:boat", List.of(new Seat(0, 1, 0F, -0.2F, 0F), new Seat(2, 2, 0.2F, -0.2F, 0F), new Seat(2, 2, -0.6F, -0.2F, 0F))),
            Map.entry("minecraft:chest_boat", List.of(new Seat(0, 1, 0.2F, -0.2F, 0F))));

    /**
     * How far a native player's eye sits above its seat. Native 1.26.60.5 riders reported eye positions 1.22 above the seat on a
     * pig (vehicle y 101, seat 0.63, eye 102.85), a minecart (vehicle y 101.35, seat -0.2, eye 102.37) and a happy ghast
     * (vehicle y 101, seat 3.8, eye 106.02).
     */
    private static final float RIDER_EYE_ABOVE_SEAT = 1.22F;

    private VehicleDismount() {
    }

    /**
     * The rider's seat position: the vehicle position plus the seat offset turned by the native vehicle yaw. A rider takes
     * the seat at its passenger index among the seats whose rider-count range holds the current passenger count. The height
     * stays at the vehicle's, as the exit search uses the vehicle's block layer.
     */
    public static Position3f seat(final String type, final Position3f vehicle, final float yaw, final int riderIndex, final int riderCount) {
        final Seat seat = seatFor(type, riderIndex, riderCount);
        return seat == null ? vehicle : turned(vehicle, yaw, seat.x(), 0F, seat.z());
    }

    /**
     * The eye position that a native rider reports while a server-moved vehicle carries it: the seat including its height,
     * plus {@link #RIDER_EYE_ABOVE_SEAT}. Returns {@code null} for a vehicle without a known seat.
     */
    public static Position3f riderEye(final String type, final Position3f vehicle, final float yaw, final int riderIndex, final int riderCount) {
        final Seat seat = seatFor(type, riderIndex, riderCount);
        return seat == null ? null : turned(vehicle, yaw, seat.x(), seat.y() + RIDER_EYE_ABOVE_SEAT, seat.z());
    }

    static boolean hasSeats(final String type) {
        return SEATS.containsKey(type);
    }

    private static Seat seatFor(final String type, final int riderIndex, final int riderCount) {
        final List<Seat> seats = SEATS.get(type);
        if (seats == null || riderIndex < 0) {
            return null;
        }
        int index = 0;
        for (final Seat seat : seats) {
            if (riderCount < seat.minRiders() || riderCount > seat.maxRiders()) {
                continue;
            }
            if (index++ == riderIndex) {
                return seat;
            }
        }
        return null;
    }

    static Position3f turned(final Position3f vehicle, final float yaw, final float x, final float height, final float z) {
        final double radians = Math.toRadians(-yaw);
        final double cos = Math.cos(radians);
        final double sin = Math.sin(radians);
        return new Position3f((float) (vehicle.x() + x * cos + z * sin), vehicle.y() + height,
                (float) (vehicle.z() + z * cos - x * sin));
    }

    /**
     * @param vehicle the vehicle position
     * @param motion  the vehicle's horizontal motion for the last tick
     * @param width   the player's collision width
     * @param height  the player's collision height
     * @param shapes  block-local collision boxes
     * @return the player's feet position, or {@code null} when no spot fits
     */
    public static Position3f exit(final Position3f vehicle, final Position3f motion, final float width, final float height,
                                  final ActorStepSounds.ShapeLookup shapes) {
        final int layer = floor(vehicle.y());
        Position3f bank = null;
        for (final int[] offset : offsets(motion)) {
            final float x = vehicle.x() + offset[0];
            final float z = vehicle.z() + offset[1];
            final float floorHeight = floorHeight(shapes, floor(x), layer, floor(z));
            if (Float.isInfinite(floorHeight) || floorHeight > 1F || (floorHeight == 1F && bank != null)) {
                continue;
            }
            final float y = layer + floorHeight;
            if (fits(shapes, x - width / 2F, y, z - width / 2F, x + width / 2F, y + height, z + width / 2F)) {
                if (floorHeight < 1F) {
                    return new Position3f(x, y, z);
                }
                bank = new Position3f(x, y, z);
            }
        }
        return bank;
    }

    /**
     * The exit a native boat rider sends when no spot fits, for example on open water: its seated position, 0.3 above
     * the boat's position in the boat's own column. Native 1.26.60.5 sent an eye position 1.921 above the boat in two
     * boxed-in trials on stone and 1.919 above a bobbing boat on water. Other vehicles have no native capture and send no
     * exit.
     */
    public static Position3f fallback(final String type, final Position3f seat) {
        return BOATS.contains(type) ? seat.add(0F, BOAT_SEATED_FEET, 0F) : null;
    }

    /** The exit offsets for the nearest horizontal direction of the motion; no motion counts as west. */
    static int[][] offsets(final Position3f motion) {
        int dx = -1;
        int dz = 0;
        float best = Float.MIN_VALUE;
        // North, south, west, east; a tie keeps the earlier direction.
        final int[][] directions = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (final int[] direction : directions) {
            final float dot = direction[0] * motion.x() + direction[1] * motion.z();
            if (dot > best) {
                best = dot;
                dx = direction[0];
                dz = direction[1];
            }
        }
        final int cwX = -dz;
        final int cwZ = dx;
        final int[][] offsets = {
            {cwX, cwZ}, {-cwX, -cwZ}, {cwX - dx, cwZ - dz}, {-cwX - dx, -cwZ - dz},
            {cwX + dx, cwZ + dz}, {-cwX + dx, -cwZ + dz}, {-dx, -dz}, {dx, dz}, {0, 0}
        };
        return offsets;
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

    private static Map.Entry<String, List<Seat>> single(final String type, final float y, final float z) {
        return Map.entry(type, List.of(new Seat(0, Integer.MAX_VALUE, 0F, y, z)));
    }

    private record Seat(int minRiders, int maxRiders, float x, float y, float z) {
    }

}
