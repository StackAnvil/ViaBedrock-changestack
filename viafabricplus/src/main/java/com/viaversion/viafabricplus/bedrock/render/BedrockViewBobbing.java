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

import net.pistonmaster.cubeconverter.molang.BedrockTrigonometry;
import org.joml.Matrix4f;

/** Bedrock 1.26.51 PlayerBob and Mob tilt, sampled independently of Java's bob. */
final class BedrockViewBobbing {

    private float bob;
    private float previousBob;
    private float tilt;
    private float previousTilt;

    void tick(final float velocityX, final float velocityY, final float velocityZ, final boolean onGround,
              final boolean swimming, final boolean alive, final boolean riding) {
        this.previousBob = this.bob;
        float target = 0;
        if (onGround && !swimming && alive) {
            final float speed = (float) Math.sqrt(velocityX * velocityX + velocityZ * velocityZ);
            target = speed <= 0.1F ? speed : 0.1F;
        }
        this.bob += (target - this.bob) * 0.08F;
        if (riding) {
            this.previousBob = this.bob;
            this.bob = 0;
        }
        this.previousTilt = this.tilt;
        final float targetTilt = !onGround && alive ? (float) Math.atan(velocityY * -0.2F) * 15F : 0;
        this.tilt += (targetTilt - this.tilt) * 0.4F;
    }

    Matrix4f matrix(final float walkingDistance, final float frameAlpha) {
        return transform(new Matrix4f(), walkingDistance,
                (this.bob - this.previousBob) * frameAlpha + this.previousBob,
                (this.tilt - this.previousTilt) * frameAlpha + this.previousTilt);
    }

    static Matrix4f transform(final Matrix4f matrix, final float walkingDistance, final float bob, final float tilt) {
        final float phase = -walkingDistance * (float) Math.PI;
        final float sine = BedrockTrigonometry.sine(phase);
        final float radians = (float) Math.PI / 180F;
        return matrix.translate(sine * bob * 0.65F, -Math.abs(BedrockTrigonometry.cosine(phase) * bob), 0)
                .rotateZ(sine * bob * 3F * radians)
                .rotateX(Math.abs(bob * BedrockTrigonometry.cosine(phase - 0.2F)) * 5F * radians)
                .rotateX(tilt * radians);
    }

}
