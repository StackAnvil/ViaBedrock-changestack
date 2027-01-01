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

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.raphimc.viabedrock.protocol.storage.DataStoreFixture;
import net.raphimc.viabedrock.protocol.storage.DataDrivenUiStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataDrivenScreenUiTest {

    @Test
    void resolvesTheNativeCustomFormThroughItsInstanceProperty() {
        final DataDrivenUiStorage values = new DataDrivenUiStorage();
        DataStoreFixture.populate(values, "minecraft.custom_form_data_7", Map.of(
                "title", "Settings",
                "style_id", "modalForm",
                "top_close_button_visible", true,
                "closeButton", Map.of("visible", false, "onClick", 0D),
                "layout", List.of(
                        Map.of("visible", true, "slider_visible", true, "label", "Volume", "value", 3D,
                                "minValue", 0D, "maxValue", 10D, "step", 1D),
                        Map.of("visible", false, "button_visible", true, "label", "Hidden"),
                        Map.of("visible", true, "button_visible", true, "label", "Apply", "onClick", 0D),
                        Map.of("visible", true, "row_visible", true, "layout", List.of(
                                Map.of("visible", true, "label", "Left", "onClick", 0D, "image_src", "textures/ui/left",
                                        "image_pack_id", "pack"))),
                        Map.of("visible", true, "image_visible", true, "image_src", "textures/ui/banner", "image_pack", "pack",
                                "image_width", 0.5D, "image_clickable", true, "image_onClick", 0D))));
        final var form = DataDrivenScreenUi.of(List.of())
                .resolve("minecraft:custom_form", 7L, values::get, UnaryOperator.identity());

        assertEquals("Settings", form.title());
        assertEquals("modalForm", form.colorMode());
        assertEquals(new DataDrivenScreenUi.Binding("minecraft", "custom_form_data_7", "closeButton.onClick"), form.close());
        // The scroll view and the button row keep their children for a native frontend.
        final var scroll = (DataDrivenScreenUi.Scroll) form.elements().stream()
                .filter(DataDrivenScreenUi.Scroll.class::isInstance).findFirst().orElseThrow();
        assertInstanceOf(DataDrivenScreenUi.Row.class, scroll.children().get(2));
        final var controls = form.controls().stream()
                .filter(element -> !(element instanceof DataDrivenScreenUi.Spacing)).toList();
        assertEquals(List.of(
                new DataDrivenScreenUi.Slider("Volume", "", new DataDrivenScreenUi.Binding("minecraft", "custom_form_data_7",
                        "layout[0].value"), 3, 0, 10, 1, false),
                new DataDrivenScreenUi.Button("Apply", "", new DataDrivenScreenUi.Binding("minecraft", "custom_form_data_7",
                        "layout[2].onClick"), false, false),
                new DataDrivenScreenUi.Button("Left", "", new DataDrivenScreenUi.Binding("minecraft", "custom_form_data_7",
                        "layout[3].layout[0].onClick"), false, false, "textures/ui/left", "pack", true),
                new DataDrivenScreenUi.Image("textures/ui/banner", "pack", 0.5, "", new DataDrivenScreenUi.Binding("minecraft",
                        "custom_form_data_7", "layout[4].image_onClick"), true)), controls);
    }

    @Test
    void showsScriptArraysThatArriveAsIndexKeyedMapsInIndexOrder() {
        // BDS 1.26.66 sends @minecraft/server-ui arrays as maps keyed by index with a length, in hash order.
        final Map<String, Object> items = new LinkedHashMap<>();
        items.put("1", Map.of("label", "Easy", "value", 1D));
        items.put("0", Map.of("label", "Peaceful", "value", 0D));
        items.put("length", 2L);
        final Map<String, Object> layout = new LinkedHashMap<>();
        layout.put("1", Map.of("visible", true, "dropdown_visible", true, "label", "Difficulty", "value", 1D, "items", items));
        layout.put("0", Map.of("visible", true, "label_visible", true, "text", "Body"));
        layout.put("length", 2L);
        final DataDrivenUiStorage values = new DataDrivenUiStorage();
        DataStoreFixture.populate(values, "minecraft.custom_form_data_9", Map.of(
                "title", "Game Settings", "layout", layout));

        final var controls = DataDrivenScreenUi.of(List.of())
                .resolve("minecraft:custom_form", 9L, values::get, UnaryOperator.identity()).controls().stream()
                .filter(element -> !(element instanceof DataDrivenScreenUi.Spacing)).toList();

        assertEquals(List.of(
                new DataDrivenScreenUi.Text("Body", false, ""),
                new DataDrivenScreenUi.Dropdown("Difficulty", "", new DataDrivenScreenUi.Binding("minecraft", "custom_form_data_9",
                        "layout[1].value"), 1, List.of(
                                new DataDrivenScreenUi.Option("Peaceful", 0),
                                new DataDrivenScreenUi.Option("Easy", 1)), false)), controls);
    }

    @Test
    void aPackDefinitionReplacesTheBuiltinScreenAndUnknownScreensResolveToNothing() {
        final String definition = """
                {"format_version":"1.21.130","minecraft:ui-root":{"description":{"identifier":"minecraft:message_box"},
                "layout":{"markup":[{"component":"Context","attribs":{"data":{"$path":"$.minecraft.box_{instanceId}"}},
                "children":[{"component":"Form.Button","attribs":{"label":{"$relativePath":"$.ok.getString"},
                "onClick":{"$relativePath":"$.ok_click.closeAction"}}}]}]}}} // end""";
        final var ui = new DataDrivenScreenUi(List.of(JsonUiProgram.builtinFiles(),
                Map.of("ddui/root/box.json", definition.getBytes(StandardCharsets.UTF_8))));
        final DataDrivenUiStorage values = new DataDrivenUiStorage();
        DataStoreFixture.populate(values, "minecraft.box_3", Map.of("ok", "OK"));

        assertEquals(List.of(new DataDrivenScreenUi.Button("OK", "", new DataDrivenScreenUi.Binding("minecraft", "box_3", "ok_click"),
                true, false)), ui.resolve("minecraft:message_box", 3L, values::get, UnaryOperator.identity()).elements());
        assertTrue(ui.defines("minecraft:custom_form"));
        assertNull(ui.resolve("example:missing", 3L, values::get, UnaryOperator.identity()));
    }

}
