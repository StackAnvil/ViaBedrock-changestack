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

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UiGridSizeTest {

    @Test
    void emptyGridReservesItsColumnsWithoutRenderingPlaceholderItems() {
        final String definition = """
                {"namespace":"example","root":{"type":"grid","collection_name":"items",
                  "grid_dimensions":[4,0],"grid_item_template":"example.cell"},
                 "cell":{"type":"panel","size":[20,20]}}
                """;
        final var program = new JsonUiProgram(List.of(Map.of("ui/example.json", definition.getBytes(StandardCharsets.UTF_8))));
        final var bindings = mock(UiBindings.class);
        when(bindings.defaultCollection()).thenReturn("");
        when(bindings.factoryKey()).thenReturn("");
        when(bindings.collection(eq("items"), any())).thenReturn(new UiBindings.Collection(List.of(), Map.of()));
        final var grid = program.resolve("example.root", bindings).root();
        assertTrue(!grid.has("children") || grid.getAsJsonArray("children").isEmpty());
        assertEquals(80, grid.getAsJsonArray("size").get(0).getAsInt());
        assertEquals(0, grid.getAsJsonArray("size").get(1).getAsInt());
    }

}
