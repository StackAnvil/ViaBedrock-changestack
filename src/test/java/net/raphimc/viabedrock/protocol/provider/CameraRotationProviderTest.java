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
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CameraRotationProviderTest {

    @Test
    void selectedFloorPointUsesTheCurrentPlayerOriginAndClearRestoresRenderedPitch() {
        class Camera extends CameraRotationProvider {
            Position3f target;

            @Override
            public Position3f assistedTarget(final UserConnection user) {
                return this.target;
            }
        }

        final var camera = new Camera();
        final var rotation = new Position3f(8, 0, 0);
        final var eye = new Position3f(.5F, 111.62001F, .5F);
        camera.target = new Position3f(.5F, 110, 4.5F);
        assertEquals(22.048075F, camera.interactionRotation(null, rotation, eye).x(), .00001F);
        final var nearer = new Position3f(.5F, 111.62001F, 2.5F);
        assertEquals(39.00765F, camera.interactionRotation(null, rotation, nearer).x(), .00001F);
        camera.target = null;
        assertEquals(new Position2f(7.998047F, 0), camera.interactionRotation(null, rotation, nearer));
    }

}
