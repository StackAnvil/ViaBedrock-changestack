/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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

    /**
     * Returns the rendered pitch and yaw in degrees.
     *
     * @param rotation the latest player pitch, yaw and head yaw
     */
    public Position2f renderedRotation(final UserConnection user, final Position3f rotation) {
        return new Position2f(rotation.x(), rotation.y());
    }

}
