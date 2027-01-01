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

import net.pistonmaster.stackanvil.animation.WalkingDistance;

/** Native walking distance, independent of Java's local hand bob and limb swing. */
public final class BedrockWalkingAnimation {

    final BedrockViewBobbing viewBobbing = new BedrockViewBobbing();
    private final WalkingDistance walking = new WalkingDistance();

    public void tick(final float deltaX, final float deltaZ) {
        this.walking.tick(deltaX, deltaZ);
    }

    public void tickView(final float velocityX, final float velocityY, final float velocityZ, final boolean onGround,
                         final boolean swimming, final boolean alive, final boolean riding) {
        this.viewBobbing.tick(velocityX, velocityY, velocityZ, onGround, swimming, alive, riding);
    }

    public float sample(final float frameAlpha) {
        return this.walking.sample(frameAlpha);
    }

    static float sample(final float distance, final float previousDistance, final float frameAlpha) {
        return WalkingDistance.sample(distance, previousDistance, frameAlpha);
    }

    public interface Provider {
        BedrockWalkingAnimation bedrockWalkingAnimation();
    }

}
