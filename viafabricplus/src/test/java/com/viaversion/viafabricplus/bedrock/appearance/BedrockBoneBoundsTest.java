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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.value.ObjectProperty;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockBoneBoundsTest {

    @Test
    void includesThePivotAndInvertsVerticalAxisAfterInflation() {
        final var bounds = BedrockBoneBounds.read(JsonParser.parseString("""
            {"minecraft:geometry":[{"bones":[
              {"name":"Leg1A","cubes":[{"origin":[1,0,7],"size":[4,11,4],"inflate":0.5}]},
              {"name":"Empty"},
              {"name":"Head","cubes":[{"origin":[-2,16,-11],"size":[4,12,7],"inflate":1}]}
            ]}]}
            """).getAsJsonObject());
        assertEquals(2, bounds.size());
        assertNull(bounds.get("empty"));
        final var leg = bounds.get("leg1a");
        assertEquals(0F, component(leg, "min", "x"));
        assertEquals(-11.5F, component(leg, "min", "y"));
        assertEquals(0F, component(leg, "min", "z"));
        assertEquals(5.5F, component(leg, "max", "x"));
        assertEquals(0.5F, component(leg, "max", "y"));
        assertEquals(11.5F, component(leg, "max", "z"));
        assertEquals(-3F, component(bounds.get("head"), "min", "x"));
        assertEquals(-29F, component(bounds.get("head"), "min", "y"));
        assertEquals(3F, component(bounds.get("head"), "max", "x"));
        assertEquals(0F, component(bounds.get("head"), "max", "y"));
    }

    @Test
    void ignoresMalformedGeometryInsteadOfFailingTheActor() {
        assertTrue(BedrockBoneBounds.read(JsonParser.parseString("{}").getAsJsonObject()).isEmpty());
        assertTrue(BedrockBoneBounds.read(JsonParser.parseString("""
            {"minecraft:geometry":[{"bones":[{"name":"bad","cubes":[{"origin":[0,1],"size":[1,2,3]}]}]}]}
            """).getAsJsonObject()).isEmpty());
    }

    private static float component(final MutableObjectBinding bounds, final String vector, final String axis) {
        final ObjectProperty property = bounds.getProperty(vector);
        assertNotNull(property);
        final ObjectProperty component = ((MutableObjectBinding) property.value()).getProperty(axis);
        assertNotNull(component);
        return ((Value) component.value()).getAsNumber();
    }

    @Test
    void keepsNonAsciiBonesDistinctWhenFoldingAsciiNames() {
        final var bounds = BedrockBoneBounds.read(JsonParser.parseString("""
                {"minecraft:geometry":[{"bones":[
                  {"name":"ARM_É","cubes":[{"origin":[0,0,0],"size":[3,1,1]}]},
                  {"name":"Arm_é","cubes":[{"origin":[0,0,0],"size":[7,1,1]}]}]}]}
                """).getAsJsonObject());
        assertEquals(2, bounds.size());
        assertEquals(3F, component(bounds.get("arm_É"), "max", "x"));
        assertEquals(7F, component(bounds.get("arm_é"), "max", "x"));
    }

}
