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

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VehicleDismountTest {

    private static final float[] FULL = {0F, 0F, 0F, 1F, 1F, 1F};
    private static final float[] SLAB = {0F, 0F, 0F, 1F, 0.5F, 1F};
    // Native 1.26.60.5 capture: a stationary boat on a stone floor at y 100, as BDS reports its position.
    private static final Position3f BOAT = new Position3f(50.5F, 101.375F, 53.5F);

    @Test
    void walksTheNativeExitOrderAsHeadHeightBlocksCloseEachSpot() {
        // Each native trial blocked the previous exit at head height; the boat or minecart stayed put.
        final Map<BlockPosition, float[]> world = floor();
        final List<Position3f> exits = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            final Position3f exit = exit(world);
            exits.add(exit);
            world.put(new BlockPosition((int) Math.floor(exit.x()), 102, (int) Math.floor(exit.z())), FULL);
        }
        assertEquals(List.of(feet(50.5F, 52.5F), feet(50.5F, 54.5F), feet(51.5F, 52.5F), feet(51.5F, 54.5F), feet(49.5F, 52.5F),
                feet(49.5F, 54.5F), feet(51.5F, 53.5F), feet(49.5F, 53.5F), feet(50.5F, 53.5F)), exits);
    }

    @Test
    void acceptsPartialFloorsButRejectsStepsAndDrops() {
        final Map<BlockPosition, float[]> slab = floor();
        slab.put(new BlockPosition(50, 101, 52), SLAB);
        assertEquals(new Position3f(50.5F, 101.5F, 52.5F), exit(slab));

        final Map<BlockPosition, float[]> step = floor();
        step.put(new BlockPosition(50, 101, 52), FULL);
        assertEquals(feet(50.5F, 54.5F), exit(step));

        final Map<BlockPosition, float[]> hole = floor();
        hole.remove(new BlockPosition(50, 100, 52));
        assertEquals(feet(50.5F, 54.5F), exit(hole));
    }

    @Test
    void deepWaterUsesTheBankOnlyWhenTheLowerFloorIsUnreachable() {
        final Position3f boat = new Position3f(6.3F, 79.98F, 1.5F);
        final Map<BlockPosition, float[]> world = new HashMap<>();
        world.put(new BlockPosition(7, 79, 0), FULL);
        assertEquals(new Position3f(7.3F, 80F, 0.5F), VehicleDismount.exit(boat, Position3f.ZERO, 0.6F, 1.8F, lookup(world)));

        world.put(new BlockPosition(5, 78, 0), FULL);
        assertEquals(new Position3f(5.3F, 79F, 0.5F), VehicleDismount.exit(boat, Position3f.ZERO, 0.6F, 1.8F, lookup(world)));
    }

    @Test
    void keepsTheVehiclesExactHorizontalPosition() {
        final Position3f exit = VehicleDismount.exit(new Position3f(50.7F, 101.375F, 53.7F), Position3f.ZERO, 0.6F, 1.8F, lookup(floor()));
        assertEquals(new Position3f(50.7F, 101F, 52.7F), exit);
    }

    @Test
    void startsFromTheRidersSeatTurnedByTheVehicleYaw() {
        // Native horse capture: a horse at x 50.5 with yaw -90 left its rider's exit at x 50.3.
        final Position3f horse = new Position3f(50.5F, 101F, 53.5F);
        final Position3f seat = VehicleDismount.seat("minecraft:horse", horse, -90F, 0, 1);
        assertEquals(new Position3f(50.3F, 101F, 52.5F), VehicleDismount.exit(seat, Position3f.ZERO, 0.6F, 1.8F, lookup(floor())));
        // A lone camel rider sits in front; a second rider takes the rear seat.
        final Position3f camel = new Position3f(0F, 64F, 0F);
        assertEquals(new Position3f(0F, 64F, 0.5F), VehicleDismount.seat("minecraft:camel", camel, 0F, 0, 1));
        assertEquals(new Position3f(0F, 64F, -0.5F), VehicleDismount.seat("minecraft:camel", camel, 0F, 1, 2));
    }

    @Test
    void riderOfVehicleTheServerMovesReportsTheNativeEyeAboveItsSeat() {
        // Native rides at x 60.5, z 44.5: pig, minecart and happy ghast riders reported these eye positions.
        assertPosition(new Position3f(60.5F, 102.85F, 44.5F),
                VehicleDismount.riderEye("minecraft:pig", new Position3f(60.5F, 101F, 44.5F), 0F, 0, 1));
        assertPosition(new Position3f(60.5F, 102.37F, 44.5F),
                VehicleDismount.riderEye("minecraft:minecart", new Position3f(60.5F, 101.35F, 44.5F), 0F, 0, 1));
        assertPosition(new Position3f(60.5F, 106.02F, 46.2F),
                VehicleDismount.riderEye("minecraft:happy_ghast", new Position3f(60.5F, 101F, 44.5F), 0F, 0, 1));
        assertNull(VehicleDismount.riderEye("minecraft:armor_stand", new Position3f(0F, 64F, 0F), 0F, 0, 1));
    }

    @Test
    void movingVehiclesTryTheSideClockwiseOfTheirMotionFirst() {
        // Native boats pushed on ice: east exits south, west exits north, south exits west, north exits east.
        final Map<BlockPosition, float[]> world = floor();
        assertEquals(feet(50.5F, 54.5F), VehicleDismount.exit(BOAT, new Position3f(0.8F, 0F, 0F), 0.6F, 1.8F, lookup(world)));
        assertEquals(feet(50.5F, 52.5F), VehicleDismount.exit(BOAT, new Position3f(-0.8F, 0F, 0F), 0.6F, 1.8F, lookup(world)));
        assertEquals(feet(49.5F, 53.5F), VehicleDismount.exit(BOAT, new Position3f(0F, 0F, 0.8F), 0.6F, 1.8F, lookup(world)));
        assertEquals(feet(51.5F, 53.5F), VehicleDismount.exit(BOAT, new Position3f(0F, 0F, -0.8F), 0.6F, 1.8F, lookup(world)));
        // A diagonal push takes its larger axis.
        assertEquals(feet(50.5F, 54.5F), VehicleDismount.exit(BOAT, new Position3f(0.65F, 0F, 0.33F), 0.6F, 1.8F, lookup(world)));
    }

    @Test
    void boatsWithoutAnExitSpotLeaveFromTheNativeSeatedPosition() {
        // Native boxed-in boat at y 101.375: no spot fits, and the request carried eye y 103.296 in the boat's column.
        final Map<BlockPosition, float[]> world = floor();
        for (int x = 49; x <= 51; x++) {
            for (int z = 52; z <= 54; z++) {
                world.put(new BlockPosition(x, 102, z), FULL);
            }
        }
        assertNull(exit(world));
        final Position3f exit = VehicleDismount.fallback("minecraft:boat", BOAT);
        assertEquals(101.675F, exit.y(), 1.0E-4F);
        assertEquals(BOAT.x(), exit.x());
        assertEquals(BOAT.z(), exit.z());
        assertNull(VehicleDismount.fallback("minecraft:horse", BOAT));
    }

    private static Map<BlockPosition, float[]> floor() {
        final Map<BlockPosition, float[]> world = new HashMap<>();
        for (int x = 40; x <= 60; x++) {
            for (int z = 40; z <= 60; z++) {
                world.put(new BlockPosition(x, 100, z), FULL);
            }
        }
        return world;
    }

    private static Position3f exit(final Map<BlockPosition, float[]> world) {
        return VehicleDismount.exit(BOAT, Position3f.ZERO, 0.6F, 1.8F, lookup(world));
    }

    private static ActorStepSounds.ShapeLookup lookup(final Map<BlockPosition, float[]> world) {
        return (x, y, z) -> world.get(new BlockPosition(x, y, z));
    }

    private static void assertPosition(final Position3f expected, final Position3f actual) {
        assertEquals(expected.x(), actual.x(), 1.0E-4F);
        assertEquals(expected.y(), actual.y(), 1.0E-4F);
        assertEquals(expected.z(), actual.z(), 1.0E-4F);
    }

    private static Position3f feet(final float x, final float z) {
        return new Position3f(x, 101F, z);
    }

}
