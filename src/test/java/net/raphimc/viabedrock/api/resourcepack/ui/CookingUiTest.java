/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonNull;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CookingUiTest {

    @Test
    void desktopInventoryBackgroundsRemainIndependentOfRecipeAndSelectionState() {
        final var ui = new CookingUi(new JsonUiProgram(List.of(Map.of("ui/furnace_backgrounds.json", """
                {"namespace":"furnace","furnace_screen":{"$screen_content":"furnace.background_probe"},
                 "background_probe":{"type":"panel","controls":[
                   {"inventory":{"type":"grid","collection_name":"inventory_items","grid_item_template":"furnace.cell"}},
                   {"hotbar":{"type":"grid","collection_name":"hotbar_items","grid_item_template":"furnace.cell"}},
                   {"ingredient":{"type":"grid","collection_name":"furnace_ingredient_items","grid_item_template":"furnace.cell"}},
                   {"fuel":{"type":"grid","collection_name":"furnace_fuel_items","grid_item_template":"furnace.cell"}},
                   {"output":{"type":"grid","collection_name":"furnace_output_items","grid_item_template":"furnace.cell"}},
                   {"recipes":{"type":"grid","collection_name":"recipe_book","grid_item_template":"furnace.cell"}}
                 ]},"cell":{"type":"panel","layer":"#layer","bindings":[
                   {"binding_name":"#container_item_background","binding_name_override":"#layer"},
                   {"binding_name":"#is_recipe_selected_slot","binding_name_override":"#enabled"}
                 ]}}
                """.getBytes(StandardCharsets.UTF_8)))));
        final var initial = menu(CookingUi.Family.FURNACE);
        for (final int state : new int[]{Integer.MIN_VALUE, -1, 0, 1, 2, 3, 4, 5, 6, 7, Integer.MAX_VALUE}) {
            final var presentation = Map.<String, JsonElement>of(
                    "#container_item_background", new JsonPrimitive(state));
            final var slots = initial.slots().stream().map(slot -> new ContainerUi.Slot(slot.javaSlot(), presentation)).toList();
            final var catalog = initial.book().catalog().stream().map(recipe -> new CookingUi.Recipe(recipe.id(),
                    recipe.uniqueId(), recipe.priority(), recipe.unlocked(), recipe.outputName(), recipe.evaluation(), presentation)).toList();
            for (final String selected : List.of("inventory_items", "hotbar_items", "recipe_book", "furnace_ingredient_items")) {
                final var source = initial.book();
                final var book = new CookingUi.Book(source.layout(), source.forcedRecipeBookLayout(), source.tab(), source.filtering(),
                        source.foodCount(), source.itemCount(), source.blockCount(), source.tabLabel(), source.searchText(),
                        new CookingUi.Selection(selected, 0), catalog, source.visibleRecipes());
                final var view = new CookingUi.MenuView(initial.menuId(), initial.family(), initial.title(), slots,
                        presentation, initial.progress(), book);
                final var scene = CookingUi.fromProgram(ui.exportProgram(view.family(), view.title())).resolve(view);
                int cells = 0;
                for (final var node : nodes(scene.getAsJsonObject("root"))) {
                    if (!node.has("layer")) {
                        continue;
                    }
                    final String collection = node.get("collection").getAsString();
                    final int index = node.get("collection_index").getAsInt();
                    assertEquals(Set.of("inventory_items", "hotbar_items").contains(collection) ? 0 : state,
                            node.get("layer").getAsInt());
                    assertEquals(collection.equals(selected) && index == 0, node.get("enabled").getAsBoolean());
                    cells++;
                }
                assertEquals(41, cells);
            }
        }
    }

    @Test
    void exportedProgramsPreserveNativeRootsAndTitleAuthorityForEachFamily() {
        final var ui = new ResourcePackStorage(List.of()).getCookingUi();
        for (final var family : CookingUi.Family.values()) {
            final var view = menu(family);
            final var exported = ui.exportProgram(family, view.title());
            final var replay = CookingUi.fromProgram(exported);
            assertEquals(ui.resolve(view), replay.resolve(view));
            final var renamed = new CookingUi.MenuView(view.menuId(), family, new ContainerUi.Title("Java caption", false),
                    view.slots(), view.cursor(), view.progress(), view.book());
            assertEquals(replay.resolve(view), replay.resolve(renamed));
            final var foreign = menu(family == CookingUi.Family.FURNACE ? CookingUi.Family.SMOKER : CookingUi.Family.FURNACE);
            assertThrows(IllegalArgumentException.class, () -> replay.resolve(foreign));
        }
    }

    @Test
    void resourceStacksOverrideNativeCookingDeclarationsWithoutRepeatingUiDefs() {
        for (final var family : CookingUi.Family.values()) {
            final String namespace = cookingNamespace(family);
            final String nativePath = "ui/" + namespace + "_screen.json";
            final var lower = cookingPack(namespace, nativePath, 173, false);
            final var upper = cookingPack(namespace, nativePath, 251, false);
            final var storage = new ResourcePackStorage(List.of(upper, lower));
            final var scene = storage.getCookingUi().resolve(menu(family));
            assertEquals(251, scene.getAsJsonObject("root").getAsJsonArray("size").get(0).getAsInt());
            final var reversed = new ResourcePackStorage(List.of(lower, upper));
            assertEquals(173, reversed.getCookingUi().resolve(menu(family))
                    .getAsJsonObject("root").getAsJsonArray("size").get(0).getAsInt());
        }
    }

    @Test
    void unlistedCookingFilesCannotOverrideTheNativeProgramButDeclaredFilesCan() {
        for (final var family : CookingUi.Family.values()) {
            final String namespace = cookingNamespace(family);
            final String path = "ui/independent_cooking_override.json";
            final var baseline = new ResourcePackStorage(List.of()).getCookingUi().resolve(menu(family));
            final var unlisted = new ResourcePackStorage(List.of(cookingPack(namespace, path, 317, false)));
            assertEquals(baseline, unlisted.getCookingUi().resolve(menu(family)));
            final var declared = new ResourcePackStorage(List.of(cookingPack(namespace, path, 317, true)));
            assertEquals(317, declared.getCookingUi().resolve(menu(family))
                    .getAsJsonObject("root").getAsJsonArray("size").get(0).getAsInt());
        }
    }

    private static String cookingNamespace(final CookingUi.Family family) {
        return switch (family) {
            case FURNACE -> "furnace";
            case BLAST_FURNACE -> "blast_furnace";
            case SMOKER -> "smoker";
        };
    }

    private static ResourcePack cookingPack(final String namespace, final String path,
                                           final int width, final boolean declared) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        content.putString(path, """
                {"namespace":"%s","%s_screen":{"$screen_content":"%s.pack_panel","variables":[]},
                 "pack_panel":{"type":"panel","size":[%d,73]}}
                """.formatted(namespace, namespace, namespace, width));
        if (declared) {
            content.putString("ui/_ui_defs.json", "{\"ui_defs\":[\"" + path + "\"]}");
        }
        return new ResourcePack(content);
    }

    @Test
    void independentPackRootsRoundTripWithoutInventingMissingDefaultPanels() {
        final var override = new JsonUiProgram(List.of(Map.of("ui/furnace_override.json", """
                {"namespace":"furnace","furnace_screen":{"$screen_content":"furnace.custom"},
                 "custom":{"type":"panel","controls":[{"caption":{"type":"label","text":"$container_title"}}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var ui = new CookingUi(override);
        final var initial = menu(CookingUi.Family.FURNACE);
        final var view = new CookingUi.MenuView(initial.menuId(), initial.family(), new ContainerUi.Title("Authored caption", false),
                initial.slots(), initial.cursor(), initial.progress(), initial.book());
        final var exported = ui.exportProgram(view.family(), view.title());
        assertEquals(ui.resolve(view), CookingUi.fromProgram(exported).resolve(view));
        assertEquals(view.title().raw(), nodes(ui.resolve(view).getAsJsonObject("root")).getLast().get("text").getAsString());
        exported.getAsJsonObject("globals").addProperty("$localize_title", "false");
        assertThrows(IllegalArgumentException.class, () -> CookingUi.fromProgram(exported));
        final var missingPanel = new JsonUiProgram(List.of(Map.of("ui/furnace_override.json", """
                {"namespace":"furnace","furnace_screen":{"type":"screen"}}
                """.getBytes(StandardCharsets.UTF_8))));
        assertThrows(IllegalArgumentException.class, () -> new CookingUi(missingPanel).resolve(view));
    }

    @Test
    void authoredLayoutBindingsUseNativeDefaultsAndForcedRecipeBookState() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/furnace_layout.json", """
                {"namespace":"furnace","furnace_screen":{"$screen_content":"furnace.layout_probe"},
                 "layout_probe":{"type":"panel","controls":[
                   {"inventory":{"type":"panel","bindings":[{"binding_name":"#is_survival_layout","binding_name_override":"#visible"}]}},
                   {"recipes":{"type":"panel","bindings":[{"binding_name":"#is_recipe_book_layout","binding_name_override":"#visible"}]}}
                 ]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var initial = menu(CookingUi.Family.FURNACE);
        for (final int layout : new int[]{Integer.MIN_VALUE, -1, 0, 1, 2, 3, Integer.MAX_VALUE}) {
            for (final boolean forced : new boolean[]{false, true}) {
                final var source = initial.book();
                final var book = new CookingUi.Book(layout, forced, source.tab(), source.filtering(), source.foodCount(),
                        source.itemCount(), source.blockCount(), source.tabLabel(), source.searchText(), source.selection(), source.catalog(), source.visibleRecipes());
                final var view = new CookingUi.MenuView(initial.menuId(), initial.family(), initial.title(), initial.slots(),
                        initial.cursor(), initial.progress(), book);
                final var scene = new CookingUi(program).resolve(view);
                final var children = scene.getAsJsonObject("root").getAsJsonArray("children");
                assertEquals(layout, book.layout());
                assertEquals(!forced && layout == 1, children.get(0).getAsJsonObject().get("visible").getAsBoolean());
                assertEquals(forced || layout == 0 || layout >= 2, children.get(1).getAsJsonObject().get("visible").getAsBoolean());
            }
        }
    }

    @Test
    void authoredSearchBoxesRetainNativeTextThroughProgramReplay() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/furnace_search.json", """
                {"namespace":"furnace","furnace_screen":{"$screen_content":"furnace.search_probe"},
                 "search_probe":{"type":"edit_box","bindings":[
                   {"binding_name":"#text_box_item_name","binding_name_override":"#text_edit_box_text"}
                 ]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var ui = new CookingUi(program);
        final var initial = menu(CookingUi.Family.FURNACE);
        final var source = initial.book();
        for (final String query : List.of("", "x".repeat(15), "x".repeat(16), "x".repeat(255), "charcoal", "é".repeat(9), "煤炭 🔥")) {
            final var book = new CookingUi.Book(source.layout(), source.forcedRecipeBookLayout(), source.tab(), source.filtering(),
                    source.foodCount(), source.itemCount(), source.blockCount(), source.tabLabel(), query, source.selection(),
                    source.catalog(), source.visibleRecipes());
            final var view = new CookingUi.MenuView(initial.menuId(), CookingUi.Family.FURNACE, initial.title(), initial.slots(),
                    initial.cursor(), initial.progress(), book);
            final var replay = CookingUi.fromProgram(ui.exportProgram(view.family(), view.title()));
            assertEquals(query, replay.resolve(view).getAsJsonObject("root").get("text_edit_box_text").getAsString());
        }
    }

    @Test
    void selectionFollowsResolvedCollectionIndicesAfterSortingAndFiltering() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/furnace_selection.json", """
                {"namespace":"furnace","furnace_screen":{"$screen_content":"furnace.selection_probe"},
                 "selection_probe":{"type":"panel","controls":[
                   {"recipes":{"type":"grid","collection_name":"recipe_book","grid_item_template":"furnace.cell"}},
                   {"inventory":{"type":"grid","collection_name":"inventory_items","grid_item_template":"furnace.cell"}},
                   {"hotbar":{"type":"grid","collection_name":"hotbar_items","grid_item_template":"furnace.cell"}},
                   {"ingredient":{"type":"grid","collection_name":"furnace_ingredient_items","grid_item_template":"furnace.cell"}},
                   {"fuel":{"type":"grid","collection_name":"furnace_fuel_items","grid_item_template":"furnace.cell"}},
                   {"output":{"type":"grid","collection_name":"furnace_output_items","grid_item_template":"furnace.cell"}}
                 ]},
                 "cell":{"type":"panel","bindings":[
                   {"binding_name":"#is_recipe_selected_slot","binding_name_override":"#visible"}
                 ]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var ui = new CookingUi(program);
        final var initial = menu(CookingUi.Family.FURNACE);
        final var source = initial.book();
        for (final String collection : List.of("recipe_book", "inventory_items", "hotbar_items", "furnace_ingredient_items",
                "furnace_fuel_items", "furnace_output_items", "", "other")) {
            for (final int index : new int[]{Integer.MIN_VALUE, -1, 0, 1, 7, Integer.MAX_VALUE}) {
                for (final Set<Integer> visible : List.of(source.visibleRecipes(), Set.of(7))) {
                    final var book = new CookingUi.Book(source.layout(), source.forcedRecipeBookLayout(), source.tab(), source.filtering(),
                            source.foodCount(), source.itemCount(), source.blockCount(), source.tabLabel(), source.searchText(),
                            new CookingUi.Selection(collection, index), source.catalog(), visible);
                    final var view = new CookingUi.MenuView(initial.menuId(), initial.family(), initial.title(), initial.slots(),
                            initial.cursor(), initial.progress(), book);
                    final var replay = CookingUi.fromProgram(ui.exportProgram(view.family(), view.title()));
                    final var cells = nodes(replay.resolve(view).getAsJsonObject("root")).stream()
                            .filter(node -> node.has("collection_index") && node.has("visible")).toList();
                    assertEquals(39 + visible.size(), cells.size());
                    for (final var cell : cells) {
                        final boolean selected = collection.equals(cell.get("collection").getAsString())
                                && index == cell.get("collection_index").getAsInt();
                        assertEquals(selected, cell.get("visible").getAsBoolean());
                        if (selected && cell.has("recipe_id")) {
                            assertEquals(visible.size() == 1 || index == 1 ? 7 : 19, cell.get("recipe_id").getAsInt());
                        }
                    }
                }
            }
        }
    }

    @Test
    void categoryTabsCloseEmptyGapsAlongTheNativeLayoutAxis() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/furnace_tabs.json", """
                {"namespace":"furnace","furnace_screen":{"$screen_content":"furnace.tab_probe"},
                 "tab_probe":{"type":"panel","controls":[
                   {"food":{"type":"panel","offset":"#offset","bindings":[{"binding_name":"#food_tab_offset","binding_name_override":"#offset"}]}},
                   {"items":{"type":"panel","offset":"#offset","bindings":[{"binding_name":"#items_tab_offset","binding_name_override":"#offset"}]}},
                   {"blocks":{"type":"panel","offset":"#offset","bindings":[{"binding_name":"#blocks_tab_offset","binding_name_override":"#offset"}]}}
                 ]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var initial = menu(CookingUi.Family.FURNACE);
        final int[][] expectedShifts = {{0, -1, -2}, {0, -1, -1}, {0, 0, -1}, {0, 0, 0}};
        for (int food = 0; food <= 1; food++) {
            for (int items = 0; items <= 1; items++) {
                for (final boolean forced : new boolean[]{false, true}) {
                    final var source = initial.book();
                    final var book = new CookingUi.Book(2, forced, source.tab(), source.filtering(), food, items, 1,
                            source.tabLabel(), source.searchText(), source.selection(), source.catalog(), source.visibleRecipes());
                    final var view = new CookingUi.MenuView(initial.menuId(), initial.family(), initial.title(), initial.slots(),
                            initial.cursor(), initial.progress(), book);
                    final var children = new CookingUi(program).resolve(view).getAsJsonObject("root").getAsJsonArray("children");
                    for (int category = 0; category < 3; category++) {
                        final var offset = children.get(category).getAsJsonObject().getAsJsonArray("offset");
                        final int distance = expectedShifts[food * 2 + items][category] * (forced ? 29 : 25);
                        assertEquals(forced ? 0 : distance, offset.get(0).getAsInt());
                        assertEquals(forced ? distance : 0, offset.get(1).getAsInt());
                    }
                }
            }
        }
    }

    @Test
    void nativeRootsKeepSingletonSlotsAndRecipeActionsSeparate() {
        final var program = new ResourcePackStorage(List.of()).getJsonUiProgram();
        for (final CookingUi.Family family : CookingUi.Family.values()) {
            final var menu = menu(family);
            final var scene = new CookingUi(program).resolve(menu);
            final var nodes = nodes(scene.getAsJsonObject("root"));
            for (final var collection : Map.of("furnace_ingredient_items", 0, "furnace_fuel_items", 1, "furnace_output_items", 2).entrySet()) {
                final var slots = nodes.stream().filter(node -> node.has("collection")
                        && collection.getKey().equals(node.get("collection").getAsString())).toList();
                assertFalse(slots.isEmpty(), collection.getKey());
                assertTrue(slots.stream().allMatch(node -> node.get("inventory_slot").getAsInt() == collection.getValue()
                        && node.get("collection_index").getAsInt() == 0));
            }
            final var recipes = nodes.stream().filter(node -> node.has("recipe_id")).toList();
            assertEquals(Set.of(7, 19), recipes.stream().map(node -> node.get("recipe_id").getAsInt()).collect(java.util.stream.Collectors.toSet()));
            assertTrue(recipes.stream().allMatch(node -> !node.has("inventory_slot") && !node.has("inventory_actions")));
            assertTrue(recipes.stream().anyMatch(node -> node.has("recipe_actions") && node.get("recipe_id").getAsInt() == 7));
            assertTrue(recipes.stream().filter(node -> node.get("collection_index").getAsInt() == 0)
                    .allMatch(node -> node.get("recipe_id").getAsInt() == 19));
        }
    }

    @Test
    void actionScopesFollowNativeRecipeControlsAndParentState() {
        final var program = new ResourcePackStorage(List.of()).getJsonUiProgram();
        for (final CookingUi.Family family : CookingUi.Family.values()) {
            final var menu = menu(family);
            final var scene = new CookingUi(program).resolve(menu);
            final var scope = CookingUi.actionScope(scene, menu.book());
            assertEquals(Set.of(7, 19), scope.actions().keySet());
            assertTrue(scope.actions().values().stream().allMatch(targets -> targets.size() == 3));
            assertThrows(UnsupportedOperationException.class, () -> scope.actions().clear());
            assertThrows(UnsupportedOperationException.class, () -> scope.actions().get(7).clear());
            for (final var node : nodes(scene.getAsJsonObject("root"))) {
                if (node.has("recipe_id") && node.get("recipe_id").getAsInt() == 7) {
                    node.addProperty("visible", false);
                }
            }
            assertEquals(Set.of(19), CookingUi.actionScope(scene, menu.book()).actions().keySet());
            scene.getAsJsonObject("root").addProperty("enabled", false);
            assertTrue(CookingUi.actionScope(scene, menu.book()).actions().isEmpty());
        }
    }

    @Test
    void recipeAuthorityRequiresKnownStatesOnlyAlongPathsThatCanDispatchRecipes() {
        final var menu = menu(CookingUi.Family.FURNACE);
        final var scene = new ResourcePackStorage(List.of()).getCookingUi().resolve(menu);
        final var root = scene.getAsJsonObject("root");
        final var expected = CookingUi.actionScope(scene, menu.book());
        final var unrelated = new JsonObject();
        unrelated.addProperty("type", "edit_box");
        unrelated.add("enabled", JsonNull.INSTANCE);
        unrelated.add("visible", JsonNull.INSTANCE);
        unrelated.add("children", new JsonArray());
        root.getAsJsonArray("children").add(unrelated);
        assertEquals(expected, CookingUi.actionScope(scene, menu.book()));
        final var recipe = nodes(root).stream().filter(value -> value.has("recipe_actions")).findFirst().orElseThrow();
        unrelated.getAsJsonArray("children").add(recipe.deepCopy());
        assertThrows(IllegalArgumentException.class, () -> CookingUi.actionScope(scene, menu.book()));
        unrelated.addProperty("visible", true);
        assertThrows(IllegalArgumentException.class, () -> CookingUi.actionScope(scene, menu.book()));
        unrelated.addProperty("visible", false);
        assertEquals(expected, CookingUi.actionScope(scene, menu.book()));
        root.add("enabled", JsonNull.INSTANCE);
        assertThrows(IllegalArgumentException.class, () -> CookingUi.actionScope(scene, menu.book()));
    }

    @Test
    void actionScopesRejectUnavailableRecipesAndMisboundOrUnsupportedControls() {
        final var program = new ResourcePackStorage(List.of()).getJsonUiProgram();
        final var menu = menu(CookingUi.Family.FURNACE);
        final var ui = new CookingUi(program);
        for (int variant = 0; variant < 5; variant++) {
            final var scene = ui.resolve(menu);
            final var node = nodes(scene.getAsJsonObject("root")).stream().filter(value -> value.has("recipe_actions")).findFirst().orElseThrow();
            final var mapping = node.getAsJsonArray("recipe_actions").get(0).getAsJsonObject();
            switch (variant) {
                case 0 -> node.addProperty("recipe_id", 1024);
                case 1 -> node.addProperty("inventory_slot", 0);
                case 2 -> node.addProperty("collection", "inventory_items");
                case 3 -> mapping.addProperty("mapping_type", "global");
                case 4 -> node.addProperty("enabled", 1);
                default -> throw new AssertionError();
            }
            assertThrows(IllegalArgumentException.class, () -> CookingUi.actionScope(scene, menu.book()));
        }
        final var scene = ui.resolve(menu);
        for (final var node : nodes(scene.getAsJsonObject("root"))) {
            if (node.has("recipe_actions")) {
                for (final var value : node.getAsJsonArray("recipe_actions")) {
                    value.getAsJsonObject().addProperty("ignored", true);
                }
            }
        }
        assertTrue(CookingUi.actionScope(scene, menu.book()).actions().isEmpty());
        final var emptyBook = new CookingUi.Book(2, false, 1, false, 0, 0, 0, "", "", new CookingUi.Selection("", -1), List.of(), Set.of());
        assertThrows(IllegalArgumentException.class, () -> CookingUi.actionScope(ui.resolve(menu), emptyBook));
    }

    @Test
    void evaluatorBucketsChangeVisibleCellIndicesWithoutChangingTheCatalog() {
        final int[] evaluations = {2, 0, 3, 1, 2, 0, 1};
        final var catalog = IntStream.range(0, evaluations.length).mapToObj(index -> new CookingUi.Recipe(
                index, Integer.toString(index), 0, true, Integer.toString(index), evaluations[index], Map.of())).toList();
        final var ui = new ResourcePackStorage(List.of()).getCookingUi();
        final var initial = menu(CookingUi.Family.FURNACE);
        final var source = initial.book();
        for (final boolean filtering : new boolean[]{false, true}) {
            final var book = new CookingUi.Book(source.layout(), source.forcedRecipeBookLayout(), source.tab(), filtering,
                    evaluations.length, 0, 0, source.tabLabel(), source.searchText(), source.selection(), catalog,
                    IntStream.range(0, evaluations.length).boxed().collect(java.util.stream.Collectors.toSet()));
            final var expected = filtering ? List.of(1, 5, 3, 6, 0, 4) : List.of(1, 5, 0, 3, 4, 6);
            assertEquals(expected, book.recipes().stream().map(CookingUi.Recipe::id).toList());
            assertEquals(catalog, book.catalog());
            for (final var family : CookingUi.Family.values()) {
                final var view = new CookingUi.MenuView(initial.menuId(), family, initial.title(), initial.slots(),
                        initial.cursor(), initial.progress(), book);
                final var scene = ui.resolve(view);
                final var cells = nodes(scene.getAsJsonObject("root")).stream().filter(node -> node.has("recipe_id")).toList();
                assertFalse(cells.isEmpty());
                for (final var cell : cells) {
                    assertEquals(expected.get(cell.get("collection_index").getAsInt()), cell.get("recipe_id").getAsInt());
                }
                assertEquals(Set.copyOf(expected), CookingUi.actionScope(scene, book).actions().keySet());
            }
        }
    }

    @Test
    void filtersAfterNativeCatalogSortingWithoutReorderingEqualPriorityRecipes() {
        final var initial = menu(CookingUi.Family.FURNACE);
        final var catalog = new ArrayList<>(IntStream.range(0, 33).mapToObj(index -> new CookingUi.Recipe(index,
                String.format(Locale.ROOT, "%02d", index), index % 3, true, Integer.toString(index), 1, Map.of())).toList());
        Collections.reverse(catalog);
        final var book = new CookingUi.Book(2, false, 1, false, 33, 0, 0, "", "", new CookingUi.Selection("", -1), catalog, Set.of(8, 14, 17, 23));
        final var view = new CookingUi.MenuView(initial.menuId(), initial.family(), initial.title(), initial.slots(),
                initial.cursor(), initial.progress(), book);
        final var scene = new CookingUi(new ResourcePackStorage(List.of()).getJsonUiProgram()).resolve(view);
        final Map<Integer, Integer> indices = new TreeMap<>();
        for (final var node : nodes(scene.getAsJsonObject("root"))) {
            if (node.has("recipe_id")) {
                final int index = node.get("collection_index").getAsInt();
                final int id = node.get("recipe_id").getAsInt();
                final Integer previous = indices.put(index, id);
                assertTrue(previous == null || previous == id);
            }
        }
        assertEquals(List.of(14, 23, 8, 17), new ArrayList<>(indices.values()));
    }

    @Test
    void outputSelectionUsesRegistryOrderAfterUnlockingAndBeforePriorityOrVisibility() {
        final var locked = new CookingUi.Recipe(1, "a", Integer.MIN_VALUE, false, "same_output", 1, Map.of());
        final var first = new CookingUi.Recipe(2, "b", Integer.MAX_VALUE, true, "same_output", 1, Map.of());
        final var duplicate = new CookingUi.Recipe(3, "c", Integer.MIN_VALUE, true, "same_output", 1, Map.of());
        final var other = new CookingUi.Recipe(4, "d", 0, true, "other_output", 1, Map.of());
        final var book = new CookingUi.Book(2, false, 1, false, 2, 0, 0, "", "", new CookingUi.Selection("", -1),
                List.of(other, duplicate, locked, first), Set.of(1, 2, 3, 4));
        assertEquals(List.of(other, first), book.recipes());

        final var initial = menu(CookingUi.Family.FURNACE);
        final var filtered = new CookingUi.Book(2, false, 1, true, 2, 0, 0, "", "", new CookingUi.Selection("", -1),
                List.of(other, duplicate, locked, first), Set.of(3, 4));
        final var view = new CookingUi.MenuView(initial.menuId(), initial.family(), initial.title(), initial.slots(),
                initial.cursor(), initial.progress(), filtered);
        final var scene = new CookingUi(new ResourcePackStorage(List.of()).getJsonUiProgram()).resolve(view);
        final var recipes = nodes(scene.getAsJsonObject("root")).stream().filter(node -> node.has("recipe_id")).toList();
        assertFalse(recipes.isEmpty());
        assertTrue(recipes.stream().allMatch(node -> node.get("recipe_id").getAsInt() == other.id()));

        final var unlocked = new CookingUi.Recipe(locked.id(), locked.uniqueId(), locked.priority(), true, locked.outputName(), 1, Map.of());
        final var refreshed = new CookingUi.Book(2, false, 1, false, 2, 0, 0, "", "", new CookingUi.Selection("", -1),
                List.of(other, duplicate, unlocked, first), Set.of(1, 2, 3, 4));
        assertEquals(List.of(unlocked, other), refreshed.recipes());
        assertEquals(List.of(other, first), book.recipes());
    }

    @Test
    void emptyAndFullyLockedBooksKeepInventoryControlsWithoutRecipeActions() {
        final var locked = new CookingUi.Recipe(1, "locked", 0, false, "output", 1, Map.of());
        final var books = List.of(
                new CookingUi.Book(2, false, 1, false, 0, 0, 0, "", "", new CookingUi.Selection("", -1), List.of(), Set.of()),
                new CookingUi.Book(2, false, 1, false, 0, 0, 0, "", "", new CookingUi.Selection("", -1), List.of(locked), Set.of(locked.id())));
        final var ui = new ResourcePackStorage(List.of()).getCookingUi();
        for (final var family : CookingUi.Family.values()) {
            final var initial = menu(family);
            for (final var book : books) {
                final var view = new CookingUi.MenuView(initial.menuId(), family, initial.title(), initial.slots(),
                        initial.cursor(), initial.progress(), book);
                final var controls = nodes(ui.resolve(view).getAsJsonObject("root"));
                assertTrue(controls.stream().noneMatch(node -> node.has("recipe_id") || node.has("recipe_actions")));
                assertEquals(39, controls.stream().filter(node -> node.has("inventory_slot"))
                        .map(node -> node.get("inventory_slot").getAsInt()).distinct().count());
            }
        }
    }

    @Test
    void progressUsesWrappedSignedActorPropertiesAndFixedFamilyDurations() {
        final var half = new CookingUi.Progress(100, 100, 0, Integer.MAX_VALUE);
        assertEquals(0.5F, half.arrowRatio(CookingUi.Family.FURNACE));
        assertEquals(7 / 13F, half.flameRatio(CookingUi.Family.FURNACE));
        for (final var family : List.of(CookingUi.Family.BLAST_FURNACE, CookingUi.Family.SMOKER)) {
            assertEquals(0F, half.arrowRatio(family));
            assertEquals(0F, half.flameRatio(family));
        }
        assertEquals(0F, new CookingUi.Progress(0, 1600, 200, 0).flameRatio(CookingUi.Family.FURNACE));
        assertEquals(2F, new CookingUi.Progress(0, -1, 1, 0).flameRatio(CookingUi.Family.FURNACE));
        final var overflow = new CookingUi.Progress(Integer.MAX_VALUE, Integer.MAX_VALUE, 200, 0);
        assertEquals(1F, overflow.arrowRatio(CookingUi.Family.FURNACE));
        assertThrows(ArithmeticException.class, () -> new CookingUi.Progress(0, Integer.MIN_VALUE, -1, 0)
                .flameRatio(CookingUi.Family.FURNACE));
    }

    @Test
    void rejectsIncompleteOrAmbiguousAuthorities() {
        final var valid = menu(CookingUi.Family.FURNACE);
        final var truncated = new ArrayList<>(valid.slots());
        truncated.removeLast();
        assertThrows(IllegalArgumentException.class, () -> new CookingUi.MenuView(valid.menuId(), valid.family(), valid.title(),
                truncated, valid.cursor(), valid.progress(), valid.book()));
        truncated.add(truncated.getFirst());
        assertThrows(IllegalArgumentException.class, () -> new CookingUi.MenuView(valid.menuId(), valid.family(), valid.title(),
                truncated, valid.cursor(), valid.progress(), valid.book()));
        final var recipe = valid.book().catalog().getFirst();
        assertThrows(IllegalArgumentException.class, () -> new CookingUi.Book(2, false, 1, false, 1, 1, 1, "", "", new CookingUi.Selection("", -1), List.of(recipe, recipe), Set.of(recipe.id())));
        assertThrows(IllegalArgumentException.class, () -> new CookingUi.Book(2, false, 1, false, 1, 1, 1, "", "", new CookingUi.Selection("", -1), List.of(recipe), Set.of(999)));
        final var brokenOverride = new JsonUiProgram(List.of(Map.of("ui/furnace_override.json", """
                {"namespace":"furnace","furnace_screen":{"$screen_content":"furnace.broken"},
                 "broken":{"type":"panel","controls":[{"missing@furnace.missing":{}}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        assertThrows(IllegalArgumentException.class, () -> new CookingUi(brokenOverride).resolve(valid));
        assertThrows(IllegalArgumentException.class, () -> new CookingUi(new JsonUiProgram(List.of())).resolve(valid));
    }

    private static CookingUi.MenuView menu(final CookingUi.Family family) {
        final var slots = IntStream.range(0, 39).mapToObj(slot -> new ContainerUi.Slot(slot,
                Map.of("#inventory_stack_count", new JsonPrimitive(slot + 1)))).toList();
        final var book = new CookingUi.Book(2, false, 1, false, 2, 1, 1, "furnaceScreen.tab.food", "", new CookingUi.Selection("recipe_book", 1),
                List.of(new CookingUi.Recipe(7, "first", 10, true, "first_output", 1, Map.of()), new CookingUi.Recipe(19, "second", -10, true, "second_output", 1, Map.of())), Set.of(7, 19));
        return new CookingUi.MenuView(7, family, new ContainerUi.Title("", true), slots, Map.of(),
                new CookingUi.Progress(100, 100, 0, Integer.MAX_VALUE), book);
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
