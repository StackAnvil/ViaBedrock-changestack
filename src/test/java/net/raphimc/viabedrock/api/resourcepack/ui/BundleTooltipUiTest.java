/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipData;
import net.raphimc.viabedrock.api.model.NativeItemStorageData;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class BundleTooltipUiTest {

    private static final String UI = """
            {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[
              {"title":{"type":"label","text":"#bundle_name","bindings":[{"binding_name":"#bundle_name"}]}},
              {"description":{"type":"label","text":"#bundle_empty_description","bindings":[{"binding_name":"#bundle_empty_description"}]}},
              {"selected":{"type":"label","text":"#selected_bundle_item_text","bindings":[{"binding_name":"#selected_bundle_item_text"}]}},
              {"items":{"type":"grid","collection_name":"bundle_items","grid_dimension_binding":"#bundle_tooltip_grid_dimensions",
                "grid_item_template":"chest.cell","bindings":[{"binding_name":"#bundle_tooltip_grid_dimensions"}]}}]},
              "cell":{"type":"panel","controls":[
                {"item":{"type":"custom","renderer":"inventory_item_renderer","bindings":[
                  {"binding_name":"#show_bundle_item_slot","binding_name_override":"#visible","binding_type":"collection","binding_collection_name":"bundle_items"},
                  {"binding_name":"#item_renderer_data","binding_name_override":"#item_id_aux","binding_type":"collection","binding_collection_name":"bundle_items"}]}},
                {"overflow":{"type":"label","text":"#more_hidden_items_text","bindings":[
                  {"binding_name":"#is_hidden_items_label","binding_name_override":"#visible","binding_type":"collection","binding_collection_name":"bundle_items"},
                  {"binding_name":"#more_hidden_items_text"}]}}]}}
            """;

    private static JsonObject fixture(final String name) throws Exception {
        try (var stream = BundleTooltipUiTest.class.getResourceAsStream("/inventory/" + name + ".json")) {
            assertNotNull(stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static BundleTooltipUi.View view(final int mode, final int input, final boolean hidden, final Integer selected,
                                              final List<Integer> amounts, final int limit, final NativeItemStorageData storage, final String name) {
        final var data = new NativeBundleTooltipData(7, limit, amounts).withPresentation(name, "§7Translated description");
        final var items = IntStream.range(0, amounts.size()).mapToObj(slot -> new BundleTooltipUi.Item("Item " + slot,
                Map.of("#inventory_stack_count", new JsonPrimitive(amounts.get(slot))))).toList();
        return new BundleTooltipUi.View(mode, input, hidden, selected, data, storage, items);
    }

    @Test
    void tooltipVisibilityNamesAndRemainingCapacityMatchOriginalCallbacks() throws Exception {
        final var fixture = fixture("native-bundle-tooltip-bindings");
        for (final var element : fixture.getAsJsonArray("weights")) {
            final var row = element.getAsJsonObject();
            final var input = row.getAsJsonObject("input");
            final var storage = input.get("valid").getAsBoolean()
                    ? new NativeItemStorageData(4, input.get("weight").getAsInt(), input.get("limit").getAsInt()) : null;
            final var values = BundleTooltipUi.bindings(view(input.get("mode").getAsInt(), 1, false, null, List.of(), 12, storage, "Bundle"), "Fallback");
            final var expected = row.getAsJsonObject("bindings");
            final var ratio = expected.getAsJsonObject("ratio").get("value");
            if (ratio.isJsonPrimitive() && ratio.getAsJsonPrimitive().isString()) {
                assertTrue(Float.isNaN(values.get("#bundle_weight_bar_ratio").getAsFloat()));
            } else {
                assertEquals(ratio.getAsFloat(), values.get("#bundle_weight_bar_ratio").getAsFloat());
            }
            assertEquals(expected.get("empty").getAsBoolean(), values.get("#is_selected_bundle_empty").getAsBoolean());
            assertEquals(expected.get("full").getAsBoolean(), values.get("#is_selected_bundle_full").getAsBoolean());
        }
        for (final var element : fixture.getAsJsonArray("visibility")) {
            final var row = element.getAsJsonObject();
            final var values = BundleTooltipUi.bindings(view(row.get("rawModeAt1230").getAsInt(), row.get("rawProfileAtC04").getAsInt(),
                    row.get("rawFlagAt11f8").getAsBoolean(), null, List.of(), 12, new NativeItemStorageData(4, 0, 64), "Bundle"), "Fallback");
            assertEquals(row.get("hover").getAsBoolean(), values.get("#show_bundle_tooltip_hover").getAsBoolean());
            assertEquals(row.get("pocket").getAsBoolean(), values.get("#show_bundle_tooltip_pocket").getAsBoolean());
        }
        for (final var element : fixture.getAsJsonArray("names")) {
            final var row = element.getAsJsonObject();
            final var input = row.getAsJsonObject("input");
            final var values = BundleTooltipUi.bindings(view(input.get("mode").getAsInt(), input.get("input").getAsInt(), false, null,
                    List.of(), 12, new NativeItemStorageData(4, 0, 64), input.get("name").getAsString()), "Fallback");
            assertEquals(row.get("text").getAsString(), values.get("#bundle_name").getAsString());
        }
    }

    @Test
    void transportedContainerProgramRetainsSparsePhysicalCellsSelectionAndOverflow() throws Exception {
        final var source = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest.json", UI.getBytes(StandardCharsets.UTF_8))),
                key -> key.equals(BundleTooltipUi.EMPTY_DESCRIPTION) ? "Resource pack fallback" : key));
        final var program = source.exportProgram(ContainerUi.Kind.CHEST_3_ROWS, new ContainerUi.Title("Chest", false));
        final var imported = ContainerUi.fromProgram(program);
        final var slots = IntStream.range(0, 63).mapToObj(slot -> new ContainerUi.Slot(slot, Map.of())).toList();
        final var menu = new ContainerUi.MenuView(7, ContainerUi.Kind.CHEST_3_ROWS, "Chest", slots, Map.of(), List.of());
        final var inactive = imported.resolve(menu);
        assertNotNull(inactive);
        assertEquals("Resource pack fallback", node(inactive, "description").get("text").getAsString());
        for (final int index : List.of(1, 2)) {
            final var row = fixture("native-bundle-tooltip-layout").getAsJsonArray("rows").get(index).getAsJsonObject();
            final var amounts = row.getAsJsonArray("amounts").asList().stream().map(value -> value.getAsInt()).toList();
            final var view = view(2, 1, false, 2, amounts, row.get("viewableSlots").getAsInt(), new NativeItemStorageData(4, 8, 64), "§dCustom bundle");
            final var scene = imported.resolve(menu, view);
            assertNotNull(scene);
            assertEquals("§dCustom bundle", node(scene, "title").get("text").getAsString());
            assertEquals("§7Translated description", node(scene, "description").get("text").getAsString());
            final int selectedSlot = row.getAsJsonArray("cells").get(2).getAsInt();
            assertEquals("Item " + selectedSlot, node(scene, "selected").get("text").getAsString());
            final var grid = node(scene, "items");
            final var cells = grid.getAsJsonArray("children");
            assertEquals(row.getAsJsonArray("cells").size(), cells.size());
            for (int cell = 0; cell < cells.size(); cell++) {
                final int physical = row.getAsJsonArray("cells").get(cell).getAsInt();
                final var item = node(cells.get(cell).getAsJsonObject(), "item");
                assertEquals(physical, item.get("bundle_slot").getAsInt());
                assertFalse(item.has("inventory_slot"), "Bundle contents must not become Java menu actions");
                assertEquals(physical >= 0, item.get("visible").getAsBoolean());
                final var overflow = node(cells.get(cell).getAsJsonObject(), "overflow");
                final boolean hidden = row.get("hiddenEntries").getAsInt() != 0 && cell == cells.size() - 1;
                assertEquals(hidden, overflow.get("visible").getAsBoolean());
                if (hidden) {
                    assertEquals("+3", overflow.get("text").getAsString());
                }
            }
            if (row.get("hiddenEntries").getAsInt() != 0) {
                final var overflowSelected = view(2, 1, false, cells.size() - 1, amounts, row.get("viewableSlots").getAsInt(),
                        new NativeItemStorageData(4, 8, 64), "§dCustom bundle");
                assertEquals("", node(imported.resolve(menu, overflowSelected), "selected").get("text").getAsString());
            }
        }
    }

    private static JsonObject node(final JsonObject root, final String name) {
        return nodes(root.has("root") ? root.getAsJsonObject("root") : root).stream()
                .filter(node -> name.equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow();
    }

    private static List<JsonObject> nodes(final JsonObject root) {
        final List<JsonObject> result = new ArrayList<>();
        result.add(root);
        if (root.has("children")) {
            root.getAsJsonArray("children").forEach(child -> result.addAll(nodes(child.getAsJsonObject())));
        }
        return result;
    }

}
