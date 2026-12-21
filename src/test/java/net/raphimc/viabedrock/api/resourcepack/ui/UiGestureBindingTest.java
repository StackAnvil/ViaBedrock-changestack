/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UiGestureBindingTest {

    @Test
    void previewRequiresAllGestureBindingsFromThePanel() {
        final String definition = """
                {"namespace":"example","root":{"type":"input_panel","controls":[
                  {"preview":{"type":"custom","renderer":"3d_structure_renderer","bindings":[
                    {"binding_type":"view","source_control_name":"root","source_property_name":"#gesture_delta_source","target_property_name":"#gesture_delta_source"},
                    {"binding_type":"view","source_control_name":"root","source_property_name":"#gesture_mouse_delta_x","target_property_name":"#gesture_mouse_delta_x"},
                    {"binding_type":"view","source_control_name":"root","source_property_name":"#gesture_mouse_delta_y","target_property_name":"#gesture_mouse_delta_y","ignored":"$skip"}
                  ]}}
                ]}}
                """;
        for (final boolean skip : List.of(false, true)) {
            final var program = new JsonUiProgram(List.of(Map.of("ui/example.json",
                    definition.replace("\"$skip\"", Boolean.toString(skip)).getBytes(StandardCharsets.UTF_8))));
            final var bindings = mock(UiBindings.class);
            when(bindings.defaultCollection()).thenReturn("");
            when(bindings.factoryKey()).thenReturn("");
            final var preview = program.resolve("example.root", bindings).root().getAsJsonArray("children").get(0).getAsJsonObject();
            if (skip) {
                assertFalse(preview.has("gesture_source"));
            } else {
                assertEquals("root", preview.get("gesture_source").getAsString());
            }
        }
    }

}
