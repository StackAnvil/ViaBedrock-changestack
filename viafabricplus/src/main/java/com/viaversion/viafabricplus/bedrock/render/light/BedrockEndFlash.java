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
package com.viaversion.viafabricplus.bedrock.render.light;

import java.util.function.DoubleSupplier;

/**
 * The classic End flash schedule of Bedrock 1.26.60.5. The End dimension tick (0x14716c8b0) advances the state
 * that the End dimension constructor (0x14717cb40) allocates; the intensity getter is vfunc 0x14716ff20.
 */
public final class BedrockEndFlash {

    static final float MIN_FLASH_SECONDS = 1F;
    static final float MAX_FLASH_SECONDS = 5F;
    static final float MIN_PAUSE_SECONDS = 3F;
    static final float MAX_PAUSE_SECONDS = 10F;
    static final float DRAGON_DIVISOR = 3F;
    static final double SOUND_DISTANCE = 50D;
    private static final float TICKS_PER_SECOND = 20F;

    private final DoubleSupplier random;
    private float flashTicks;
    private float flashSeconds;
    private float pauseTicks;
    private float pauseSeconds;
    private float intensity;
    private float yawRadians;
    private float pitchDegrees;
    private boolean soundThisTick;

    public BedrockEndFlash(final DoubleSupplier random) {
        this.random = random;
        // The constructor draws the first pause length before the first flash length.
        this.pauseSeconds = this.between(MIN_PAUSE_SECONDS, MAX_PAUSE_SECONDS);
        this.flashSeconds = this.between(MIN_FLASH_SECONDS, MAX_FLASH_SECONDS);
    }

    /**
     * Advances one dimension tick. The End tick plays the flash sound before it advances the state, whenever no flash
     * tick has run yet (0x14716c98a), so the sound starts with the first lit tick. When a pause ends, the tick draws the
     * two angles that place that sound (0x14716d749..0x14716d793). The classic sky draws no flash quad.
     */
    public void tick() {
        this.soundThisTick = this.flashTicks == 0F;
        if (this.pauseTicks == 0F) {
            this.flashTicks++;
            // The classic renderer uses the sine branch; the other curve belongs to Vibrant Visuals (service +0x230).
            this.intensity = (float) Math.sin(Math.PI * (this.flashTicks / (this.flashSeconds * TICKS_PER_SECOND)));
            if (this.flashTicks >= this.flashSeconds * TICKS_PER_SECOND) {
                this.intensity = 0F;
                this.flashSeconds = this.between(MIN_FLASH_SECONDS, MAX_FLASH_SECONDS);
                this.pauseTicks++;
            }
            return;
        }
        this.pauseTicks++;
        if (this.pauseTicks < this.pauseSeconds * TICKS_PER_SECOND) {
            return;
        }
        this.pauseTicks = 0F;
        this.flashTicks = 0F;
        this.yawRadians = this.between((float) (-Math.PI / 2D), (float) (Math.PI / 2D));
        this.pitchDegrees = this.between(-90F, 90F);
        this.pauseSeconds = this.between(MIN_PAUSE_SECONDS, MAX_PAUSE_SECONDS);
    }

    /**
     * Returns the current intensity. The getter divides it by three while a living Ender Dragon is in the
     * dimension, and it does not interpolate between ticks.
     */
    public float intensity(final boolean dragon) {
        return dragon ? this.intensity / DRAGON_DIVISOR : this.intensity;
    }

    /** Returns true when this tick plays {@code ambient.weather.the_end_light_flash} (LevelSoundEvent 556). */
    public boolean soundThisTick() {
        return this.soundThisTick;
    }

    /**
     * Returns the sound's offset from the player, 50 blocks along the flash direction (0x14716c9de..0x14716cbff). The
     * native yaw adds the radian angle to its degree conversion before it rotates; the angles start at 0.
     */
    public double[] soundOffset() {
        final double yaw = Math.toRadians(Math.toDegrees(this.yawRadians) + this.yawRadians);
        final double pitch = Math.toRadians(this.pitchDegrees);
        return new double[]{
            -Math.cos(pitch) * Math.sin(yaw) * SOUND_DISTANCE,
                Math.cos(pitch) * Math.cos(yaw) * SOUND_DISTANCE,
                Math.sin(pitch) * SOUND_DISTANCE
        };
    }

    private float between(final float min, final float max) {
        return (float) ((max - min) * this.random.getAsDouble() + min);
    }

}
