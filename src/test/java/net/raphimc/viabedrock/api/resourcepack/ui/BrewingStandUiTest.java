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
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

final class BrewingStandUiTest {

    @Test
    void matchesOriginalCompleteNativeCallbacksAcrossCounterBoundaries() throws Exception {
        final String fixture = System.getenv("STACKANVIL_NATIVE_BREWING_UI");
        assumeTrue(fixture != null);
        final var report = JsonParser.parseString(Files.readString(Path.of(fixture))).getAsJsonObject();
        final var names = List.of("#brewing_bubbles_ratio", "#brewing_arrow_ratio", "#brewing_fuel_ratio");
        assertEquals(994, report.getAsJsonArray("cases").size());
        for (final var element : report.getAsJsonArray("cases")) {
            final var row = element.getAsJsonObject();
            final var actual = BrewingStandUi.bindings(List.of(row.get("ticks").getAsInt(),
                    row.get("fuel").getAsInt(), row.get("totalFuel").getAsInt()));
            for (int index = 0; index < names.size(); index++) {
                assertEquals(row.getAsJsonArray("clipBits").get(index).getAsInt(),
                        Float.floatToRawIntBits(actual.get(names.get(index)).getAsFloat()), row.toString());
            }
        }
    }

    @Test
    void preservesFloatQuantizationAndNativeZeroCounterBranches() {
        final var idle = BrewingStandUi.bindings(List.of(0, 0, 0));
        idle.values().forEach(value -> assertEquals(1F, value.getAsFloat()));
        final var beginning = BrewingStandUi.bindings(List.of(400, 19, 20));
        assertEquals(1F, beginning.get("#brewing_arrow_ratio").getAsFloat());
        assertEquals(1F / 22F, beginning.get("#brewing_fuel_ratio").getAsFloat());
        final var ending = BrewingStandUi.bindings(List.of(1, 1, 20));
        assertEquals(1F / 28F, ending.get("#brewing_arrow_ratio").getAsFloat());
        assertEquals(20F / 22F, ending.get("#brewing_fuel_ratio").getAsFloat());
        assertThrows(IllegalArgumentException.class, () -> BrewingStandUi.bindings(List.of(-1, 0, 0)));
    }

}
