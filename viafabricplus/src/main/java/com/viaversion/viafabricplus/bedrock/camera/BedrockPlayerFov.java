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

/** Ordinary player FOV modifier from Bedrock 1.26.60.5. */
public final class BedrockPlayerFov {

    private BedrockPlayerFov() {
    }

    /** A negative Slowness amplifier means the effect is absent. */
    public static float modifier(final boolean effects, final boolean flying, final float movementSpeed,
                                 final float walkingSpeed, final int slownessAmplifier, final float swimMultiplier,
                                 final boolean usingBow, final int useTicks, final boolean scoping) {
        float modifier = 1F;
        if (effects) {
            if (flying) {
                modifier = 1.1F;
            }
            // Keep the native float order and zero-speed division. Projection clamps the final degrees,
            // while the modifier history must retain extreme values for later interpolation.
            modifier *= slownessAmplifier < 0
                    ? ((movementSpeed / walkingSpeed) * 1.2F + 1F) * .5F
                    : Math.max(.01F, slownessAmplifier * -.1F + 1F);
            if (swimMultiplier > 1F) {
                modifier *= 1.1F;
            }
            if (usingBow) {
                final float charge = useTicks / 20F;
                final float squared = charge * charge;
                modifier *= squared > 1F ? .85F : Math.max(squared, 0F) * -.15F + 1F;
            }
        }
        // Native scoping overrides the ordinary modifier even when gameplay FOV is disabled.
        return scoping ? .1F : modifier;
    }

}
