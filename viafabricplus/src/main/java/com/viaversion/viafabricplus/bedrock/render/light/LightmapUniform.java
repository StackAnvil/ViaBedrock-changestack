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

import net.pistonmaster.stackanvil.environment.BedrockLightmapParameters;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;

import java.nio.ByteBuffer;

final class LightmapUniform {

    public static final int UNIFORM_SIZE = new Std140SizeCalculator()
        .putVec4().putVec4().putVec4().putVec4().putVec4()
        .putVec4().putVec4().get();

    private LightmapUniform() {
    }

    static void write(final BedrockLightmapParameters parameters, final ByteBuffer buffer) {
        final Std140Builder builder = Std140Builder.intoBuffer(buffer);
        putColor(builder, parameters.skyColor());
        for (int index = 0; index < 16; index++) {
            builder.putFloat(parameters.levels().at(index));
        }
        builder.putFloat(parameters.skyFactor()).putFloat(parameters.gammaFactor()).putFloat(parameters.darknessPulse()).putFloat(parameters.nightVision());
        builder.putFloat(parameters.neutralSky() ? 1F : 0F).putFloat(parameters.end() ? 1F : 0F).putFloat(parameters.endFlash()).putFloat(parameters.underwater());
    }

    private static void putColor(final Std140Builder builder, final BedrockLightmapParameters.Color color) {
        builder.putFloat(color.red()).putFloat(color.green()).putFloat(color.blue()).putFloat(color.alpha());
    }

}
