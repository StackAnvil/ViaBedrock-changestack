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
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class BedrockLightmapParametersTest {

    @Test
    void uniformSnapshotOwnsItsTableAndPacksWithoutChangingChannelOrder() {
        final float[] levels = new float[16];
        for (int index = 0; index < 16; index++) {
            levels[index] = index / 15F;
        }
        final var parameters = new BedrockLightmapParameters(new BedrockLightmapParameters.Levels(levels),
            new BedrockLightmapParameters.Color(0.7F, 0.2F, 0.1F, 0.8F), 0.9F, 0.6F, 0.3F, 0.4F, true, true, 0.25F, 0.15F);
        final var sameInputs = new BedrockLightmapParameters(new BedrockLightmapParameters.Levels(levels.clone()),
            parameters.skyColor(), parameters.skyFactor(), parameters.gammaFactor(), parameters.darknessPulse(), parameters.nightVision(), parameters.neutralSky(),
            parameters.end(), parameters.endFlash(), parameters.underwater());
        assertEquals(parameters, sameInputs);
        assertNotEquals(parameters, new BedrockLightmapParameters(parameters.levels(), parameters.skyColor(),
            parameters.skyFactor(), parameters.gammaFactor(), parameters.darknessPulse() + 0.01F, parameters.nightVision(), parameters.neutralSky(),
            parameters.end(), parameters.endFlash(), parameters.underwater()));
        levels[12] = 0F;
        final ByteBuffer buffer = ByteBuffer.allocateDirect(LightmapUniform.UNIFORM_SIZE).order(ByteOrder.nativeOrder());
        LightmapUniform.write(parameters, buffer);
        assertEquals(112, LightmapUniform.UNIFORM_SIZE);
        assertEquals(0.7F, buffer.getFloat(0));
        assertEquals(0.8F, buffer.getFloat(12));
        for (int index = 0; index < 16; index++) {
            assertEquals(index / 15F, buffer.getFloat(16 + index * Float.BYTES));
        }
        assertEquals(0.9F, buffer.getFloat(80));
        assertEquals(0.6F, buffer.getFloat(84));
        assertEquals(0.3F, buffer.getFloat(88));
        assertEquals(0.4F, buffer.getFloat(92));
        assertEquals(1F, buffer.getFloat(96));
        assertEquals(1F, buffer.getFloat(100));
        assertEquals(0.25F, buffer.getFloat(104));
        assertEquals(0.15F, buffer.getFloat(108));
    }

}
