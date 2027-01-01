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
package net.raphimc.viabedrock.api.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CameraRotationTest {

    @Test
    void roundsInteractAnglesDownToTheNativeCameraStep() {
        // Settled player and interact angles from a native 1.26.60.5 Windows recording. The native values carry
        // float noise below 0.0003 degrees; a wrong rounding direction is off by a whole 0.0055-degree step.
        for (final float[] pair : new float[][]{
                {25.985107421875F, 25.98265838623047F}, {26.50482177734375F, 26.504493713378906F},
                {81.0736083984375F, 81.06808471679688F}, {-0.0000152587890625F, -0.00550079345703125F},
                {0F, 0F}, {10.394058227539062F, 10.393229484558105F}, {12.2130126953125F, 12.2115478515625F}}) {
            assertEquals(pair[1], CameraRotation.cameraStep(pair[0]), 0.0003F, "angle " + pair[0]);
        }
    }

    @Test
    void sendsInteractYawInTheNativeAtan2Range() {
        // Native 1.26.60.5 interact yaws past 90 degrees, which the client reports below -180.
        assertEquals(-227.537841796875F, CameraRotation.interactYaw(132.46481323242188F));
        assertEquals(-245.8575439453125F, CameraRotation.interactYaw(114.14572143554688F));
        assertEquals(0.6591796875F, CameraRotation.interactYaw(0.662322998046875F), 0.00001F);
    }

}
