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
package com.viaversion.viafabricplus.bedrock.render.fog;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.LightLayer;
import org.joml.Vector3f;

/**
 * Native brightens the rendered underwater fog color toward its brightest channel by the smoothed light at the
 * camera (0x14538ffe0, after the fog state at 0x145372970). The two smoothing steps run once per frame while the
 * camera is in water and keep their values between dives.
 */
final class UnderwaterLight {

    private float smoothed;
    private float vision;

    void reset() {
        this.smoothed = 0F;
        this.vision = 0F;
    }

    /**
     * Advances one frame from the light at the camera block. Native reads the brightness pair there (0x1432d0fd0)
     * and keeps only its sky byte, so block light near the camera does not raise the visibility.
     */
    void advance(final BlockAndLightGetter level, final BlockPos camera, final int skyDarken) {
        this.advance(level.getBrightness(LightLayer.SKY, camera), skyDarken);
    }

    /**
     * Advances one frame.
     *
     * @param skyLight the camera's raw sky light level, 0 to 15
     * @param skyDarken the level's sky darkening, 0 at noon and 11 at night
     */
    void advance(final int skyLight, final int skyDarken) {
        float sample = Math.max(skyLight, 2F);
        if (skyDarken > 1) {
            sample *= (skyDarken + 1F) / -13F + 1F;
        }
        this.smoothed = sample * 0.1F + this.smoothed * 0.9F;
        this.vision += (this.smoothed / 15F - this.vision) * 0.167446F;
    }

    /** The eased visibility at player +0x1060, which also brightens the light image under water. */
    float vision() {
        return this.vision;
    }

    /** Scales the color by {@code 1 + (1 / max(r, g, b, 1/255) - 1) * vision * 0.55}, clamped to 0..1. */
    Vector3f brighten(final Vector3f color) {
        final float brightest = Math.max(Math.max(Math.max(color.y, color.x), color.z), 1F / 255F);
        final float gain = (1F / brightest - 1F) * this.vision * 0.55F + 1F;
        return color.set(Math.clamp(color.x * gain, 0F, 1F), Math.clamp(color.y * gain, 0F, 1F),
            Math.clamp(color.z * gain, 0F, 1F));
    }

}
