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
package com.viaversion.viafabricplus.bedrock.camera;

import net.pistonmaster.stackanvil.camera.CameraAvoidance;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockThirdPersonCameraTest {

    private static final Vector EYE = new Vector(50.5F, 119.62F, 10.5F);
    private static final Vector BEHIND = new Vector(0F, 0F, -1F);
    private static final float FRAME = 1F / 60F;

    @Test
    void stopsTheNearPlaneClearanceShortOfTheWallBehindThePlayer() {
        // Every corner ray hits the wall face at a 0.1 side offset, so the hit is 1.506652 from the eye.
        final float distance = new BedrockThirdPersonCamera().distance(EYE, BEHIND, 4F, 0F, FRAME, wall(EYE.z() - 1.5F));
        assertEquals(1.481652F, distance, 1.0E-5F);
    }

    @Test
    void keepsTheFullRadiusWithoutTheHit() {
        assertEquals(4F, new BedrockThirdPersonCamera().distance(EYE, BEHIND, 4F, 0F, FRAME, (_, _) -> null));
    }

    @Test
    void keepsTheMinimumDistanceAtTheWallTouchingTheHead() {
        // The nearest hits are 0.14 from the eye, inside the definition's 0.25 minimum.
        assertEquals(.25F, new BedrockThirdPersonCamera().distance(EYE, BEHIND, 4F, 0F, FRAME, wall(EYE.z() - .01F)));
        // Hits just beyond the minimum keep their own distance.
        assertEquals(.3F, new BedrockThirdPersonCamera().distance(EYE, BEHIND, 4F, 0F, FRAME, wall(EYE.z() - .29262F)), 1.0E-4F);
    }

    @Test
    void returnsToTheRadiusAtOnceWhenTheWallIsGone() {
        final var camera = new BedrockThirdPersonCamera();
        camera.distance(EYE, BEHIND, 4F, 0F, FRAME, wall(EYE.z() - 1.5F));
        assertEquals(4F, camera.distance(EYE, BEHIND, 4F, 0F, FRAME, (_, _) -> null));
    }

    @Test
    void happyGhastSeatSpringEasesTheCameraOutToTheSeatRadius() {
        // The happy ghast seat: radius 8, relax smoothing 6, entered from the 4-block third-person camera.
        final var camera = new BedrockThirdPersonCamera();
        camera.distance(EYE, BEHIND, 4F, 0F, FRAME, (_, _) -> null);
        float previous = 4F;
        float distance = previous;
        for (int frame = 0; frame < 60; frame++) {
            distance = camera.distance(EYE, BEHIND, 8F, 6F, FRAME, (_, _) -> null);
            assertTrue(distance > previous && distance < 8F);
            previous = distance;
        }
        // A critically damped spring at rate 6 has 7 * e^-6 of the gap left after one second.
        assertEquals(8F - 4F * 7F * (float) Math.exp(-6), distance, 1.0E-3F);
        // A wall moves the relaxing camera in at once.
        assertEquals(1.481652F, camera.distance(EYE, BEHIND, 8F, 6F, FRAME, wall(EYE.z() - 1.5F)), 1.0E-5F);
    }

    private static CameraAvoidance.Raycast wall(final float z) {
        return (start, end) -> {
            if (start.z() < z || end.z() > z) {
                return null;
            }
            final float t = (start.z() - z) / (start.z() - end.z());
            return new Vector(start.x() + (end.x() - start.x()) * t, start.y() + (end.y() - start.y()) * t, z);
        };
    }

}
