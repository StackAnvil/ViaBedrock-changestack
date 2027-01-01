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

import net.pistonmaster.stackanvil.environment.FogSetting;
import net.pistonmaster.stackanvil.environment.FogStack;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.material.FogType;
import net.pistonmaster.stackanvil.environment.FogState;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockFogTest {

    @Test
    void overworldFogUsesNativeDayNightModulationBeforeVisionEffects() {
        final var day = BedrockFog.color(rgb(0x204060), Dimension.OVERWORLD, 6000);
        assertEquals(0.1254902035F, day.x(), 0.000001F);
        assertEquals(0.2509804070F, day.y(), 0.000001F);
        assertEquals(0.3764707744F, day.z(), 0.000001F);
        final var night = BedrockFog.color(rgb(0x204060), Dimension.OVERWORLD, 18000);
        assertEquals(0.0075294119F, night.x(), 0.000001F);
        assertEquals(0.0150588239F, night.y(), 0.000001F);
        assertEquals(0.0338823721F, night.z(), 0.000001F);
        final var dusk = BedrockFog.color(rgb(0x204060), Dimension.OVERWORLD, 13000);
        assertEquals(0.0522189364F, dusk.x(), 0.00001F);
        assertEquals(0.1044378728F, dusk.y(), 0.00001F);
        assertEquals(0.1636722237F, dusk.z(), 0.00001F);
        for (final Dimension dimension : new Dimension[]{Dimension.NETHER, Dimension.END}) {
            assertEquals(day, BedrockFog.color(rgb(0x204060), dimension, 18000));
        }
    }

    @Test
    void waterAndLavaFogKeepTheirColorAtMidnight() {
        // Native draws dimmed lava fog as (76, 13, 0) at noon and at midnight.
        for (final String medium : new String[]{"water", "lava", "lava_resistance"}) {
            final var color = BedrockFog.mediumColor(new Vector3f(0.3F, 0.05F, 0F), Dimension.OVERWORLD, medium, 18000);
            assertEquals(new Vector3f(0.3F, 0.05F, 0F), color);
        }
        for (final String medium : new String[]{"air", "weather", "powder_snow"}) {
            assertEquals(BedrockFog.color(rgb(0x204060), Dimension.OVERWORLD, 18000),
                BedrockFog.mediumColor(rgb(0x204060), Dimension.OVERWORLD, medium, 18000));
        }
    }

    @Test
    void sunsetFogWarmsWhenLookingTowardTheSunAndFadesInRain() {
        final var base = new Vector3f(0.2F, 0.4F, 0.6F);
        final var west = new Vector3f(base);
        BedrockFog.applySunrise(west, 0.25F, -1F, 0F, 0F);
        assertEquals(0.65F, west.x(), 1.0E-5F);
        assertEquals(0.175F, west.y(), 1.0E-5F);
        assertEquals(0F, west.z(), 1.0E-5F);

        final var east = new Vector3f(base);
        BedrockFog.applySunrise(east, 0.25F, 1F, 0F, 0F);
        assertEquals(base, east);

        final var rainyWest = new Vector3f(base);
        BedrockFog.applySunrise(rainyWest, 0.25F, -1F, 0F, 0.5F);
        assertEquals(0.425F, rainyWest.x(), 1.0E-5F);
        assertEquals(0.2875F, rainyWest.y(), 1.0E-5F);
        assertEquals(0.3F, rainyWest.z(), 1.0E-5F);
    }

    @Test
    void nightFogKeepsItsBaseColorInEveryDirection() {
        final var base = new Vector3f(0.2F, 0.4F, 0.6F);
        final var towardSun = new Vector3f(base);
        BedrockFog.applySunrise(towardSun, 0.5F, 0F, -1F, 0F);
        assertEquals(base, towardSun);
    }

    @Test
    void cameraMediumFollowsNativeFluidOrderFireResistanceAndWeather() {
        for (final Dimension dimension : Dimension.values()) {
            assertEquals("air", BedrockFog.medium(dimension, FogType.NONE, false, false, 0, 0));
            assertEquals("weather", BedrockFog.medium(dimension, FogType.NONE, false, false, 0.5F, 0));
            // The native weight uses rain only, so thunder alone leaves the air medium in place.
            assertEquals("air", BedrockFog.medium(dimension, FogType.NONE, false, false, 0, 0.5F));
            assertEquals("water", BedrockFog.medium(dimension, FogType.WATER, true, false, 1, 1));
            assertEquals("lava", BedrockFog.medium(dimension, FogType.LAVA, false, false, 1, 1));
            // Fire resistance swaps the lava distances for the lava_resistance ones; it does not change other media.
            assertEquals("lava_resistance", BedrockFog.medium(dimension, FogType.LAVA, false, true, 1, 1));
            assertEquals("water", BedrockFog.medium(dimension, FogType.WATER, false, true, 0, 0));
            assertEquals("powder_snow", BedrockFog.medium(dimension, FogType.POWDER_SNOW, false, false, 1, 1));
            // Spectators see through lava and powder snow, but not water.
            assertEquals("air", BedrockFog.medium(dimension, FogType.LAVA, true, false, 0, 0));
            assertEquals("air", BedrockFog.medium(dimension, FogType.POWDER_SNOW, true, false, 0, 0));
        }
        assertNull(BedrockFog.medium(null, FogType.WATER, false, false, 0, 0));
    }

    @Test
    void nativeWeatherWeightSmoothsRainAcrossWetBiomeSamples() {
        // Writer 0x145ad0a70: w' = 0.99 w + 0.01 clamp(0.1 * rain * wetSamples, 0, 1).
        assertEquals(0F, BedrockFog.weatherWeight(0F, 0F, 27));
        assertEquals(0F, BedrockFog.weatherWeight(0F, 1F, 0));
        assertEquals(0.005F, BedrockFog.weatherWeight(0F, 1F, 5), 1.0E-7F);
        assertEquals(0.01F, BedrockFog.weatherWeight(0F, 1F, 27), 1.0E-7F);
        assertEquals(0.01F, BedrockFog.weatherWeight(0F, 2F, 27), 1.0E-7F);
        assertEquals(0.495F, BedrockFog.weatherWeight(0.5F, 0F, 27), 1.0E-6F);
    }

    @Test
    void weatherFogBlendsTheNativeAirAndWeatherSettings() {
        final var air = new FogSetting(0.1F, 0.2F, 0.3F, 10F, 100F);
        final var weather = new FogSetting(0.5F, 0.6F, 0.7F, 20F, 80F);
        assertEquals(air, BedrockFog.weatherBlend(air, weather, 0F));
        assertEquals(weather, BedrockFog.weatherBlend(air, weather, 1F));
        final var half = BedrockFog.weatherBlend(air, weather, 0.5F);
        assertEquals(0.3F, half.red(), 1.0E-6F);
        assertEquals(0.4F, half.green(), 1.0E-6F);
        assertEquals(0.5F, half.blue(), 1.0E-6F);
        assertEquals(15F, half.start(), 1.0E-6F);
        assertEquals(90F, half.end(), 1.0E-6F);
    }

    @Test
    void submergedCameraShortensTheFogDistanceThatScalesAndCapsFog() {
        // Fog distance -> submerged distance: distance - (clamp(distance / 2, 48, 160) - 36).
        final Map<Float, Float> observed = Map.of(30F, 18F, 72F, 60F, 176F, 124F, 496F, 372F);
        for (final var entry : observed.entrySet()) {
            assertEquals(entry.getValue(), BedrockFog.submergedDistance(entry.getKey()));
        }
        final var state = new FogState(List.of(), Map.of(), Map.of("water", new FogState.Distance(0, 1, 0x44AFF5, true)));
        final float submerged = BedrockFog.submergedDistance(BedrockFog.fogDistance(192));
        final var water = FogStack.resolve(state, "water", List.of(), submerged);
        assertEquals(new BedrockFog.Range(0, 124), BedrockFog.range(Dimension.OVERWORLD, false, water, submerged));
        final var fixed = FogStack.resolve(new FogState(List.of(), Map.of(),
            Map.of("water", new FogState.Distance(100, 200, 0, false))), "water", List.of(), submerged);
        // The start limit is 124 - clamp((124 - 40) / 2, 4, 96) = 82.
        assertEquals(new BedrockFog.Range(82, 124), BedrockFog.range(Dimension.OVERWORLD, false, fixed, submerged));
    }

    @Test
    void livingEndDragonCapsDistanceWithOrWithoutFogCommands() {
        // A 5-chunk view leaves 72 fog blocks, below the dragon's 100-block end.
        for (final var observed : Map.of(80F, 72F, 192F, 100F).entrySet()) {
            final float renderDistance = observed.getKey();
            final var expected = new BedrockFog.Range(0, observed.getValue());
            assertEquals(expected, BedrockFog.range(Dimension.END, true, null, BedrockFog.fogDistance(renderDistance)));
            for (final var command : new FogState.Distance[]{
                new FogState.Distance(0, 16, 0xFFFFFF, false),
                new FogState.Distance(0, 128, 0xFF0000, false),
                new FogState.Distance(-0.25F, 0.75F, 0, true)
            }) {
                assertEquals(expected, BedrockFog.range(Dimension.END, true, setting(command, renderDistance), BedrockFog.fogDistance(renderDistance)));
            }
            assertNull(BedrockFog.range(Dimension.END, false, null, BedrockFog.fogDistance(renderDistance)));
        }
    }

    @Test
    void fogSettingsScaleByAndStayWithinTheNativeFogDistance() {
        final var relative = new FogState.Distance(0.5F, 1, 0, true);
        final var farFixed = new FogState.Distance(300, 1024, 0, false);
        final var nearFixed = new FogState.Distance(0, 32, 0, false);
        // Render distance in blocks -> {relative, far fixed} ranges; margins are 1/16, 8 and 16 blocks.
        final Map<Float, BedrockFog.Range[]> observed = Map.of(
            32F, new BedrockFog.Range[]{new BedrockFog.Range(15, 30), new BedrockFog.Range(26, 30)},
            64F, new BedrockFog.Range[]{new BedrockFog.Range(30, 60), new BedrockFog.Range(50, 60)},
            80F, new BedrockFog.Range[]{new BedrockFog.Range(36, 72), new BedrockFog.Range(56, 72)},
            192F, new BedrockFog.Range[]{new BedrockFog.Range(88, 176), new BedrockFog.Range(108, 176)},
            512F, new BedrockFog.Range[]{new BedrockFog.Range(248, 496), new BedrockFog.Range(300, 496)});
        for (final var entry : observed.entrySet()) {
            final float renderDistance = entry.getKey();
            final float distance = BedrockFog.fogDistance(renderDistance);
            assertEquals(entry.getValue()[0], BedrockFog.range(Dimension.OVERWORLD, false, setting(relative, renderDistance), distance));
            assertEquals(entry.getValue()[1], BedrockFog.range(Dimension.OVERWORLD, false, setting(farFixed, renderDistance), distance));
            assertEquals(new BedrockFog.Range(0, Math.min(32, entry.getValue()[1].end())),
                BedrockFog.range(Dimension.END, false, setting(nearFixed, renderDistance), distance));
        }
    }

    @Test
    void dragonOverrideDoesNotEscapeTheEndOrAnAcceptedNativeContext() {
        final var command = setting(new FogState.Distance(0, 16, 0, false), 192);
        final float distance = BedrockFog.fogDistance(192);
        assertNull(BedrockFog.range(null, true, command, distance));
        for (final Dimension dimension : new Dimension[]{Dimension.OVERWORLD, Dimension.NETHER}) {
            assertNull(BedrockFog.range(dimension, true, null, distance));
            assertEquals(new BedrockFog.Range(0, 16), BedrockFog.range(dimension, true, command, distance));
        }
    }

    private static FogSetting setting(final FogState.Distance air, final float renderDistance) {
        final var state = new FogState(List.of(), Map.of(), Map.of("air", air));
        return FogStack.resolve(state, "air", List.of(), BedrockFog.fogDistance(renderDistance));
    }

    private static Vector3f rgb(final int color) {
        return new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F);
    }

}
