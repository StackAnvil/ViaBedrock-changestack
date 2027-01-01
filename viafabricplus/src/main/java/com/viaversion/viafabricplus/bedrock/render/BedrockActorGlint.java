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

import com.mojang.blaze3d.buffers.Std140Builder;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.DynamicGpuDataStorage;

/** Immutable native glint constants for one prepared draw, without an assumed engine clock. */
public record BedrockActorGlint(float firstOffset, float secondOffset, float firstAngle, float secondAngle,
        float scaleU, float scaleV, float red, float green, float blue, float alpha,
        float tileRed, float tileGreen, float tileBlue, float tileAlpha) implements DynamicGpuDataStorage.DynamicGpuData {

    public static final int UNIFORM_SIZE = 64;

    /** Samples the target's clock wrapper; frame time and user options remain caller-owned inputs. */
    public static BedrockActorGlint sample(final float frameTimeSeconds, final float speed, final float strength,
            final float scaleU, final float scaleV, final float tileRed, final float tileGreen,
            final float tileBlue, final float tileAlpha) {
        final int time = nativeInteger((float) nativeInteger(frameTimeSeconds * 1000F) * speed);
        return new BedrockActorGlint((time % 1375) / -1375F / scaleU, (time % 3750) / 3750F / scaleU,
                -20F * 0.017453292F, 80F * 0.017453292F, scaleU, scaleV,
                0.38F * strength, 0.19F * strength, 0.608F * strength, 1F,
                tileRed, tileGreen, tileBlue, tileAlpha);
    }

    private static int nativeInteger(final float value) {
        // Native truncating SSE conversion returns INT_MIN for invalid or overflowing input.
        return !Float.isFinite(value) || value >= 0x1p31F || value < -0x1p31F ? Integer.MIN_VALUE : (int) value;
    }

    @Override
    public void write(final ByteBuffer buffer) {
        Std140Builder.intoBuffer(buffer)
                .putVec4(this.firstOffset, this.secondOffset, this.firstAngle, this.secondAngle)
                .putVec4(this.scaleU, this.scaleV, 0F, 0F)
                .putVec4(this.red, this.green, this.blue, this.alpha)
                .putVec4(this.tileRed, this.tileGreen, this.tileBlue, this.tileAlpha);
    }

}
