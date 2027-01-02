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

import net.raphimc.viabedrock.protocol.model.Position2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class CameraMovementTest {

    @Test
    void strafeAddsOneTurnOnlyToTheProjectedHeading() {
        final var heading = new CameraMovement.Heading();
        final var idle = new Position2f(0, 0);
        assertEquals(0F, heading.advance(2, idle, 0, Float.NaN));
        assertEquals(15F, heading.advance(4, idle, 15, Float.NaN));
        assertEquals(270F, heading.advance(2, idle, -90, -90));
        assertEquals(15F, heading.advance(2, idle, 15, -90));
        assertEquals(385F, heading.advance(4, idle, 25, 25));
    }

    @Test
    void keyboardTurnsLeadBodyRotationUntilReleaseOrReset() {
        final var heading = new CameraMovement.Heading();
        final Position2f right = new Position2f(-1, 0);
        final Position2f idle = new Position2f(0, 0);
        heading.advance(3, idle, 0, Float.NaN);
        assertEquals(0F, heading.advance(3, right, 10, Float.NaN));
        assertEquals(10F, heading.advance(3, right, 20, Float.NaN));
        assertEquals(20F, heading.advance(3, idle, 20, Float.NaN));
        heading.reset();
        assertEquals(90F, heading.advance(1, right, 90, Float.NaN));
    }

    @Test
    void rightTurnsTowardTheCameraRelativeDirectionOrStrafesWithoutChangingHeading() {
        final Position2f right = new Position2f(-1, 0);
        assertEquals(-180F, CameraMovement.yaw(1, right, 90, 90));
        assertEquals(new Position2f(0, 1), CameraMovement.movement(1, right, -180, 90));
        final Position2f strafe = CameraMovement.movement(2, right, -90, 90);
        assertEquals(1F, strafe.x(), 0.00001F);
        assertEquals(0F, strafe.y(), 0.00001F);
        assertEquals(right, CameraMovement.movement(4, right, -90, 90));
    }

    @Test
    void playerRelativeTurnsInPlaceButKeepsDiagonalMovement() {
        final Position2f right = new Position2f(-1, 0);
        assertEquals(new Position2f(0, 0), CameraMovement.movement(3, right, 0, 90));
        final Position2f diagonal = new Position2f(0.70710677F, 0.70710677F);
        float yaw = 0;
        for (int tick = 0; tick < 12; tick++) {
            yaw = CameraMovement.yaw(3, diagonal, yaw, 90);
        }
        assertEquals(-77.57F, yaw, 0.01F);
        assertEquals(diagonal, CameraMovement.movement(3, diagonal, yaw, 90));
    }

}
