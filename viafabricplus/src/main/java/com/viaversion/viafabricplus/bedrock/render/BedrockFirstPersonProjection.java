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
package com.viaversion.viafabricplus.bedrock.render;

/** The ordinary hand camera in Bedrock 1.26.51.1, independent of the world FOV slider. */
final class BedrockFirstPersonProjection {

    static final float NEAR_PLANE = .025F;

    private BedrockFirstPersonProjection() {
    }

    static float fieldOfView(final boolean effects, final boolean underwater, final boolean alive,
                             final int deathTicks, final float partialTick) {
        float fov = 70F;
        if (effects) {
            if (underwater) {
                fov = fov * 60F / 70F;
            }
            if (!alive) {
                // DeathTickingComponent stores a signed short. The native curve has no 20-tick cap.
                final float elapsed = (float) (short) deathTicks + partialTick;
                final float factor = 1F - 500F / (elapsed + 500F);
                fov /= factor + factor + 1F;
            }
        }
        return Math.clamp(fov, 5F, 130F);
    }

}
