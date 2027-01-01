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

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.pistonmaster.stackanvil.camera.CameraAvoidance;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;

/**
 * The distance of the ordinary third-person camera from its pivot. The vanilla {@code minecraft:third_person} and
 * {@code minecraft:third_person_front} definitions use camera avoidance with spring 0, minimum distance 0.25 and no
 * feelers. Native avoidance keeps the camera's 0.025 near plane between the camera and a hit, measured from the pivot.
 * Java's {@code Camera.getMaxZoom} stops at the hit itself.
 */
public final class BedrockThirdPersonCamera {

    static final float CLEARANCE = .025F;
    private CameraAvoidance avoidance;
    private long previousFrame;

    /**
     * @param radius the orbit radius, which a seat's SEAT_THIRD_PERSON_CAMERA_RADIUS replaces
     * @param spring a seat's SEAT_CAMERA_RELAX_DISTANCE_SMOOTHING, or 0 for the definition's spring
     */
    public float distance(final Camera camera, final float radius, final float spring) {
        final long now = System.nanoTime();
        final float delta = this.avoidance == null ? 0F : Math.max(0F, (now - this.previousFrame) / 1_000_000_000F);
        this.previousFrame = now;
        final var position = camera.position();
        final var forwards = camera.forwardVector();
        return this.distance(new Vector((float) position.x, (float) position.y, (float) position.z),
                new Vector(-forwards.x(), -forwards.y(), -forwards.z()), radius, spring, delta,
                new BedrockCameraWorld(Minecraft.getInstance().level));
    }

    float distance(final Vector pivot, final Vector backwards, final float radius, final float spring, final float delta,
                   final CameraAvoidance.Raycast world) {
        if (this.avoidance == null) {
            this.avoidance = new CameraAvoidance(CameraAvoidance.Settings.boom(), new CameraAvoidance.State(radius, 0F));
        }
        final var camera = new Vector(pivot.x() + backwards.x() * radius, pivot.y() + backwards.y() * radius,
                pivot.z() + backwards.z() * radius);
        // The definitions allow the camera inside blocks, so a buried pivot does not collapse the camera.
        this.avoidance.advance(delta, pivot, camera, radius, CLEARANCE, false, spring, world);
        return this.avoidance.state().radius();
    }

}
