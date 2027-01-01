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

import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UiGestureBindingTest {

    @Test
    void panoramaUsesOnlyTheHorizontalViewBinding() {
        final String definition = """
                {"namespace":"example","strip":{"type":"custom","renderer":"panorama_renderer",
                 "bindings":[{"binding_type":"view","source_control_name":"photo","source_property_name":"#gesture_mouse_delta_x",
                     "target_property_name":"#gesture_mouse_delta_x"}]}}
                """;
        final var program = new JsonUiProgram(List.of(Map.of("ui/example.json", definition.getBytes(StandardCharsets.UTF_8))));
        final var bindings = mock(UiBindings.class);
        when(bindings.defaultCollection()).thenReturn("");
        when(bindings.factoryKey()).thenReturn("");
        assertEquals("photo", program.resolve("example.strip", bindings).root().get("gesture_source").getAsString());
    }

    @Test
    void panoramaSeparatesTheImageFromTheScrollRangeTexture() {
        final String definition = """
                {"namespace":"example",
                 "declared":{"type":"custom","renderer":"panorama_renderer","texture":"textures/ui/ribbon",
                   "property_bag":{"#texture":"textures/ui/ribbon","#uv_offset_x":24}},
                 "bound":{"type":"custom","renderer":"panorama_renderer",
                   "bindings":[{"binding_name":"#picture","binding_name_override":"#texture"}]},
                 "empty":{"type":"custom","renderer":"panorama_renderer","property_bag":{"#texture":"textures/ui/ribbon"}},
                 "invalid":{"type":"custom","renderer":"panorama_renderer","texture":"../outside"}}
                """;
        final var ui = new JsonUiProgram(List.of(Map.of("ui/example.json", definition.getBytes(StandardCharsets.UTF_8))));
        final var bindings = mock(UiBindings.class);
        when(bindings.defaultCollection()).thenReturn("");
        when(bindings.factoryKey()).thenReturn("");
        when(bindings.globals()).thenReturn(Map.of("#picture", new JsonPrimitive("textures/ui/ribbon")));
        final String texture = JsonUiProgram.textureId("textures/ui/ribbon");
        final var declared = ui.resolve("example.declared", bindings).root();
        assertEquals(texture, declared.get("texture").getAsString());
        assertEquals(24, declared.getAsJsonObject("property_bag").get("#uv_offset_x").getAsInt());
        assertEquals(texture, ui.resolve("example.bound", bindings).root().get("texture").getAsString());
        final var empty = ui.resolve("example.empty", bindings).root();
        assertFalse(empty.has("texture"));
        assertEquals(texture, empty.get("panorama_texture").getAsString());
        assertThrows(IllegalArgumentException.class, () -> ui.resolve("example.invalid", bindings));
    }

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
