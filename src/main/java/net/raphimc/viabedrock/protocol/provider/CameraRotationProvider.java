/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;

/**
 * Reports the player rotation that the client's camera last rendered. The Bedrock client sends that rotation as the
 * interact rotation of each input packet, so it trails the player rotation for one tick after a turn. Platforms that
 * render frames can blend the previous and current tick rotations at the last frame. The default has no frame
 * information and uses the latest player rotation.
 */
public class CameraRotationProvider implements Provider {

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

}
