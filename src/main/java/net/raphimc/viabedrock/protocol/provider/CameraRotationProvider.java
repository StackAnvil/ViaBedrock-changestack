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
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;
import net.raphimc.viabedrock.api.model.CameraAimAssistFrame;
import net.raphimc.viabedrock.api.util.CameraRotation;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;

/**
 * Reports the player rotation that the client's camera last rendered. The Bedrock client sends that rotation as the
 * interact rotation of each input packet, so it trails the player rotation for one tick after a turn. Platforms that
 * render frames can blend the previous and current tick rotations at the last frame. The default has no frame
 * information and uses the latest player rotation.
 */
public class CameraRotationProvider implements Provider {

    /** Return the last heading set by a pointer hit, or NaN without an active projection. */
    public float pointerYaw(final UserConnection user) {
        return Float.NaN;
    }

    /** Returns the viewing pitch and yaw, which can differ from the player's interaction rotation. */
    public Position2f cameraRotation(final UserConnection user, final Position3f rotation) {
        return new Position2f(rotation.x(), rotation.y());
    }

    /**
     * Returns the rendered pitch and yaw in degrees.
     *
     * @param rotation the latest player pitch, yaw and head yaw
     */
    public Position2f renderedRotation(final UserConnection user, final Position3f rotation) {
        return new Position2f(rotation.x(), rotation.y());
    }

    /** Return the selected world point, or null when the rendered camera controls interaction. */
    public Position3f assistedTarget(final UserConnection user) {
        return null;
    }

    /** Assisted angles come directly from the target vector, without the rendered camera step. */
    public Position2f interactionRotation(final UserConnection user, final Position3f rotation, final Position3f origin) {
        final Position3f target = this.assistedTarget(user);
        if (target == null) {
            final Position2f rendered = this.renderedRotation(user, rotation);
            return new Position2f(CameraRotation.cameraStep(rendered.x()), CameraRotation.interactYaw(rendered.y()));
        }
        final var angles = CameraAimAssistFrame.interaction(new CameraAimAssistFrame.Angles(rotation.x(), rotation.y()),
                new Vector(origin.x(), origin.y(), origin.z()), new Vector(target.x(), target.y(), target.z()));
        return new Position2f(angles.pitch(), angles.yaw());
    }

    /** The local camera option before the first rendered frame, if the platform owns the client. */
    public Perspective localPerspective() {
        return null;
    }

    public enum Perspective {
        FIRST_PERSON,
        THIRD_PERSON_BACK,
        THIRD_PERSON_FRONT
    }

}
