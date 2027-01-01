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

import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.function.Function;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContainerUiTest {

    private static final String UI = """
            {"namespace":"chest",
             "small_chest_screen":{"type":"screen","controls":[{"content@$screen_content":{}}],"$screen_content":"chest.panel","variables":[
               {"requires":"($container_title = 'Alternative')","$screen_content":"chest.alternative"}]},
             "large_chest_screen":{"type":"screen","controls":[{"content@$screen_content":{}}],"$screen_content":"chest.panel"},
             "alternative@chest.panel":{"size":[220,180]},
             "small_chest_panel@chest.panel":{},"large_chest_panel@chest.panel":{},
             "panel":{"type":"panel","controls":[
               {"title":{"type":"label","text":"$container_title"}},
               {"external":{"type":"grid","collection_name":"container_items","grid_item_template":"chest.cell"}},
               {"storage":{"type":"grid","collection_name":"inventory_items","grid_item_template":"chest.cell"}},
               {"hotbar":{"type":"grid","collection_name":"hotbar_items","grid_item_template":"chest.cell"}},
               {"mirror@chest.cell":{"collection_name":"hotbar_items","collection_index":2}},
               {"cursor":{"type":"custom","renderer":"inventory_item_renderer","bindings":[
                 {"binding_name":"#inventory_selected_item","binding_name_override":"#item_id_aux"}]}},
               {"close":{"type":"button","button_mappings":[{"to_button_id":"button.menu_exit"}]}}]},
             "cell":{"type":"button","$take":"button.container_take_half_place_one","button_mappings":[
                {"from_button_id":"button.menu_select","to_button_id":"button.container_take_all_place_all"},
                {"from_button_id":"button.menu_secondary_select","to_button_id":"$take"}],"controls":[
               {"icon":{"type":"custom","renderer":"inventory_item_renderer","bindings":[
                 {"binding_name":"#item_renderer_data","binding_name_override":"#item_id_aux"}]}},
               {"count":{"type":"label","bindings":[{"binding_name":"#inventory_stack_count","binding_name_override":"#text"}]}},
               {"durability":{"type":"custom","renderer":"progress_bar_renderer","property_bag":{"is_durability":true,"round_value":true,"drop_shadow":true},"bindings":[
                 {"binding_name":"#item_durability_visible","binding_name_override":"#touch_progress_bar_visible"},
                 {"binding_name":"#item_durability_total_amount","binding_name_override":"#progress_bar_total_amount"},
                 {"binding_name":"#item_durability_current_amount","binding_name_override":"#progress_bar_current_amount"}]}}]}}
            """;

    private static ContainerUi ui() {
        return new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", UI.getBytes(StandardCharsets.UTF_8)))));
    }

    private static ContainerUi.MenuView menu(final ContainerUi.Kind kind, final String title, final int amount) {
        return menu(kind, title, amount, kind.containerSlots());
    }

    private static ContainerUi.MenuView menu(final ContainerUi.Kind kind, final String title, final int amount, final int external) {
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        for (int index = 0; index < external + 36 + kind.extraSlots(kind.initialData()); index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index == 0 ? amount : index),
                    "#item_durability_visible", new JsonPrimitive(index == 0), "#item_durability_total_amount", new JsonPrimitive(100),
                    "#item_durability_current_amount", new JsonPrimitive(index == 0 ? 45 : 100))));
        }
        Collections.reverse(slots);
        return new ContainerUi.MenuView(7, kind, title, slots, Map.of("#inventory_selected_item_stack_count", new JsonPrimitive(3)), kind.initialData(), external);
    }

    private static List<JsonObject> nodes(final JsonObject root) {
        final List<JsonObject> result = new ArrayList<>();
        result.add(root);
        root.getAsJsonArray("children").forEach(child -> result.addAll(nodes(child.getAsJsonObject())));
        return result;
    }

    private static JsonObject content(final JsonObject scene) {
        return scene.getAsJsonObject("root").getAsJsonArray("children").get(0).getAsJsonObject();
    }

    @Test
    void contextualContainerKeepsOnceCountUntilTheViewIsReopened() {
        final String document = """
                {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[
                  {"observer":{"type":"grid","grid_dimensions":[1,1],"collection_name":"container_items",
                    "grid_item_template":"chest.observer_cell"}}]},
                 "observer_cell":{"type":"panel","controls":[
                   {"once":{"type":"label","text":"#observed_count","bindings":[{
                     "binding_type":"collection","binding_collection_name":"container_items",
                     "binding_name":"#inventory_stack_count","binding_name_override":"#observed_count","binding_condition":"once"}]}},
                   {"always":{"type":"label","text":"#observed_count","bindings":[{
                     "binding_type":"collection","binding_collection_name":"container_items",
                     "binding_name":"#inventory_stack_count","binding_name_override":"#observed_count","binding_condition":"always"}]}},
                   {"string_count":{"type":"label","text":"String count","bindings":[{
                     "binding_type":"view","source_control_name":"always","resolve_sibling_scope":true,
                     "source_property_name":"(#observed_count = '2')","target_property_name":"#visible"}]}},
                   {"numeric_count":{"type":"label","text":"Numeric count","bindings":[{
                     "binding_type":"view","source_control_name":"always","resolve_sibling_scope":true,
                     "source_property_name":"(#observed_count = 2)","target_property_name":"#visible"}]}}
                 ]}}
                """;
        final var program = new JsonUiProgram(List.of(Map.of("ui/chest.json", document.getBytes(StandardCharsets.UTF_8))));
        final var view = ContainerUi.forContext(program, new ContainerUi.Title("Chest", false), false);
        for (final int amount : List.of(2, 5, 0, 7)) {
            final var source = menu(ContainerUi.Kind.CHEST_3_ROWS, "Chest", amount);
            final var slots = source.slots().stream().map(slot -> slot.javaSlot() == 0
                    ? new ContainerUi.Slot(0, Map.of("#inventory_stack_count", new JsonPrimitive(amount)))
                    : slot).toList();
            final var scene = view.resolve(new ContainerUi.MenuView(source.menuId(), source.kind(), source.title(),
                    slots, source.cursor(), source.data()));
            assertNotNull(scene);
            final var labels = nodes(scene.getAsJsonObject("root"));
            assertEquals(1L, labels.stream().filter(node -> node.get("name").getAsString().equals("once")).count());
            assertEquals(1L, labels.stream().filter(node -> node.get("name").getAsString().equals("always")).count());
            assertEquals("2", labels.stream().filter(node -> node.get("name").getAsString().equals("once"))
                    .findFirst().orElseThrow().get("text").getAsString());
            assertEquals(amount == 0 ? "" : Integer.toString(amount), labels.stream().filter(node -> node.get("name").getAsString().equals("always"))
                    .findFirst().orElseThrow().get("text").getAsString());
            assertEquals(amount == 2, labels.stream().filter(node -> node.get("name").getAsString().equals("string_count"))
                    .findFirst().orElseThrow().get("visible").getAsBoolean());
            assertFalse(labels.stream().filter(node -> node.get("name").getAsString().equals("numeric_count"))
                    .findFirst().orElseThrow().get("visible").getAsBoolean());
        }
        final var reopened = ContainerUi.forContext(program, new ContainerUi.Title("Chest", false), false);
        final var scene = reopened.resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Chest", 7));
        assertEquals("7", nodes(scene.getAsJsonObject("root")).stream()
                .filter(node -> node.get("name").getAsString().equals("once"))
                .findFirst().orElseThrow().get("text").getAsString());
    }

    @Test
    void localTabStateSelectsOnePanelThroughProgramExport() {
        final String document = """
                {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[
                  {"first_tab":{"type":"toggle"}},
                  {"second":{"type":"toggle","toggle_view_binding_name":"second_tab"}},
                  {"first_panel":{"type":"panel","bindings":[{"binding_type":"view",
                    "source_control_name":"first_tab","source_property_name":"#toggle_state","target_property_name":"#visible"}]}},
                  {"second_panel":{"type":"panel","bindings":[{"binding_type":"view",
                    "source_control_name":"second_tab","source_property_name":"#toggle_state","target_property_name":"#visible"}]}}
                ]}}
                """;
        final var ui = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest.json", document.getBytes(StandardCharsets.UTF_8)))));
        final var view = menu(ContainerUi.Kind.CHEST_3_ROWS, "Tabs", 3);
        final var program = ui;
        for (final boolean first : List.of(true, false)) {
            final var scene = program.resolve(view, Map.of("first_tab", first, "second_tab", !first));
            assertNotNull(scene);
            final var controls = nodes(scene.getAsJsonObject("root"));
            assertEquals(first, controls.stream().filter(node -> node.get("name").getAsString().equals("first_panel"))
                    .findFirst().orElseThrow().get("visible").getAsBoolean());
            assertEquals(!first, controls.stream().filter(node -> node.get("name").getAsString().equals("second_panel"))
                    .findFirst().orElseThrow().get("visible").getAsBoolean());
        }
    }

    @Test
    void importedLegacyProgramsCannotEnableHurtPolicyThroughAuthoredProperties() {
        final var document = JsonParser.parseString(UI).getAsJsonObject();
        document.getAsJsonObject("small_chest_screen").addProperty("close_on_player_hurt", true);
        document.getAsJsonObject("small_chest_screen").addProperty("native_hurt_policy", 1);
        final var ui = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", document.toString().getBytes(StandardCharsets.UTF_8)))));
        final var view = menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 0);
        assertEquals(1, ui.resolve(view).getAsJsonObject("root").get("native_hurt_policy").getAsInt());
    }

    @Test
    void virtualContainerGridExposesOnlyServerSlotsAndKeepsPlayerSlotsAfterThem() {
        Assumptions.assumeTrue(ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        for (final int count : List.of(1, 10, 27, 35, 44, 54)) {
            final var scene = ui.resolveScene(menu(ContainerUi.Kind.VIRTUAL_CONTAINER, "Choose", 4, count));
            assertNotNull(scene);
            assertTrue(scene.getAsJsonArray("missing_templates").isEmpty());
            final var controls = nodes(scene.getAsJsonObject("root"));
            final var slots = controls.stream().filter(node -> node.has("inventory_slot")).toList();
            assertEquals(IntStream.range(0, count).boxed().collect(Collectors.toSet()),
                    slots.stream().filter(node -> "virtual_container_items".equals(JsonUiProgram.string(node, "collection")))
                            .map(node -> node.get("inventory_slot").getAsInt()).collect(Collectors.toSet()));
            assertEquals(IntStream.range(0, count + 36).boxed().collect(Collectors.toSet()),
                    slots.stream().map(node -> node.get("inventory_slot").getAsInt()).collect(Collectors.toSet()));
        }
    }

    @Test
    void bundledStorageFamiliesRetainActualSlotBindingsAcrossTransport() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        for (final var kind : ContainerUi.Kind.values()) {
            if (kind.logical()) {
                continue;
            }
            final var view = menu(kind, "Container", 16);
            assertTrue(ui.presents(kind), kind.name());
            final var scene = ui.resolveScene(view);
            assertNotNull(scene, kind.name());
            assertTrue(scene.getAsJsonObject("root").get("close_on_player_hurt").getAsBoolean(), kind.name());
            assertEquals(1, scene.getAsJsonObject("root").get("native_hurt_policy").getAsInt(), kind.name());
            final var backdrop = nodes(scene.getAsJsonObject("root")).stream()
                    .filter(node -> "bg_no_safezone_screen_panel".equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow();
            assertEquals(.4F, backdrop.get("alpha").getAsFloat(), kind.name());
            assertTrue(backdrop.has("animation_program"), kind.name());
            assertTrue(scene.getAsJsonArray("missing_templates").isEmpty(), kind.name());
            final Set<Integer> slots = nodes(scene.getAsJsonObject("root")).stream()
                    .filter(node -> node.has("inventory_slot"))
                    .map(node -> node.get("inventory_slot").getAsInt())
                    .collect(Collectors.toSet());
            // The crafter's output preview draws Java's result slot after the player inventory.
            assertEquals(IntStream.range(0, kind.containerSlots() + 36 + kind.extraSlots())
                    .boxed().collect(Collectors.toSet()), slots, kind.name());
        }
    }

    @Test
    void brewingBindsFixedAndIndexedSlotsAndRefreshesNativeImageIndicators() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final var initial = menu(ContainerUi.Kind.BREWING_STAND, "Brewing", 0);
        final var scene = ui.resolveScene(new ContainerUi.MenuView(initial.menuId(), initial.kind(), initial.title(),
                initial.slots(), initial.cursor(), List.of(200, 19, 20)));
        final var controls = nodes(scene.getAsJsonObject("root"));
        final var indicators = controls.stream().filter(node -> node.has("clip_ratio"))
                .collect(Collectors.toMap(node -> node.get("name").getAsString(),
                        node -> node.get("clip_ratio").getAsFloat()));
        assertEquals(.5F, indicators.get("brewing_arrow_full_image"));
        assertEquals(9F / 29F, indicators.get("bubbles_full_image"));
        assertEquals(1F / 22F, indicators.get("brewing_fuel_bar_full_image"));
        final var fixed = controls.stream().filter(node -> node.has("inventory_actions")
                        && Set.of("brewing_input_item", "brewing_fuel_item").contains(node.get("collection").getAsString()))
                .map(node -> node.get("inventory_slot").getAsInt()).collect(Collectors.toSet());
        assertEquals(Set.of(3, 4), fixed);
        final var bottles = controls.stream().filter(node -> "item_cell_overlay_ref".equals(JsonUiProgram.string(node, "name"))
                        && "brewing_result_items".equals(JsonUiProgram.string(node, "collection")))
                .collect(Collectors.toMap(node -> node.get("inventory_slot").getAsInt(),
                        node -> node.get("visible").getAsBoolean()));
        assertEquals(Map.of(0, true, 1, false, 2, false), bottles);
        final var idle = nodes(ui.resolveScene(initial).getAsJsonObject("root"));
        idle.stream().filter(node -> node.has("clip_ratio")).forEach(node -> assertEquals(1F, node.get("clip_ratio").getAsFloat()));
    }

    @Test
    void grindstoneResultSlotTakesItsOutputThroughTheSharedContainerAction() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final var scene = ui.resolveScene(menu(ContainerUi.Kind.GRINDSTONE, "Grindstone", 1));
        final var result = nodes(scene.getAsJsonObject("root")).stream()
                .filter(node -> node.has("inventory_actions") && node.get("inventory_slot").getAsInt() == 2)
                .findFirst().orElseThrow();
        final Set<String> actions = new HashSet<>();
        result.getAsJsonArray("inventory_actions").forEach(action -> actions.add(JsonUiProgram.string(action.getAsJsonObject(), "to_button_id")));
        assertTrue(actions.containsAll(Set.of("button.container_take_all_place_all", "button.container_take_half_place_one",
                "button.coalesce_stack")), actions.toString());
        result.getAsJsonArray("button_mappings").forEach(element -> {
            final var mapping = element.getAsJsonObject();
            final boolean ignored = mapping.has("ignored") && mapping.get("ignored").getAsBoolean();
            assertFalse(!ignored && JsonUiProgram.string(mapping, "to_button_id").startsWith("button.grindstone_"), mapping.toString());
        });
    }

    @Test
    void grindstoneCrossesOutAnEmptyResultOnlyWhileAnInputHoldsAnItem() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        assertFalse(grindstoneCrossOut(ui, 0, 0, 0));
        assertTrue(grindstoneCrossOut(ui, 1, 0, 0));
        assertTrue(grindstoneCrossOut(ui, 0, 1, 0));
        assertFalse(grindstoneCrossOut(ui, 1, 1, 1));
    }

    @Test
    void cartographyShowsTheMapImageAndDescriptionOfItsMode() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final var view = menu(ContainerUi.Kind.CARTOGRAPHY, "Cartography", 1);
        final var scene = ui.resolveScene(new ContainerUi.MenuView(view.menuId(), view.kind(), view.title(), view.slots(),
                view.cursor(), List.of(CartographyUi.EXTEND)));
        final var controls = nodes(scene.getAsJsonObject("root"));
        final var description = controls.stream()
                .filter(node -> "output_description_label".equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow();
        assertEquals("map.extendAndClear", JsonUiProgram.string(description, "text"));
        final Set<String> maps = new HashSet<>();
        controls.stream().filter(node -> JsonUiProgram.string(node, "name").endsWith("_map")
                        && node.has("visible") && node.get("visible").getAsBoolean())
                .forEach(node -> maps.add(JsonUiProgram.string(node, "name")));
        assertTrue(maps.size() == 1, maps.toString());
        assertThrows(IllegalArgumentException.class, () -> ui.resolveScene(new ContainerUi.MenuView(view.menuId(), view.kind(),
                view.title(), view.slots(), view.cursor(), List.of(7))));
    }

    @Test
    void smithingShowsTemplateOverlaysAndCrossesOutFullTablesWithoutResults() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final var empty = smithing(ui, List.of(0, 0, 0, 0), 0);
        assertTrue(empty.get("templates"));
        assertFalse(empty.get("armors") || empty.get("tools") || empty.get("ingot") || empty.get("all") || empty.get("cross"));
        final var upgrade = smithing(ui, List.of(1, 0, 0, 0), 1);
        assertTrue(upgrade.get("tools") && upgrade.get("ingot"));
        assertFalse(upgrade.get("templates") || upgrade.get("armors") || upgrade.get("all"));
        final var trim = smithing(ui, List.of(1, 0, 0, 0), 2);
        assertTrue(trim.get("armors") && trim.get("all"));
        assertFalse(trim.get("tools") || trim.get("ingot"));
        assertTrue(smithing(ui, List.of(1, 1, 1, 0), 2).get("cross"));
        assertFalse(smithing(ui, List.of(1, 1, 1, 1), 2).get("cross"));
    }

    private static Map<String, Boolean> smithing(final ContainerUi ui, final List<Integer> counts, final int type) {
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        for (int index = 0; index < 4 + 36; index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index < 4 ? counts.get(index) : 0))));
        }
        final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.SMITHING_TABLE, "Smithing", slots, Map.of(), List.of(type)));
        final var controls = nodes(scene.getAsJsonObject("root"));
        final Function<String, Boolean> visible = name -> controls.stream()
                .filter(node -> name.equals(JsonUiProgram.string(node, "name"))).findFirst()
                .map(node -> node.has("visible") && node.get("visible").getAsBoolean()).orElse(false);
        return Map.of("templates", visible.apply("templates"), "armors", visible.apply("armors"),
                "tools", visible.apply("armors_and_tools"), "ingot", visible.apply("ingot"),
                "all", visible.apply("all_materials"), "cross", visible.apply("cross_out_icon"));
    }

    @Test
    void crafterShowsDisabledSlotButtonsThePoweredArrowAndTheJavaResultSlot() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final var view = menu(ContainerUi.Kind.CRAFTER, "Crafter", 1);
        final var scene = ui.resolveScene(new ContainerUi.MenuView(view.menuId(), view.kind(), view.title(), view.slots(),
                view.cursor(), List.of(0b000000101, 1)));
        final var controls = nodes(scene.getAsJsonObject("root"));
        final Set<String> visible = new HashSet<>();
        controls.stream().filter(node -> JsonUiProgram.string(node, "name").startsWith("disabled_slot_")
                && node.has("visible") && node.get("visible").getAsBoolean())
                .forEach(node -> visible.add(JsonUiProgram.string(node, "name")));
        assertEquals(Set.of("disabled_slot_0_button", "disabled_slot_2_button"), visible);
        final var arrow = controls.stream().filter(node -> "redstone_wire_line".equals(JsonUiProgram.string(node, "name")))
                .findFirst().orElseThrow();
        assertTrue(arrow.toString().contains("redstone_arrow_powered"), arrow.toString());
        assertTrue(controls.stream().anyMatch(node -> "output_slot".equals(JsonUiProgram.string(node, "name"))
                && node.has("inventory_slot") && node.get("inventory_slot").getAsInt() == 45));
    }

    @Test
    void stonecutterListsEachRecipeOptionAndInvertsTheSelectedCell() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        for (int index = 0; index < 2 + 36 + 3; index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index == 39 ? 2 : 1))));
        }
        final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.STONECUTTER, "Stonecutter", slots, Map.of(), List.of(1, 3)));
        final var controls = nodes(scene.getAsJsonObject("root"));
        assertTrue(scene.getAsJsonArray("missing_templates").isEmpty());
        assertEquals(Set.of(0, 1, 2), controls.stream().filter(node -> node.has("option_slot"))
                .map(node -> node.get("option_slot").getAsInt()).collect(Collectors.toSet()));
        // Options are display-only; only the input, result and player inventory address Java slots.
        assertTrue(controls.stream().filter(node -> node.has("inventory_slot"))
                .allMatch(node -> node.get("inventory_slot").getAsInt() < 38));
        // The cell backgrounds resolve to pack textures; only the selected cell uses the inverted image.
        final List<String> textures = controls.stream().filter(node -> "stones".equals(JsonUiProgram.string(node, "collection"))
                        && "bg".equals(JsonUiProgram.string(node, "name")))
                .sorted(Comparator.comparingInt(node -> node.get("collection_index").getAsInt()))
                .map(node -> JsonUiProgram.string(node, "texture")).toList();
        assertEquals(3, textures.size(), textures.toString());
        assertEquals(textures.get(0), textures.get(2));
        assertNotEquals(textures.get(0), textures.get(1));
        assertThrows(IllegalArgumentException.class, () -> new ContainerUi.MenuView(7, ContainerUi.Kind.STONECUTTER, "Stonecutter",
                slots, Map.of(), List.of(3, 3)));
    }

    @Test
    void loomListsEachPatternOptionAndShowsEmptyInputOverlays() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        // A banner in the input slot; dye and pattern item slots stay empty.
        for (int index = 0; index < 4 + 36 + 2; index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index == 0 || index >= 40 ? 1 : 0))));
        }
        final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.LOOM, "Loom", slots, Map.of(), List.of(0, 2)));
        final var controls = nodes(scene.getAsJsonObject("root"));
        assertTrue(scene.getAsJsonArray("missing_templates").isEmpty());
        assertEquals(Set.of(0, 1), controls.stream().filter(node -> node.has("option_slot")
                        && "banner_pattern_renderer".equals(JsonUiProgram.string(node, "renderer")))
                .map(node -> node.get("option_slot").getAsInt()).collect(Collectors.toSet()));
        final List<String> textures = controls.stream().filter(node -> "patterns".equals(JsonUiProgram.string(node, "collection"))
                        && "bg".equals(JsonUiProgram.string(node, "name")))
                .sorted(Comparator.comparingInt(node -> node.get("collection_index").getAsInt()))
                .map(node -> JsonUiProgram.string(node, "texture")).toList();
        assertEquals(2, textures.size(), textures.toString());
        assertNotEquals(textures.get(0), textures.get(1));
        final Map<String, Boolean> overlays = new HashMap<>();
        controls.stream().filter(node -> "item_cell_overlay_ref".equals(JsonUiProgram.string(node, "name"))
                        && JsonUiProgram.string(node, "collection").startsWith("loom_"))
                .forEach(node -> overlays.put(JsonUiProgram.string(node, "collection"), !node.has("visible") || node.get("visible").getAsBoolean()));
        assertEquals(Map.of("loom_input_items", false, "loom_dye_items", true, "loom_material_items", true), overlays);

        // Removing the flower template keeps the selected pattern but marks the empty slot.
        slots.set(2, new ContainerUi.Slot(2, Map.of("#inventory_stack_count", new JsonPrimitive(0),
                "#container_cell_background_texture", new JsonPrimitive("textures/ui/cell_image_red"))));
        final var missing = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.LOOM, "Loom", slots, Map.of(), List.of(1, 2)));
        assertTrue(nodes(missing.getAsJsonObject("root")).stream().anyMatch(node ->
                "loom_material_items".equals(JsonUiProgram.string(node, "collection"))
                        && JsonUiProgram.textureId("textures/ui/cell_image_red").equals(JsonUiProgram.string(node, "texture"))));
    }

    @Test
    void enchantingOptionsFollowTheNativeLapisLevelAndCreativeRules() {
        assertEquals(3, ContainerUi.Controller.enchantStatus(0, 0, 3, 30, false));
        assertEquals(0, ContainerUi.Controller.enchantStatus(1, 5, 2, 5, false));
        assertEquals(1, ContainerUi.Controller.enchantStatus(2, 5, 2, 30, false));
        assertEquals(2, ContainerUi.Controller.enchantStatus(0, 9, 3, 8, false));
        assertEquals(0, ContainerUi.Controller.enchantStatus(2, 30, 0, 0, true));
    }

    @Test
    void enchantingRowsShowSelectableUnselectableAndAbsentOptions() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        for (int index = 0; index < 2 + 36; index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index < 2 ? 1 : 0))));
        }
        for (int index = 0; index < 3; index++) {
            slots.add(new ContainerUi.Slot(38 + index, Map.of("#runes", new JsonPrimitive("rune" + index))));
        }
        // Two lapis and level 10: the first row is selectable, the second lacks levels and the third is absent.
        final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.ENCHANTING, "Enchant", slots, Map.of(),
                List.of(3, 12, 0, 2, 10, 0)));
        final var controls = nodes(scene.getAsJsonObject("root"));
        assertTrue(scene.getAsJsonArray("missing_templates").isEmpty());
        final Map<String, Set<Integer>> visible = new HashMap<>();
        controls.stream().filter(node -> Set.of("selectable_button", "unselectable_button").contains(JsonUiProgram.string(node, "name"))
                        && (!node.has("visible") || node.get("visible").getAsBoolean()))
                .forEach(node -> visible.computeIfAbsent(JsonUiProgram.string(node, "name"), key -> new HashSet<>())
                        .add(node.get("collection_index").getAsInt()));
        assertEquals(Map.of("selectable_button", Set.of(0), "unselectable_button", Set.of(1)), visible);
        assertTrue(controls.stream().anyMatch(node -> "label".equals(JsonUiProgram.string(node, "type"))
                && "12".equals(JsonUiProgram.string(node, "text"))));
        assertTrue(controls.stream().anyMatch(node -> "label".equals(JsonUiProgram.string(node, "type"))
                && "rune0".equals(JsonUiProgram.string(node, "text"))));
    }

    @Test
    void anvilShowsTheCostInGreenOnlyWhenTheResultIsAffordable() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        for (int index = 0; index < 3 + 36; index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index == 0 || index == 2 ? 1 : 0))));
        }
        for (final var data : List.of(List.of(2, 5, 0), List.of(6, 5, 0), List.of(41, 50, 0))) {
            final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.ANVIL, "Anvil", slots, Map.of(), data));
            final var labels = nodes(scene.getAsJsonObject("root")).stream()
                    .filter(node -> JsonUiProgram.string(node, "name").startsWith("cost_label_")
                            && (!node.has("visible") || node.get("visible").getAsBoolean()))
                    .map(node -> JsonUiProgram.string(node, "name") + "=" + JsonUiProgram.string(node, "text")).toList();
            assertEquals(1, labels.size(), labels.toString());
            final boolean affordable = data.getFirst() <= data.get(1) && data.getFirst() < 40;
            assertTrue(labels.getFirst().startsWith(affordable ? "cost_label_1=" : "cost_label_0="), labels.toString());
            // Without a language pack the label keeps its key; the expensive state uses its own text.
            assertTrue(labels.getFirst().endsWith(data.getFirst() < 40 ? "container.repair.cost" : "container.repair.expensive"),
                    labels.toString());
        }
    }

    @Test
    void anvilNameBoxIsLockedUntilTheInputHoldsAnItem() {
        // A paired 1.26.60.5 capture draws the locked edit box over an empty anvil input.
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        for (final int input : new int[]{0, 1}) {
            final List<ContainerUi.Slot> slots = new ArrayList<>();
            for (int index = 0; index < 3 + 36; index++) {
                slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index == 0 ? input : 0))));
            }
            final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.ANVIL, "Anvil", slots, Map.of(), List.of(0, 5, 0)));
            final var box = nodes(scene.getAsJsonObject("root")).stream()
                    .filter(node -> "edit_box".equals(JsonUiProgram.string(node, "type"))).findFirst().orElseThrow();
            assertEquals(input > 0, box.get("enabled").getAsBoolean());
        }
    }

    @Test
    void beaconUnlocksEffectButtonsByPyramidLevel() {
        // A 1.26.60.5 capture of a one-level pyramid shows speed and haste open, the other primaries and regeneration
        // locked and no extra button.
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var panels = beaconPanels(List.of(1, 0, 0, 0), 0);
        for (final String name : List.of("speed", "haste")) {
            assertTrue(panels.get(name).get("enabled").getAsBoolean(), name);
        }
        for (final String name : List.of("resist", "jump", "strength", "regen")) {
            assertFalse(panels.get(name).get("enabled").getAsBoolean(), name);
            assertTrue(beaconToggle(panels.get(name)).get("visible").getAsBoolean(), name);
        }
        assertFalse(beaconToggle(panels.get("extra")).get("visible").getAsBoolean());
        assertTrue(beaconPanels(List.of(2, 0, 0, 0), 0).get("jump").get("enabled").getAsBoolean());
    }

    @Test
    void beaconExtraButtonOffersThePrimaryEffectAtLevelTwo() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var panels = beaconPanels(List.of(4, 2, 2, 1), 1);
        assertTrue(beaconToggle(panels.get("haste")).get("toggle_state").getAsBoolean());
        assertFalse(beaconToggle(panels.get("speed")).get("toggle_state").getAsBoolean());
        final var extra = beaconToggle(panels.get("extra"));
        assertTrue(extra.get("visible").getAsBoolean());
        assertTrue(extra.get("toggle_state").getAsBoolean());
        assertFalse(beaconToggle(panels.get("regen")).get("toggle_state").getAsBoolean());
        final var images = nodes(panels.get("extra")).stream().filter(node -> JsonUiProgram.string(node, "name").endsWith("_secondary")
                && node.get("visible").getAsBoolean()).map(node -> JsonUiProgram.string(node, "name")).toList();
        assertEquals(List.of("haste_secondary"), images);
        assertTrue(nodes(panels.get("extra")).stream().anyMatch(node -> "potion.digSpeed potion.potency.1".equals(JsonUiProgram.string(node, "hover_text"))));
        // Switching the primary keeps the stale secondary, which then no longer selects the extra button.
        assertFalse(beaconToggle(beaconPanels(List.of(4, 1, 2, 1), 1).get("extra")).get("toggle_state").getAsBoolean());
    }

    @Test
    void beaconConfirmNeedsPaymentAndChangedPoweredSelection() {
        // Native keeps the confirm button locked after a confirm until the selection changes, even with a new payment.
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        assertTrue(beaconConfirm(List.of(1, 1, 0, 1), 1));
        assertFalse(beaconConfirm(List.of(1, 1, 0, 1), 0));
        assertFalse(beaconConfirm(List.of(1, 1, 0, 0), 1));
        assertFalse(beaconConfirm(List.of(1, 0, 0, 1), 1));
        // A primary the pyramid can no longer power does not count.
        assertFalse(beaconConfirm(List.of(2, 5, 0, 1), 1));
        assertTrue(beaconPanels(List.of(1, 0, 0, 0), 0).get("cancel").get("enabled").getAsBoolean());
    }

    private static Map<String, JsonObject> beaconPanels(final List<Integer> data, final int payment) {
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        for (int index = 0; index < 1 + 36; index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index == 0 ? payment : 0))));
        }
        final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.BEACON, "Beacon", slots, Map.of(), data));
        final Map<String, JsonObject> panels = new HashMap<>();
        nodes(scene.getAsJsonObject("root")).stream().filter(node -> JsonUiProgram.string(node, "name").endsWith("_panel"))
                .forEach(node -> panels.put(JsonUiProgram.string(node, "name").replace("_panel", ""), node));
        return panels;
    }

    private static JsonObject beaconToggle(final JsonObject panel) {
        return nodes(panel).stream().filter(node -> "toggle".equals(JsonUiProgram.string(node, "type"))).findFirst().orElseThrow();
    }

    private static boolean beaconConfirm(final List<Integer> data, final int payment) {
        final var confirm = beaconPanels(data, payment).get("confirm");
        final boolean active = nodes(confirm).stream().anyMatch(node -> "active_button".equals(JsonUiProgram.string(node, "name"))
                && node.get("visible").getAsBoolean());
        final boolean locked = nodes(confirm).stream().anyMatch(node -> "inactive_button".equals(JsonUiProgram.string(node, "name"))
                && node.get("visible").getAsBoolean());
        assertNotEquals(active, locked);
        return active;
    }

    private static boolean grindstoneCrossOut(final ContainerUi ui, final int input, final int additional, final int result) {
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        final int[] counts = {input, additional, result};
        for (int index = 0; index < 3 + 36; index++) {
            slots.add(new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(index < 3 ? counts[index] : 0))));
        }
        final var scene = ui.resolveScene(new ContainerUi.MenuView(7, ContainerUi.Kind.GRINDSTONE, "Grindstone", slots, Map.of(), List.of()));
        return nodes(scene.getAsJsonObject("root")).stream()
                .filter(node -> "cross_out_icon".equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow()
                .get("visible").getAsBoolean();
    }

    @Test
    void sharedFormBindingsDoNotInventRowsOrHideInventoryActions() {
        final String shared = UI.replace("\"cell\":{\"type\":\"button\",", """
                "cell":{"type":"button","bindings":[
                  {"binding_type":"collection_details","binding_collection_name":"form_buttons"},
                  {"binding_type":"collection","binding_collection_name":"custom_form",
                   "binding_name":"#custom_toggle_state","binding_name_override":"#unused_form_state"}],
                """.strip());
        final var ui = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", shared.getBytes(StandardCharsets.UTF_8)))));
        final var view = menu(ContainerUi.Kind.CHEST_3_ROWS, "Shared controls", 16);
        final var scene = ui.resolveScene(view);
        final var controls = nodes(scene.getAsJsonObject("root"));
        final var slots = controls.stream().filter(node -> node.has("inventory_actions"))
                .map(node -> node.get("inventory_slot").getAsInt()).collect(Collectors.toSet());
        assertEquals(63, slots.size());
        final var unknown = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json",
                shared.replace("\"collection_name\":\"container_items\"", "\"collection_name\":\"unrecognized_controller\"").getBytes(StandardCharsets.UTF_8)))));
        assertThrows(IllegalArgumentException.class, () -> unknown.resolveScene(view));
    }

    @Test
    void chestFamiliesKeepDistinctActualSlotAddressesAndMirroredControls() {
        for (final ContainerUi.Kind kind : List.of(ContainerUi.Kind.CHEST_3_ROWS, ContainerUi.Kind.CHEST_6_ROWS)) {
            final int external = kind.containerSlots();
            final var scene = ui().resolve(menu(kind, "Actual title", 16));
            assertNotNull(scene);
            assertEquals(7, scene.get("menu_id").getAsInt());
            final List<JsonObject> nodes = nodes(scene.getAsJsonObject("root"));
            final Set<Integer> addresses = nodes.stream().filter(node -> node.has("inventory_slot"))
                    .map(node -> node.get("inventory_slot").getAsInt()).collect(Collectors.toSet());
            assertEquals(external + 36, addresses.size());
            assertTrue(addresses.containsAll(IntStream.range(0, external + 36).boxed().toList()));
            final var mirrors = nodes.stream().filter(node -> "mirror".equals(JsonUiProgram.string(node, "name"))).toList();
            assertEquals(1, mirrors.size());
            assertEquals(external + 29, mirrors.getFirst().get("inventory_slot").getAsInt());
            assertEquals("hotbar_items", mirrors.getFirst().get("collection").getAsString());
            assertEquals(2, mirrors.getFirst().getAsJsonArray("inventory_actions").size());
            assertTrue(nodes.stream().anyMatch(node -> node.has("inventory_cursor") && node.get("inventory_cursor").getAsBoolean()));
            assertTrue(nodes.stream().anyMatch(node -> "close".equals(JsonUiProgram.string(node, "inventory_command"))));
            assertFalse(nodes.stream().anyMatch(node -> node.has("action") || node.has("input")));
            assertFalse(scene.has("form") || scene.has("values"));
        }
    }

    @Test
    void resolvedMappingsPreserveCloseInputAndIgnoredUnknownActionsAcrossExports() {
        final String definitions = UI.replace("\"close\":{\"type\":\"button\",\"button_mappings\":[{\"to_button_id\":\"button.menu_exit\"}]}", """
                "close":{"type":"button","$pressed_button_name":"button.menu_exit",
                  "$source":"button.menu_select","$mapping":"pressed","$ignored":true,
                  "button_mappings":[{"from_button_id":"$source","to_button_id":"$pressed_button_name","mapping_type":"$mapping"},
                    {"to_button_id":"button.unsupported","ignored":"$ignored"}]}
                """.strip());
        final var ui = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", definitions.getBytes(StandardCharsets.UTF_8)))));
        for (final var kind : List.of(ContainerUi.Kind.CHEST_3_ROWS, ContainerUi.Kind.CHEST_6_ROWS)) {
            final var view = menu(kind, "Actual", 1);
            final var scene = ui.resolve(view);
            assertNotNull(scene);
            final var close = nodes(scene.getAsJsonObject("root")).stream()
                    .filter(node -> "close".equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow();
            assertEquals("close", close.get("inventory_command").getAsString());
            final var mapping = close.getAsJsonArray("button_mappings").get(0).getAsJsonObject();
            assertEquals("button.menu_select", mapping.get("from_button_id").getAsString());
            assertEquals("button.menu_exit", mapping.get("to_button_id").getAsString());
            assertEquals("pressed", mapping.get("mapping_type").getAsString());
            final var ignored = close.getAsJsonArray("button_mappings").get(1).getAsJsonObject();
            assertTrue(ignored.get("ignored").getAsJsonPrimitive().isBoolean());
            assertTrue(ignored.get("ignored").getAsBoolean());
            assertEquals("button.unsupported", ignored.get("to_button_id").getAsString());
            assertEquals(scene, ui.resolve(view));
        }
    }

    @Test
    void livePresentationChangesResolveWithoutChangingSlotIdentityOrResponseDomain() {
        final var first = ui().resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Initial", 16));
        final var second = ui().resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Alternative", 8));
        assertNotNull(second);
        assertEquals(220, content(second).getAsJsonArray("size").get(0).getAsInt());
        for (final var scene : List.of(first, second)) {
            final var nodes = nodes(scene.getAsJsonObject("root"));
            final var count = nodes.stream().filter(node -> node.has("inventory_slot") && node.get("inventory_slot").getAsInt() == 0
                    && "count".equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow();
            assertEquals(scene == first ? "16" : "8", count.get("text").getAsString());
            final var bar = nodes.stream().filter(node -> node.has("inventory_slot") && node.get("inventory_slot").getAsInt() == 0
                    && "durability".equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow();
            assertTrue(bar.get("touch_progress_bar_visible").getAsBoolean());
            assertEquals(100, bar.get("progress_bar_total_amount").getAsInt());
            assertEquals(45, bar.get("progress_bar_current_amount").getAsInt());
            assertTrue(bar.getAsJsonObject("property_bag").get("is_durability").getAsBoolean());
            assertTrue(bar.getAsJsonObject("property_bag").get("round_value").getAsBoolean());
        }
    }

    @Test
    void presentsOnlyKindsWhoseAuthoredScreenTheProgramDefines() {
        for (final var kind : List.of(ContainerUi.Kind.CHEST_3_ROWS, ContainerUi.Kind.CHEST_6_ROWS)) {
            assertTrue(ui().presents(kind));
        }
        assertFalse(new ContainerUi(new JsonUiProgram(List.of())).presents(ContainerUi.Kind.CHEST_3_ROWS));
    }

    @Test
    void messageRawTitleDrivesConditionsWhileLocalizationOnlyChangesCaption() {
        final String declarations = UI.replace("($container_title = 'Alternative')",
                "(($container_title = 'Alternative') and ($thistext = 'Alternative'))")
                .replace("\"text\":\"$container_title\"", "\"text\":\"$container_title\",\"localize\":\"$localize_title\"");
        final var program = new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", declarations.getBytes(StandardCharsets.UTF_8))),
                key -> key.equals("Alternative") ? "Translated caption" : key);
        for (final boolean localize : List.of(false, true)) {
            // The presentation message carries the raw title and localization flag; the Java caption does not decide them.
            final var scene = ContainerUi.forContext(program, new ContainerUi.Title("Alternative", localize), false)
                    .resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Unrelated Java caption", 8));
            assertNotNull(scene);
            assertEquals(220, content(scene).getAsJsonArray("size").get(0).getAsInt());
            final var caption = nodes(scene.getAsJsonObject("root")).stream()
                    .filter(node -> "title".equals(JsonUiProgram.string(node, "name"))).findFirst().orElseThrow();
            assertEquals(localize ? "Translated caption" : "Alternative", caption.get("text").getAsString());
            assertFalse(caption.get("localize").getAsBoolean());
        }
    }

    @Test
    void titleBoundsMatchTheMenu() {
        assertEquals(8192, new ContainerUi.Title("x".repeat(8192), true).raw().length());
        assertThrows(IllegalArgumentException.class, () -> new ContainerUi.Title("x".repeat(8193), true));
        assertThrows(IllegalArgumentException.class, () -> new ContainerUi.Title(null, true));
    }

    @Test
    void countProvenanceRetainsActualSourcesWithoutSuppressingOtherNumericLabels() {
        final String definitions = UI.replace("\"text\":\"$container_title\"", "\"text\":\"#inventory_selected_item_stack_count\"")
                .replace("{\"count\":{", "{\"direct\":{\"type\":\"label\",\"$source\":\"#inventory_stack_count\",\"text\":\"$source\"}},"
                        + "{\"number\":{\"type\":\"label\",\"text\":\"16\"}},"
                        + "{\"override\":{\"type\":\"label\",\"text\":\"#inventory_stack_count\",\"bindings\":["
                        + "{\"binding_name\":\"#item_durability_current_amount\",\"binding_name_override\":\"#text\"}]}},{\"count\":{");
        final var ui = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", definitions.getBytes(StandardCharsets.UTF_8)))));
        final var scene = ui.resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 16));
        assertNotNull(scene);
        for (final var node : nodes(scene.getAsJsonObject("root"))) {
            switch (JsonUiProgram.string(node, "name")) {
                case "count", "direct" -> assertEquals("slot", node.get("inventory_count").getAsString());
                case "title" -> assertEquals("cursor", node.get("inventory_count").getAsString());
                case "number", "override" -> assertFalse(node.has("inventory_count"));
                default -> { }
            }
        }
    }

    @Test
    void partialPackLabelsRetainCountSourcesAndTitlesForBothChestFamilies() {
        final String lower = """
                {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[{"content@$screen_content":{}}],"$screen_content":"chest.panel"},
                 "large_chest_screen":{"type":"screen","controls":[{"content@$screen_content":{}}],"$screen_content":"chest.panel"},
                 "small_chest_panel@chest.panel":{},"large_chest_panel@chest.panel":{},
                 "panel":{"type":"panel","controls":[{"title@chest.title":{}},
                   {"external":{"type":"grid","collection_name":"container_items","grid_item_template":"chest.cell"}},
                   {"storage":{"type":"grid","collection_name":"inventory_items","grid_item_template":"chest.cell"}},
                   {"hotbar":{"type":"grid","collection_name":"hotbar_items","grid_item_template":"chest.cell"}}]},
                 "title":{"type":"label","text":"$container_title","color":[1,1,1]},
                 "cell":{"type":"panel","controls":[{"count@chest.count_label":{}}]},
                 "count_label":{"type":"label","$source|default":"#inventory_stack_count","text":"$source",
                   "bindings":[{"binding_name":"$source","binding_type":"collection","binding_collection_name":"$item_collection_name"}]}}
                """;
        final String upper = """
                {"namespace":"chest","title":{"text":"$container_title"},
                 "count_label":{"$font|default":"small","font_size":"$font","offset":[2,3]}}
                """;
        final var ui = new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", lower.getBytes(StandardCharsets.UTF_8)),
                Map.of("ui/chest_screen.json", upper.getBytes(StandardCharsets.UTF_8)))));
        for (final ContainerUi.Kind kind : List.of(ContainerUi.Kind.CHEST_3_ROWS, ContainerUi.Kind.CHEST_6_ROWS)) {
            final var view = menu(kind, "Actual title", 16);
            final var scene = ui.resolve(view);
            assertNotNull(scene);
            final var labels = nodes(scene.getAsJsonObject("root")).stream()
                    .filter(node -> "label".equals(JsonUiProgram.string(node, "type"))).toList();
            final var counts = labels.stream().filter(node -> node.has("inventory_count")).toList();
            assertEquals(view.slots().size(), counts.size());
            assertEquals(16, counts.getFirst().get("text").getAsInt());
            assertTrue(counts.stream().allMatch(node -> "slot".equals(node.get("inventory_count").getAsString())));
            assertTrue(counts.stream().allMatch(node -> "small".equals(node.get("font_size").getAsString())));
            assertEquals(2, counts.getFirst().getAsJsonArray("offset").get(0).getAsInt());
            final var titles = labels.stream().filter(node -> "title".equals(JsonUiProgram.string(node, "name"))).toList();
            assertEquals(1, titles.size());
            assertEquals("Actual title", titles.getFirst().get("text").getAsString());
        }
    }

    private static ContainerUi manualGrid(final String controls) {
        final String definitions = """
                {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[{"content@$screen_content":{}}],"$screen_content":"chest.panel"},
                 "panel":{"type":"grid","collection_name":"container_items","grid_dimensions":[1000000,1],
                   "maximum_grid_items":1,"controls":%s},"small_chest_panel@chest.panel":{},
                 "cell":{"type":"button","button_mappings":[{"to_button_id":"button.container_take_all_place_all"}],
                   "controls":[{"count":{"type":"label","bindings":[
                     {"binding_name":"#inventory_stack_count","binding_name_override":"#text"}]}}]}}
                """.formatted(controls);
        return new ContainerUi(new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", definitions.getBytes(StandardCharsets.UTF_8)))));
    }

    @Test
    void manualItemDescriptionsCanDriveReadOnlyScreensWithoutGrantingClicks() {
        final String document = """
                {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[
                  {"data":{"type":"grid","collection_name":"container_items","grid_dimensions":[9,3],"controls":[
                    {"detail":{"type":"panel","grid_position":[1,1],"bindings":[
                      {"binding_type":"collection","binding_collection_name":"container_items","binding_name":"#hover_text"}]}}
                  ]}},
                  {"close":{"type":"button","button_mappings":[
                    {"from_button_id":"button.menu_select","to_button_id":"button.menu_exit","mapping_type":"pressed"}]}}
                ]}}
                """;
        final var program = new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", document.getBytes(StandardCharsets.UTF_8))));
        final var ui = ContainerUi.forContext(program, null, true);
        final var slots = IntStream.range(0, 63).mapToObj(index -> new ContainerUi.Slot(index,
                Map.of("#hover_text", new JsonPrimitive(index == 10 ? "12/25" : "")))).toList();
        final var view = new ContainerUi.MenuView(7, ContainerUi.Kind.CHEST_3_ROWS, "Progress", slots, Map.of(), List.of());
        final var scene = ui.resolve(view);
        final var controls = scene.getAsJsonObject("root").getAsJsonArray("children");
        final var detail = controls.get(0).getAsJsonObject().getAsJsonArray("children").get(0).getAsJsonObject();
        assertEquals("12/25", detail.get("hover_text").getAsString());
        assertEquals(new ContainerUi.ActionScope(true, Set.of(), Set.of(10)), ContainerUi.actionScope(scene, 27));

        final var close = controls.get(1).getAsJsonObject();
        close.addProperty("enabled", false);
        assertFalse(ContainerUi.actionScope(scene, 27).subset());
        close.addProperty("enabled", true);
        detail.addProperty("renderer", "inventory_item_renderer");
        assertFalse(ContainerUi.actionScope(scene, 27).subset());
    }

    @Test
    void globalShortcutsDoNotGrantAdditionalManualSlotClicks() {
        final String document = """
                {"namespace":"chest","small_chest_screen":{"type":"grid","collection_name":"container_items",
                  "grid_dimensions":[9,3],"controls":[
                    {"button":{"type":"button","grid_position":[1,1],"button_mappings":[
                      {"from_button_id":"button.slot1","to_button_id":"button.container_auto_place_one","mapping_type":"global"},
                      {"from_button_id":"button.menu_select","to_button_id":"button.container_auto_place_one","mapping_type":"pressed"}]}},
                    {"shortcut":{"type":"button","grid_position":[2,1],"button_mappings":[
                      {"from_button_id":"button.slot2","to_button_id":"button.container_auto_place_one","mapping_type":"global"}]}}]}}
                """;
        final var program = new JsonUiProgram(List.of(Map.of("ui/chest_screen.json", document.getBytes(StandardCharsets.UTF_8))));
        final var ui = ContainerUi.forContext(program, null, true);
        final var view = menu(ContainerUi.Kind.CHEST_3_ROWS, "Custom menu", 1);
        assertEquals(new ContainerUi.ActionScope(true, Set.of(10), Set.of(10, 11)),
                ContainerUi.actionScope(ui.resolve(view), view.containerSlots()));
    }

    @Test
    void manualGridPositionsSelectRealCollectionsBeforeDescendantBindings() {
        final var ui = manualGrid("""
                [{"back@chest.cell":{"grid_position":[18,0],"collection_index":2}},
                 {"identity@chest.cell":{"grid_position":[2,0]}},
                 {"hidden@chest.cell":{"grid_position":[7,0],"visible":false}},
                 {"ignored@chest.cell":{"grid_position":[2147483648,0],"ignored":true}}]
                """);
        final var view = menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 16);
        final var scene = ui.resolve(view);
        assertNotNull(scene);
        final var cells = content(scene).getAsJsonArray("children");
        assertEquals(3, cells.size());
        for (int index = 0; index < 3; index++) {
            final var cell = cells.get(index).getAsJsonObject();
            final int slot = new int[] {18, 2, 7}[index];
            assertEquals(slot, cell.get("inventory_slot").getAsInt());
            assertEquals(slot, cell.get("collection_index").getAsInt());
            assertEquals(index < 2, cell.get("visible").getAsBoolean());
            if (index < 2) {
                final var count = cell.getAsJsonArray("children").get(0).getAsJsonObject();
                assertEquals(slot, count.get("text").getAsInt());
                assertEquals(slot, count.get("inventory_slot").getAsInt());
            } else {
                assertTrue(cell.getAsJsonArray("children").isEmpty());
            }
        }
    }

    @Test
    void manualGridRowsAndNestedCollectionsKeepIndependentAddresses() {
        final var ui = manualGrid("""
                [{"nested":{"type":"grid","grid_position":[2,0],"collection_name":"hotbar_items",
                   "grid_dimensions":[4,2],"controls":[
                     {"selection@chest.cell":{"grid_position":[2,1]}},
                     {"mirror@chest.cell":{"grid_position":[0,0]}}]}}]
                """);
        final var scene = ui.resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 16));
        assertNotNull(scene);
        final var nested = content(scene).getAsJsonArray("children").get(0).getAsJsonObject();
        assertEquals(2, nested.get("inventory_slot").getAsInt());
        final var children = nested.getAsJsonArray("children");
        final var selected = children.get(0).getAsJsonObject();
        assertEquals(60, selected.get("inventory_slot").getAsInt());
        assertEquals(6, selected.get("collection_index").getAsInt());
        assertEquals(60, selected.getAsJsonArray("children").get(0).getAsJsonObject().get("text").getAsInt());
        assertEquals(54, children.get(1).getAsJsonObject().get("inventory_slot").getAsInt());
    }

    @Test
    void manualGridRejectsMalformedOverflowAndUnavailableAddresses() {
        for (final String position : List.of("[1.5,0]", "[1]", "[\"2\",0]", "[-1,0]", "[0,1]", "[2147483648,0]")) {
            assertNull(manualGrid("[{\"cell@chest.cell\":{\"grid_position\":" + position + "}}]")
                    .resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 16)), position);
        }
        final var overflow = manualGrid("[{\"cell@chest.cell\":{\"grid_position\":[0,2147483647]}}]");
        assertNull(overflow.resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 16)));
        final var unknown = manualGrid("[{\"cell@chest.cell\":{\"type\":\"grid\",\"collection_name\":\"unknown\",\"controls\":[{\"inner@chest.cell\":{}}]}}]");
        assertNull(unknown.resolve(menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 16)));
    }

    @Test
    void invalidAndIncompleteMenusCannotInventSlotAssociations() {
        final var complete = menu(ContainerUi.Kind.CHEST_3_ROWS, "Actual", 1);
        final var slots = new ArrayList<>(complete.slots());
        slots.removeFirst();
        assertThrows(IllegalArgumentException.class, () -> new ContainerUi.MenuView(7, complete.kind(), complete.title(), slots, Map.of(), complete.kind().initialData()));
        slots.add(slots.getFirst());
        assertThrows(IllegalArgumentException.class, () -> new ContainerUi.MenuView(7, complete.kind(), complete.title(), slots, Map.of(), complete.kind().initialData()));
        slots.set(0, new ContainerUi.Slot(80, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new ContainerUi.MenuView(7, complete.kind(), complete.title(), slots, Map.of(), complete.kind().initialData()));
    }

}
