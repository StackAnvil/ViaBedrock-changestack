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

import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.raphimc.viabedrock.api.model.CameraPositionState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockCameraControlsTest {

    @Test
    void pointerReentersAtItsLastPositionAndCentersOnDisconnect() {
        final var pointer = new BedrockCameraControls.Pointer();
        pointer.update(4, -3);
        pointer.update(6, -4);
        assertEquals(1, pointer.x());
        assertEquals(0, pointer.y());
        pointer.update(5.75, -3.875);
        assertEquals(.75, pointer.x());
        assertEquals(.125, pointer.y());
        pointer.suspend();
        pointer.update(10, -5);
        assertEquals(.75, pointer.x());
        assertEquals(.125, pointer.y());
        pointer.update(9.75, -4.5);
        assertEquals(.5, pointer.x());
        assertEquals(.625, pointer.y());
        pointer.reset();
        pointer.update(-8, 3);
        assertEquals(.5, pointer.x());
        assertEquals(.5, pointer.y());
    }

    @Test
    void strafeAimsAtThePointerAndKeepsHeadingWhenTheRayMisses() {
        final var view = CameraPose.fromDegrees(new CameraPose.Vector(0, 5, 0), 45, 0, 90, CameraPositionState.Mode.FREE.ordinal());
        final var player = new Vec3(5, 0, 5);
        assertEquals(90F, BedrockCameraControls.pointerYaw(view, player, 0, 0), .01F);
        assertEquals(45F, BedrockCameraControls.pointerYaw(view, player, 0, 1D / 3D), .01F);
        assertTrue(Float.isNaN(BedrockCameraControls.pointerYaw(view, player, 0, 1.1)));
    }

    @Test
    void horizontalPointerOnlySteersWhenTheCameraIsOnThePlayerPlane() {
        final var view = CameraPose.fromDegrees(new CameraPose.Vector(0, 5, 0), 0, 0, 90, CameraPositionState.Mode.FREE.ordinal());
        assertTrue(Float.isNaN(BedrockCameraControls.pointerYaw(view, new Vec3(5, 4, 0), 0, 0)));
        assertEquals(90F, BedrockCameraControls.pointerYaw(view, new Vec3(5, 5, 0), 0, 0), .01F);
    }

    @Test
    void pointerAtThePlayerResolvesToForwardInsteadOfAnUnstableSideTurn() {
        final var view = CameraPose.fromDegrees(new CameraPose.Vector(0, 5, 0), 45, 0, 90, CameraPositionState.Mode.FREE.ordinal());
        assertEquals(0F, BedrockCameraControls.pointerYaw(view, new Vec3(.00005, 0, 5), 0, 0), .01F);
        assertEquals(90F, BedrockCameraControls.pointerYaw(view, new Vec3(.01, 0, 5), 0, 0), .1F);
    }

}
