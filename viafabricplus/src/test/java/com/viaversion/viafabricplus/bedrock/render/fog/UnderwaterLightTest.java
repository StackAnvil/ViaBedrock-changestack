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

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.LightLayer;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UnderwaterLightTest {

    private static final Vector3f TAIGA_WATER = new Vector3f(0x28 / 255F, 0x70 / 255F, 0x82 / 255F);

    @Test
    void settledDaylightBrightensTaigaWaterLikeTheNativeShaderColor() {
        final var light = settle(15, 0);
        // A gdb trace of the 1.26.60.5 client at noon underwater read (0.2398, 0.6715, 0.7794) at +0x424.
        final var color = light.brighten(new Vector3f(TAIGA_WATER));
        assertEquals(0.2398F, color.x, 0.0005F);
        assertEquals(0.6715F, color.y, 0.0005F);
        assertEquals(0.7794F, color.z, 0.0005F);
    }

    @Test
    void nightSkyDarkeningLeavesTheColorNearlyUnchanged() {
        // At midnight the client read sky darkening 11 and settled at vision 0.0769.
        final var color = settle(15, 11).brighten(new Vector3f(TAIGA_WATER));
        assertEquals(0.1569F * 1.0407F, color.x, 0.0005F);
    }

    @Test
    void midnightChannelLightMatchesTheTracedNativeFogColor() {
        // 1.26.60.5 at midnight in a channel with raw light 10: 0x14538ffe0 read vision 0.051282 and smoothed light
        // 0.769231, then turned the dimmed (0.058824, 0.296079, 0.474510) into (0.060661, 0.305327, 0.489332).
        final var color = settle(10, 11).brighten(new Vector3f(0.058824F, 0.296079F, 0.474510F));
        assertEquals(0.060661F, color.x, 0.00005F);
        assertEquals(0.305327F, color.y, 0.00005F);
        assertEquals(0.489332F, color.z, 0.00005F);
    }

    @Test
    void theFirstUnderwaterFrameBarelyBrightens() {
        final var light = new UnderwaterLight();
        light.advance(15, 0);
        assertEquals(TAIGA_WATER.x * 1.00888F, light.brighten(new Vector3f(TAIGA_WATER)).x, 0.0002F);
    }

    @Test
    void blockLightAtTheCameraDoesNotBrightenSealedWater() {
        // Paired 1.26.60.5 Fancy frames in a roofed water box lit by glowstone stay nearly unchanged from noon to
        // midnight, as with the minimum sample of 2. The sky byte is 0 there while block light reaches 8.
        final BlockAndLightGetter level = (BlockAndLightGetter) Proxy.newProxyInstance(
            BlockAndLightGetter.class.getClassLoader(), new Class<?>[]{BlockAndLightGetter.class},
            (_, method, arguments) -> switch (method.getName()) {
                case "getBrightness" -> arguments[0] == LightLayer.SKY ? 0 : 8;
                case "getRawBrightness" -> 8;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        final var light = new UnderwaterLight();
        for (int frame = 0; frame < 400; frame++) {
            light.advance(level, BlockPos.ZERO, 0);
        }
        assertEquals(2F / 15F, light.vision(), 0.0001F);
    }

    private static UnderwaterLight settle(final int light, final int skyDarken) {
        final var underwater = new UnderwaterLight();
        for (int frame = 0; frame < 400; frame++) {
            underwater.advance(light, skyDarken);
        }
        return underwater;
    }

}
