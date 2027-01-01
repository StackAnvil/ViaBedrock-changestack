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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.libs.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;

import static net.raphimc.viabedrock.api.model.NativeHandItemState.Replacement.*;
import static org.junit.jupiter.api.Assertions.*;

class NativeHandItemStateTest {

    @Test
    void lowersThenCopiesTheReplacementAndRetainsThePreviousHeight() {
        final var first = NativeHandItemState.advance(1F, ANIMATE);
        assertEquals(1F, first.previousHeight());
        assertEquals(0.6F, first.height());
        assertFalse(first.replaceItem());
        final var second = NativeHandItemState.advance(first.height(), ANIMATE);
        assertFalse(second.replaceItem());
        final var third = NativeHandItemState.advance(second.height(), ANIMATE);
        assertTrue(third.replaceItem());
        final var raised = NativeHandItemState.advance(third.height(), RETAIN);
        assertEquals(third.height(), raised.previousHeight());
        assertEquals(0.4F, raised.height());
        assertFalse(raised.replaceItem());
    }

    @Test
    void usesTheInclusiveCopyBoundaryAndImmediateUpdateRegardlessOfHeight() {
        assertTrue(NativeHandItemState.replaces(0.1F, RETAIN));
        assertTrue(NativeHandItemState.replaces(Math.nextDown(0.1F), ANIMATE));
        assertFalse(NativeHandItemState.replaces(Math.nextUp(0.1F), ANIMATE));
        assertFalse(NativeHandItemState.replaces(Float.NaN, ANIMATE));
        assertTrue(NativeHandItemState.replaces(Float.NaN, UPDATE));
        assertTrue(NativeHandItemState.advance(1F, UPDATE).replaceItem());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_HAND_RETENTION_REFERENCE", matches = ".+")
    void matchesNativeHeightAndCopyInstructions() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_HAND_RETENTION_REFERENCE"), "native-hand-retention.json"))).getAsJsonObject();
        for (final var element : fixture.getAsJsonArray("cases")) {
            final var row = element.getAsJsonObject();
            for (final String hand : new String[]{"main", "off"}) {
                final float initial = Float.intBitsToFloat(row.get(hand + "_bits").getAsInt());
                final var result = NativeHandItemState.advance(initial, NativeHandItemState.Replacement.values()[row.get(hand + "_change").getAsInt()]);
                assertEquals(row.get(hand + "_bits").getAsInt(), Float.floatToRawIntBits(result.previousHeight()));
                assertEquals(row.get(hand + "_result").getAsInt(), Float.floatToRawIntBits(result.height()));
                assertEquals(row.get("copy_" + hand).getAsBoolean(), result.replaceItem());
            }
        }
        for (final var element : fixture.getAsJsonArray("threshold_cases")) {
            final var row = element.getAsJsonObject();
            final boolean result = NativeHandItemState.replaces(Float.intBitsToFloat(row.get("height_bits").getAsInt()),
                    NativeHandItemState.Replacement.values()[row.get("change").getAsInt()]);
            assertEquals(row.get("copy_main").getAsBoolean(), result);
            assertEquals(row.get("copy_off").getAsBoolean(), result);
        }
        assertEquals(2304, fixture.getAsJsonArray("cases").size());
        assertEquals(24, fixture.getAsJsonArray("threshold_cases").size());
    }

}
