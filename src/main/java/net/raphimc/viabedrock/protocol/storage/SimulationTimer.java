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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;

public final class SimulationTimer implements StorableObject {

    private static final float NORMAL_TICK_RATE = 20F;

    private float scale = 1F;
    private boolean paused;
    private int lastUpdateTick;
    private int frozenTicks;

    // Java continues to send player input while the level is frozen. Exclude those ticks from the world clock.
    public int simulationTick(final int clientTick) {
        return (this.isFrozen() ? this.lastUpdateTick : clientTick) - this.frozenTicks;
    }

    private void advance(final int clientTick) {
        if (this.isFrozen()) {
            this.frozenTicks += clientTick - this.lastUpdateTick;
        }
        this.lastUpdateTick = clientTick;
    }

    public void setPaused(final boolean paused, final int clientTick) {
        this.advance(clientTick);
        this.paused = paused;
    }

    public void scale(final float factor, final int clientTick) {
        this.advance(clientTick);
        // A unit factor resets the clock even after a zero multiplier.
        final float product = factor == 1F ? 1F : this.scale * factor;
        this.scale = Float.isNaN(product) ? 0F : Math.clamp(product, 0F, 10F);
    }

    public float tickRate() {
        // Java accepts rates of at least one tick per second. Freeze a stopped clock separately.
        return this.scale == 0F ? NORMAL_TICK_RATE : Math.max(1F, NORMAL_TICK_RATE * this.scale);
    }

    public boolean isFrozen() {
        return this.paused || this.scale == 0F;
    }

}
