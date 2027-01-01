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

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipData;
import net.raphimc.viabedrock.api.model.NativeItemStorageData;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** A resolve that reuses collection cells must produce the same scene and retained state as a full resolve. */
class UiCellReuseTest {

    @Test
    void reusedCellsMatchFullResolvesThroughPlayerAndWorkbenchChanges() {
        final JsonUiProgram cached = new ResourcePackStorage(List.of()).getJsonUiProgram();
        final JsonUiProgram full = new ResourcePackStorage(List.of()).getJsonUiProgram();
        full.cellCache(false);
        final var data = new NativeBundleTooltipData(17, 12, List.of(1, 0, 2)).withPresentation("§dRetained bundle", "Native description");
        final var items = IntStream.range(0, 3).mapToObj(slot -> new BundleTooltipUi.Item("Native item " + slot,
                Map.of("#inventory_stack_count", new JsonPrimitive(data.amounts().get(slot))))).toList();
        final var tooltip = new BundleTooltipUi.View(2, 1, false, 2, data, new NativeItemStorageData(4, 3, 64), items);
        final var inactive = BundleTooltipUi.View.inactive();
        for (final boolean table : new boolean[]{false, true}) {
            Views views = new Views(PlayerInventoryUi.forContext(cached, table), PlayerInventoryUi.forContext(full, table));
            final Map<Integer, Integer> counts = new HashMap<>(Map.of(12, 3, 20, 64, 40, 1));
            final var survival = state(table, false, 2, recipes(0, 4));
            final Map<String, JsonElement> cursor = Map.of("#inventory_selected_item_stack_count", new JsonPrimitive(7));

            views.assertSame(menu(table, survival, counts, Map.of()), null, inactive);
            views.assertSame(menu(table, survival, counts, Map.of()), null, inactive);
            counts.put(12, 5);
            views.assertSame(menu(table, survival, counts, Map.of()), null, inactive);
            views.assertSame(menu(table, survival, counts, cursor), null, inactive);
            views.assertSame(menu(table, survival, counts, cursor), null, tooltip);

            final var creative = state(table, true, 2, recipes(0, 60));
            final JsonObject scene = views.assertSame(menu(table, creative, counts, cursor), Map.of(), inactive);
            final String window = windowKey(scene.getAsJsonObject("root"));
            assertNotNull(window);
            views.assertSame(menu(table, creative, counts, cursor), Map.of(window, new UiBindings.Window(20, 10)), inactive);
            views.assertSame(menu(table, creative, counts, cursor), Map.of(window, new UiBindings.Window(24, 10)), inactive);
            final var changedRecipes = state(table, true, 2, recipes(1, 59));
            views.assertSame(menu(table, changedRecipes, counts, cursor), Map.of(window, new UiBindings.Window(24, 10)), inactive);
            views.assertSame(menu(table, state(table, false, 1, recipes(1, 59)), counts, cursor), null, inactive);

            views = new Views(PlayerInventoryUi.forContext(cached, table), PlayerInventoryUi.forContext(full, table));
            views.assertSame(menu(table, survival, counts, Map.of()), null, inactive);
        }
    }

    @Test
    void controlsThatReadOtherCellsFollowThoseCells() {
        // Each reader shows the previous cell's count. The footer reads the search text that the last cell inherits.
        final var views = views("""
                {"namespace":"crafting","inventory_screen":{"type":"screen","controls":[
                  {"grid":{"type":"grid","grid_dimensions":[3,1],"collection_name":"inventory_items","grid_item_template":"crafting.cell"}},
                  {"footer":{"type":"label","text":"#search","bindings":[{"binding_type":"view","source_control_name":"source",
                    "source_property_name":"#text_box_item_name","target_property_name":"#search"}]}}]},
                 "cell":{"type":"panel","controls":[
                   {"reader":{"type":"label","text":"#previous","bindings":[{"binding_type":"view","source_control_name":"source",
                     "source_property_name":"#own","target_property_name":"#previous"}]}},
                   {"source":{"type":"label","text":"#own","bindings":[{"binding_type":"collection","binding_collection_name":"inventory_items",
                     "binding_name":"#inventory_stack_count","binding_name_override":"#own"}]}}]}}
                """);
        views.assertSame(menu(false, query("a"), Map.of(9, 2, 10, 2, 11, 2), Map.of()), null, BundleTooltipUi.View.inactive());
        final var scene = views.assertSame(menu(false, query("b"), Map.of(9, 5, 10, 2, 11, 2), Map.of()), null, BundleTooltipUi.View.inactive());
        final var controls = nodes(scene.getAsJsonObject("root"));
        final List<String> readers = controls.stream().filter(node -> "reader".equals(JsonUiProgram.string(node, "name")))
                .map(node -> JsonUiProgram.string(node, "text")).toList();
        assertEquals("5", readers.get(1));
        assertEquals("2", readers.get(2));
        assertEquals("b", controls.stream().filter(node -> "footer".equals(JsonUiProgram.string(node, "name")))
                .findFirst().orElseThrow().get("text").getAsString());
    }

    @Test
    void reusingHiddenCellsStillRefreshesItsLabelsWhenShownAgain() {
        final var programs = programs("""
                {"namespace":"crafting","inventory_screen":{"type":"screen","controls":[
                  {"grid":{"type":"grid","grid_dimensions":[1,1],"collection_name":"inventory_items","grid_item_template":"crafting.cell"}}]},
                 "cell":{"type":"panel","visible":"(#inventory_stack_count > 1)","controls":[
                   {"seen":{"type":"label","text":"#seen","bindings":[{"binding_type":"global","binding_name":"#text_box_item_name",
                     "binding_name_override":"#seen","binding_condition":"visibility_changed"}]}}]}}
                """);
        final var inactive = BundleTooltipUi.View.inactive();
        final var hidden = menu(false, query("hidden"), Map.of(9, 1), Map.of());
        // Cache the empty panel before the label has ever been visible.
        programs.open().assertSame(hidden, null, inactive);
        final var views = programs.open();
        views.assertSame(menu(false, query("before"), Map.of(9, 2), Map.of()), null, inactive);
        views.assertSame(hidden, null, inactive);
        final var scene = views.assertSame(menu(false, query("after"), Map.of(9, 2), Map.of()), null, inactive);
        assertEquals(List.of("after"), nodes(scene.getAsJsonObject("root")).stream().filter(node -> "seen".equals(JsonUiProgram.string(node, "name")))
                .map(node -> JsonUiProgram.string(node, "text")).toList());
    }

    @Test
    void aNestedGridThatShrinksAndGrowsRecreatesItsRemovedRows() {
        // The first row draws no label, so a one-row cell reads no retained state and stays reusable after a reopen.
        final var programs = programs("""
                {"namespace":"crafting","inventory_screen":{"type":"screen","controls":[
                  {"grid":{"type":"grid","grid_dimensions":[1,1],"collection_name":"inventory_items","grid_item_template":"crafting.cell"}}]},
                 "cell":{"type":"panel","controls":[
                   {"rows":{"type":"grid","collection_name":"rows","collection_length":"#inventory_stack_count","grid_item_template":"crafting.row"}}]},
                 "row":{"type":"panel","visible":"(#collection_index > 0)","controls":[
                   {"seen":{"type":"label","text":"#seen","bindings":[{"binding_type":"global","binding_name":"#text_box_item_name",
                     "binding_name_override":"#seen","binding_condition":"once"}]}}]}}
                """);
        programs.open().assertSame(menu(false, query("a"), Map.of(9, 1), Map.of()), null, BundleTooltipUi.View.inactive());
        final var views = programs.open();
        views.assertSame(menu(false, query("a"), Map.of(9, 3), Map.of()), null, BundleTooltipUi.View.inactive());
        views.assertSame(menu(false, query("b"), Map.of(9, 1), Map.of()), null, BundleTooltipUi.View.inactive());
        final var scene = views.assertSame(menu(false, query("c"), Map.of(9, 3), Map.of()), null, BundleTooltipUi.View.inactive());
        assertEquals(List.of("c", "c"), nodes(scene.getAsJsonObject("root")).stream().filter(node -> "seen".equals(JsonUiProgram.string(node, "name")))
                .map(node -> JsonUiProgram.string(node, "text")).toList());
    }

    @Test
    void reusedCellsStillRejectScenesPastTheNodeLimit() {
        final var views = views("""
                {"namespace":"crafting","inventory_screen":{"type":"screen","controls":[
                  {"pad":{"type":"grid","collection_name":"pad_rows","collection_length":"#recipe_book_total_items","grid_item_template":"crafting.leaf"}},
                  {"grid":{"type":"grid","grid_dimensions":[9,3],"collection_name":"inventory_items","grid_item_template":"crafting.cell"}}]},
                 "cell":{"type":"panel","controls":[
                   {"rows":{"type":"grid","collection_name":"rows","collection_length":1150,"grid_item_template":"crafting.leaf"}}]},
                 "leaf":{"type":"panel"}}
                """);
        final var small = menu(false, state(false, false, 2, List.of()), Map.of(), Map.of());
        final var large = menu(false, state(false, false, 2, recipes(0, 2000)), Map.of(), Map.of());
        views.assertSame(small, null, BundleTooltipUi.View.inactive());
        final var cachedFailure = assertThrows(IllegalArgumentException.class, () -> views.cached.resolve(large));
        final var fullFailure = assertThrows(IllegalArgumentException.class, () -> views.full.resolve(large));
        assertEquals(fullFailure.getMessage(), cachedFailure.getMessage());
        views.assertSame(small, null, BundleTooltipUi.View.inactive());
    }

    private static Views views(final String document) {
        return programs(document).open();
    }

    private static Programs programs(final String document) {
        final Map<String, byte[]> files = Map.of("ui/inventory_screen.json", document.getBytes(StandardCharsets.UTF_8));
        final var full = new JsonUiProgram(List.of(files));
        full.cellCache(false);
        return new Programs(new JsonUiProgram(List.of(files)), full);
    }

    private static PlayerInventoryUi.State query(final String query) {
        return new PlayerInventoryUi.State(false, false, 2, 2, 5, 2, true, query, "Recipes", "Crafting",
                List.of(0, 0, 0, 0), List.of(), "", -1);
    }

    private static PlayerInventoryUi.State state(final boolean table, final boolean creative, final int layout, final List<PlayerInventoryUi.Cell> cells) {
        return new PlayerInventoryUi.State(table, creative, layout, layout, 5, 2, true, "", "Recipes", "Crafting",
                List.of(cells.size(), 0, 0, 0), cells, "recipe_book", 0);
    }

    private static List<PlayerInventoryUi.Cell> recipes(final int first, final int count) {
        return IntStream.range(first, first + count).mapToObj(id -> new PlayerInventoryUi.Cell(id, id + 10, -1, 0, id % 4, id % 7,
                false, id % 5 == 0, "", Map.of())).toList();
    }

    private static PlayerInventoryUi.MenuView menu(final boolean table, final PlayerInventoryUi.State state, final Map<Integer, Integer> counts,
                                                   final Map<String, JsonElement> cursor) {
        final var slots = IntStream.range(0, 46).mapToObj(slot -> new ContainerUi.Slot(slot, Map.<String, JsonElement>of(
                "#inventory_stack_count", new JsonPrimitive(counts.getOrDefault(slot, 0))))).toList();
        return new PlayerInventoryUi.MenuView(table ? 7 : 0, state, slots, cursor);
    }

    private static String windowKey(final JsonObject root) {
        return nodes(root).stream().filter(node -> node.has("collection_window_key")).map(node -> node.get("collection_window_key").getAsString())
                .findFirst().orElse(null);
    }

    private static List<JsonObject> nodes(final JsonObject node) {
        final List<JsonObject> result = new ArrayList<>();
        result.add(node);
        if (node.has("children")) {
            for (final var child : node.getAsJsonArray("children")) {
                result.addAll(nodes(child.getAsJsonObject()));
            }
        }
        return result;
    }

    private record Programs(JsonUiProgram cached, JsonUiProgram full) {

        private Views open() {
            return new Views(PlayerInventoryUi.forContext(this.cached, false), PlayerInventoryUi.forContext(this.full, false));
        }
    }

    private record Views(PlayerInventoryUi cached, PlayerInventoryUi full) {

        private JsonObject assertSame(final PlayerInventoryUi.MenuView menu, final Map<String, UiBindings.Window> windows,
                                      final BundleTooltipUi.View tooltip) {
            final JsonObject expected = this.full.resolve(menu, windows, tooltip);
            final JsonObject actual = this.cached.resolve(menu, windows, tooltip);
            assertEquals(expected, actual);
            assertEquals(this.full.retainedBindings().toJson(), this.cached.retainedBindings().toJson());
            return actual;
        }
    }

}
