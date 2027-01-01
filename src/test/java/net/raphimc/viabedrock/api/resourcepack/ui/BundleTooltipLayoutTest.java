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
import net.raphimc.viabedrock.api.model.NativeBundleTooltipData;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class BundleTooltipLayoutTest {

    @Test
    void nativeCellsPreserveSparseSourcesOverflowCountsAndAuthoredViewLimits() throws Exception {
        try (var stream = getClass().getResourceAsStream("/inventory/native-bundle-tooltip-layout.json")) {
            assertNotNull(stream);
            final var fixture = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (final var element : fixture.getAsJsonArray("rows")) {
                final var row = element.getAsJsonObject();
                final var amounts = row.getAsJsonArray("amounts").asList().stream().map(value -> value.getAsInt()).toList();
                final var sent = new NativeBundleTooltipData(7, row.get("viewableSlots").getAsInt(), amounts);
                final var received = NativeBundleTooltipData.fromTag(sent.toTag());
                assertNotNull(received);
                final var expected = new BundleTooltipLayout(row.get("rows").getAsInt(), row.get("columns").getAsInt(),
                        row.get("visibleCells").getAsInt(), row.get("hiddenEntries").getAsInt(), row.get("hiddenItemCount").getAsInt(),
                        row.getAsJsonArray("cells").asList().stream().map(value -> value.getAsInt()).toList());
                assertEquals(expected, BundleTooltipLayout.resolve(received), row.toString());
            }
        }
    }

}
