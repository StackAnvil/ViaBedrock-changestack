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
package com.viaversion.viafabricplus.bedrock.render.compat.iris;

import com.viaversion.viafabricplus.bedrock.render.BedrockShaderAlpha;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderTint;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPattern;
import org.lwjgl.opengl.GL46C;

/** Locations belong to one program; values belong to each pipeline bind. */
public final class BedrockIrisAlphaUniforms {

    private final int enabled;
    private final int playerFade;
    private final int reference;
    private final int sampler;
    private final int opaque;
    private final int masked;
    private final int maskSampler;
    private final int tintEnabled;
    private final int tint;
    private final int patternCount;
    private final int patternColors;
    private final int patternUv;
    private final int patternSampler;

    public BedrockIrisAlphaUniforms(final int program) {
        this.enabled = GL46C.glGetUniformLocation(program, BedrockIrisAlpha.ENABLED);
        this.playerFade = GL46C.glGetUniformLocation(program, BedrockIrisAlpha.PLAYER_FADE);
        this.reference = GL46C.glGetUniformLocation(program, BedrockIrisAlpha.REFERENCE);
        this.sampler = GL46C.glGetUniformLocation(program, BedrockIrisAlpha.SAMPLER);
        this.opaque = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.OPAQUE);
        this.masked = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.ENABLED);
        this.maskSampler = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.SAMPLER);
        this.tintEnabled = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.TINT_ENABLED);
        this.tint = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.TINT);
        this.patternCount = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.PATTERN_COUNT);
        this.patternColors = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.PATTERN_COLORS + "[0]");
        this.patternUv = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.PATTERN_UV + "[0]");
        this.patternSampler = GL46C.glGetUniformLocation(program, BedrockIrisMaskedTexture.PATTERN_SAMPLER);
    }

    /** Call after Iris updates uniforms and samplers, while this program is current. */
    public void bind() {
        final float nativeReference = BedrockShaderAlpha.reference(Float.NaN);
        GL46C.glUniform1i(this.enabled, Float.isNaN(nativeReference) ? 0 : 1);
        GL46C.glUniform1i(this.playerFade, BedrockShaderAlpha.playerFade() ? 1 : 0);
        GL46C.glUniform1f(this.reference, Float.isNaN(nativeReference) ? 0F : nativeReference);
        GL46C.glUniform1i(this.opaque, nativeReference == BedrockShaderAlpha.OPAQUE_REFERENCE ? 1 : 0);
        // A pack may replace gtexture. This separate sampler always reads the actor's unit zero.
        GL46C.glUniform1i(this.sampler, 0);
        GL46C.glUniform1i(this.masked, BedrockShaderAlpha.masked() ? 1 : 0);
        GL46C.glUniform1i(this.maskSampler, BedrockIrisMaskedTexture.UNIT);
        GL46C.glUniform1i(this.patternSampler, BedrockIrisMaskedTexture.PATTERN_UNIT);
        final var pattern = BedrockShaderPattern.current();
        GL46C.glUniform1i(this.patternCount, pattern == null ? 0 : pattern.layers().size());
        if (pattern != null) {
            final float[] colors = new float[pattern.layers().size() * 4];
            final float[] uv = new float[colors.length];
            for (int i = 0; i < pattern.layers().size(); i++) {
                final var layer = pattern.layers().get(i);
                colors[i * 4] = layer.red();
                colors[i * 4 + 1] = layer.green();
                colors[i * 4 + 2] = layer.blue();
                colors[i * 4 + 3] = layer.alpha();
                uv[i * 4] = layer.offsetU();
                uv[i * 4 + 1] = layer.offsetV();
                uv[i * 4 + 2] = layer.scaleU();
                uv[i * 4 + 3] = layer.scaleV();
            }
            GL46C.glUniform4fv(this.patternColors, colors);
            GL46C.glUniform4fv(this.patternUv, uv);
        }
        final var tint = BedrockShaderTint.current();
        GL46C.glUniform1i(this.tintEnabled, tint == null ? 0 : 1);
        if (tint != null) {
            GL46C.glUniform4f(this.tint, tint.red(), tint.green(), tint.blue(), tint.alpha());
        }
    }

}
