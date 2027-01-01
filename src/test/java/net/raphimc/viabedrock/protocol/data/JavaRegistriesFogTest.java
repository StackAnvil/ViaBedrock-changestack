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
package net.raphimc.viabedrock.protocol.data;

import java.util.Map;
import com.viaversion.nbt.tag.CompoundTag;
import net.pistonmaster.stackanvil.environment.FogState;
import net.raphimc.viabedrock.api.resourcepack.definition.FogDefinitions.FogDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class JavaRegistriesFogTest {

    @Test
    void waterOnlyBiomeRetainsRelativeAirAndOverridesFixedUnderwaterVisibility() {
        final var air = new FogState.Distance(-.1F, .75F, 0x112233, true);
        final var water = new FogState.Distance(1, 8, 0, false);
        final var biome = new FogDefinition("test:lake", Map.of("water", 0), Map.of("water", water));
        final var defaults = Map.of("air", air, "water", new FogState.Distance(0, 15, 0x44AFF5, false));
        final var attributes = new CompoundTag();
        JavaRegistries.applyStockFog(attributes, biome, null, defaults, 160);
        assertEquals(0x112233, attributes.getInt("minecraft:visual/fog_color"));
        assertEquals(-16F, attributes.getFloat("minecraft:visual/fog_start_distance"));
        assertEquals(120F, attributes.getFloat("minecraft:visual/fog_end_distance"));
        assertEquals(0, attributes.getInt("minecraft:visual/water_fog_color", -1));
        assertEquals(1F, attributes.getFloat("minecraft:visual/water_fog_start_distance"));
        assertEquals(8F, attributes.getFloat("minecraft:visual/water_fog_end_distance"));
    }

    @Test
    void colorOnlyDefaultPreservesWaterDistanceWithoutViewSettings() {
        final var attributes = new CompoundTag();
        final var pack = new FogDefinition("test:default", Map.of("water", 0x334455), Map.of());
        JavaRegistries.applyStockFog(attributes, null, pack, Map.of(
                "air", new FogState.Distance(.92F, 1, 0xABD2FF, true),
                "water", new FogState.Distance(0, 15, 0x44AFF5, false)), 0);
        assertEquals(0x334455, attributes.getInt("minecraft:visual/water_fog_color"));
        assertEquals(15F, attributes.getFloat("minecraft:visual/water_fog_end_distance"));
        assertFalse(attributes.contains("minecraft:visual/fog_end_distance"));
    }

    @Test
    void explicitBiomeAirOverridesPackDefaultIncludingBlack() {
        final var packDefault = new FogDefinition("minecraft:fog_default", Map.of("air", 0x112233), Map.of());
        assertEquals(0, JavaRegistries.getAirFogColor(new FogDefinition("biome", Map.of("air", 0), Map.of()), packDefault));
        assertEquals(0x987654, JavaRegistries.getAirFogColor(new FogDefinition("biome", Map.of("air", 0x987654), Map.of()), packDefault));
    }

    @Test
    void missingBiomeAirInheritsEffectivePackDefaultBeforeNativeFallback() {
        final var waterOnly = new FogDefinition("biome", Map.of("water", 0x556677), Map.of());
        final var packDefault = new FogDefinition("minecraft:fog_default", Map.of("air", 0x123456), Map.of());
        assertEquals(0x123456, JavaRegistries.getAirFogColor(waterOnly, packDefault));
        assertEquals(0x123456, JavaRegistries.getAirFogColor(null, packDefault));
        assertEquals(0xABD2FF, JavaRegistries.getAirFogColor(waterOnly, null));
        assertEquals(0xABD2FF, JavaRegistries.getAirFogColor(waterOnly, new FogDefinition("minecraft:fog_default", Map.of("water", 0x778899), Map.of())));
        assertEquals(0xABD2FF, JavaRegistries.getAirFogColor(null, null));
    }

}
