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
package com.viaversion.viafabricplus.bedrock.screen.container;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiAnimationLifecycle;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiToggle;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;
import org.junit.jupiter.api.Test;

final class NativeContainerGeometryTest {

    @Test
    void localFocusButtonShieldsOnlyItsOwnAreaWithoutBecomingAnInventoryAction() {
        final var rect = new NativeUiLayout.Rect(0, 0, 9, 18);
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 18, 18), 1);
        final var properties = JsonParser.parseString("""
                {"inventory_slot":0,"default_control":"normal","hover_control":"over","pressed_control":"down","button_mappings":[
                    {"from_button_id":"button.menu_select","to_button_id":"button.perk","mapping_type":"pressed"},
                    {"from_button_id":"button.menu_ok","to_button_id":"button.perk","mapping_type":"focused"}]}
                """).getAsJsonObject();
        final var states = List.of("normal", "over", "down").stream()
                .map(name -> new NativeUiScene.Node(name, "panel", new JsonObject(), List.of(), Integer.MIN_VALUE)).toList();
        final var node = new NativeUiScene.Node("focus", "button", properties, states, Integer.MIN_VALUE);
        final var box = new NativeUiLayout.Box(node, rect, rect, new NativeUiLayout.Size(9, 18), rect, 2, List.of());
        final var draws = List.of(slot, new NativeUiPresentation.Draw(box, 1, 1, true));
        final var geometry = new NativeContainerGeometry(draws, 1);
        assertEquals(-1, geometry.hovered(4, 9));
        assertEquals(0, geometry.hovered(13, 9));
        assertFalse(geometry.closes(4, 9, "button.menu_select"));
        properties.getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("mapping_type", "global");
        assertThrows(IllegalArgumentException.class, () -> new NativeContainerGeometry(draws, 1));
    }

    @Test
    void embeddedSearchClearRequiresAnEditorOwnerAndBlocksCoveredSlots() {
        final var clearProperties = JsonParser.parseString("""
                {"button_mappings":[{"from_button_id":"button.menu_select",
                "to_button_id":"button.text_edit_box_clear","mapping_type":"pressed"}]}
                """).getAsJsonObject();
        final var clear = new NativeUiScene.Node("clear_text_button", "button", clearProperties, List.of(), Integer.MIN_VALUE);
        final var editorProperties = JsonParser.parseString("""
                {"text_box_name":"#text_box_name","property_bag":{"#property_field":"#item_name"},
                "button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.search_bar_selected",
                "mapping_type":"pressed","handle_select":true}]}
                """).getAsJsonObject();
        final var editor = new NativeUiScene.Node("editor", "edit_box", editorProperties, List.of(clear), Integer.MIN_VALUE);
        final var bounds = new NativeUiLayout.Rect(0, 0, 18, 18);
        final var size = new NativeUiLayout.Size(18, 18);
        final var clearDraw = new NativeUiPresentation.Draw(new NativeUiLayout.Box(clear, bounds, bounds, size, bounds, 2, List.of()), 1, 1, true);
        final var editorDraw = new NativeUiPresentation.Draw(new NativeUiLayout.Box(editor, bounds, bounds, size, bounds, 1, List.of()), 1, 1, true);
        final var slot = draw(0, true, 1, 0, 0, 18, bounds, 0);
        assertThrows(IllegalArgumentException.class, () -> new NativeContainerGeometry(List.of(slot, clearDraw), 1, Map.of(), true));
        final var geometry = new NativeContainerGeometry(List.of(slot, editorDraw, clearDraw), 1, Map.of(), true);
        assertTrue(geometry.clearsSearch(clear));
        assertTrue(geometry.clearsSearch(1, 1, "button.menu_select"));
        assertFalse(geometry.clearsSearch(1, 1, "button.menu_secondary_select"));
        assertEquals(-1, geometry.hovered(1, 1));
        assertFalse(new NativeContainerGeometry(List.of(editorDraw, clearDraw, draw(0, true, 1, 0, 0, 18, bounds, 3)),
                1, Map.of(), true).clearsSearch(1, 1, "button.menu_select"));
    }

    @Test
    void indexedCommandButtonsReportTheirCollectionCell() {
        final List<NativeUiPresentation.Draw> draws = new ArrayList<>();
        for (int index = 0; index < 2; index++) {
            final var properties = JsonParser.parseString("""
                    {"collection":"stones","collection_index":%d,"button_mappings":[
                    {"from_button_id":"button.menu_select","to_button_id":"button.stone_select","mapping_type":"pressed"},
                    {"to_button_id":"button.container_slot_hovered","mapping_type":"pressed"}]}
                    """.formatted(index)).getAsJsonObject();
            final var node = new NativeUiScene.Node("item_button_ref", "button", properties, List.of(), Integer.MIN_VALUE);
            final var bounds = new NativeUiLayout.Rect(index * 18, 0, 18, 18);
            draws.add(new NativeUiPresentation.Draw(new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(18, 18), bounds, 1, List.of()), 1, 1, true));
        }
        final var geometry = new NativeContainerGeometry(draws, 0, Map.of(), false, false, false,
                Set.of("button.stone_select", "button.container_slot_hovered"));
        assertEquals("button.stone_select", geometry.command(20, 1, "button.menu_select"));
        assertEquals(1, geometry.commandIndex(20, 1, "button.menu_select"));
        assertEquals(0, geometry.commandIndex(1, 1, "button.menu_select"));
        assertEquals(-1, geometry.commandIndex(1, 1, "button.menu_secondary_select"));
        assertEquals(-1, geometry.commandIndex(50, 1, "button.menu_select"));
    }

    @Test
    void retainedHitRegionsFollowVisibilityEnablementAndLayoutChanges() {
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 1);
        var geometry = new NativeContainerGeometry(List.of(slot), 1);
        assertEquals(0, geometry.hovered(1, 1));
        final var fading = new NativeUiPresentation.Draw(slot.box(), .4F, 1, true);
        assertTrue(geometry.reusableFor(List.of(fading)));
        assertEquals(0, geometry.hovered(1, 1));
        for (final var hidden : List.of(new NativeUiPresentation.Draw(slot.box(), 0, 1, true),
                new NativeUiPresentation.Draw(slot.box(), 1, 1, false))) {
            assertFalse(geometry.reusableFor(List.of(hidden)));
            final var inactive = new NativeContainerGeometry(List.of(hidden), 1);
            assertEquals(-1, inactive.hovered(1, 1));
            assertFalse(inactive.reusableFor(List.of(slot)));
        }
        final var moved = draw(0, true, 1, 40, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 1);
        assertFalse(geometry.reusableFor(List.of(moved)));
        geometry = new NativeContainerGeometry(List.of(moved), 1);
        assertEquals(-1, geometry.hovered(1, 1));
        assertEquals(0, geometry.hovered(41, 1));
        assertFalse(geometry.reusableFor(List.of()));
    }

    @Test
    void layoutPreferencesPreserveTheirNativeFamilyAndRejectForcedProfiles() {
        final var toggle = preference();
        toggle.box().node().properties().addProperty("toggle_name", "layout_toggle");
        toggle.box().node().properties().addProperty("toggle_group_forced_index", 1);
        final var geometry = new NativeContainerGeometry(List.of(toggle), 0, Map.of(), true);
        assertTrue(geometry.hasLayoutPreferences());
        final var control = geometry.preference(9, 1);
        final var book = new CookingUi.Book(0, false, 3, true, 1, 1, 1, "", "",
                new CookingUi.Selection("", -1), List.of(), Set.of());
        final var types = Map.of(CookingUi.Family.FURNACE, 1,
                CookingUi.Family.BLAST_FURNACE, 2,
                CookingUi.Family.SMOKER, 3);
        types.forEach((family, type) -> assertEquals(new FurnaceOptions(type, 3, true, 1), control.options(NativeCookingPreferenceControl.snapshot(family, book), book.forcedRecipeBookLayout(), new NativeUiToggle.Change(NativeUiInput.symbol("layout_toggle"), 1, false, true, false))));
        final var forced = new CookingUi.Book(1, true, 3, true, 1, 1, 1, "", "",
                book.selection(), book.catalog(), book.visibleRecipes());
        assertThrows(IllegalArgumentException.class, () -> control.options(NativeCookingPreferenceControl.snapshot(CookingUi.Family.FURNACE, forced), forced.forcedRecipeBookLayout(), new NativeUiToggle.Change(NativeUiInput.symbol("layout_toggle"), 1, true, false, true)));
    }

    @Test
    void preferenceTogglesAndSlotsShareClippedPainterOrder() {
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 1);
        final var toggle = preference();
        final var front = new NativeContainerGeometry(List.of(slot, toggle), 1, Map.of(), true);
        assertTrue(front.hasPreferences());
        assertEquals(0, front.hovered(1, 1));
        assertNull(front.preference(1, 1));
        assertEquals(-1, front.hovered(9, 1));
        assertEquals(new NativeCookingPreferenceControl(NativeCookingPreferenceControl.Kind.TAB, 2), front.preference(9, 1));
        assertNull(front.recipe(9, 1));
        final var behind = new NativeContainerGeometry(List.of(toggle, slot), 1, Map.of(), true);
        assertEquals(0, behind.hovered(9, 1));
        assertNull(behind.preference(9, 1));
        for (final var inactive : List.of(new NativeUiPresentation.Draw(toggle.box(), 0, 1, true),
                new NativeUiPresentation.Draw(toggle.box(), 1, 1, false))) {
            final var geometry = new NativeContainerGeometry(List.of(slot, inactive), 1, Map.of(), true);
            assertEquals(0, geometry.hovered(9, 1));
            assertNull(geometry.preference(9, 1));
            assertFalse(geometry.hasPreferences());
        }
    }

    @Test
    void globalScopePreferencesRemainAdmittedThroughTheirNativeEventAdapter() {
        final var toggle = preference();
        final var mappings = toggle.box().node().properties().getAsJsonArray("button_mappings");
        final var alias = mappings.get(0).getAsJsonObject();
        mappings.add(alias.deepCopy());
        alias.addProperty("from_button_id", "button.menu_ok");
        alias.addProperty("scope", "global");
        final var geometry = new NativeContainerGeometry(List.of(toggle), 0, Map.of(), true);
        assertEquals(new NativeCookingPreferenceControl(NativeCookingPreferenceControl.Kind.TAB, 2), geometry.preference(9, 1));
    }

    @Test
    void globalAliasesCannotAuthorizeTheSeparateDirectPointerAction() {
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 1);
        final var props = slot.box().node().properties();
        final var action = new JsonObject();
        action.addProperty("from_button_id", "button.menu_select");
        action.addProperty("to_button_id", "button.container_auto_place_one");
        action.addProperty("mapping_type", "pressed");
        final var mappings = new JsonArray();
        mappings.add(action);
        props.add("button_mappings", mappings);
        props.getAsJsonArray("inventory_actions").add(action.deepCopy());
        assertDoesNotThrow(() -> new NativeContainerGeometry(List.of(slot), 1, Map.of(), true));
        action.addProperty("scope", "global");
        assertThrows(IllegalArgumentException.class, () -> new NativeContainerGeometry(List.of(slot), 1, Map.of(), true));
        action.remove("scope");
        final var alias = new JsonObject();
        alias.addProperty("from_button_id", "button.menu_ok");
        alias.addProperty("to_button_id", "button.menu_select");
        alias.addProperty("mapping_type", "global");
        alias.addProperty("scope", "global");
        final var aliases = new JsonArray();
        aliases.add(alias);
        final var hostProperties = new JsonObject();
        hostProperties.add("button_mappings", aliases);
        final var host = new NativeUiScene.Node("alias", "input_panel", hostProperties, List.of(), Integer.MIN_VALUE);
        final var hostBox = new NativeUiLayout.Box(host, slot.box().bounds(), slot.box().clip(), slot.box().content(), slot.box().scrollViewport(), 0, List.of());
        assertThrows(IllegalArgumentException.class, () -> new NativeContainerGeometry(List.of(slot, new NativeUiPresentation.Draw(hostBox, 1, 1, true)), 1, Map.of(), true));
    }

    @Test
    void incompletePreferenceStatesAndUnsupportedInputCannotBecomeActionable() {
        for (int invalid = 0; invalid < 10; invalid++) {
            final var toggle = preference();
            final var properties = toggle.box().node().properties();
            final var mapping = properties.getAsJsonArray("button_mappings").get(0).getAsJsonObject();
            switch (invalid) {
                case 0 -> properties.addProperty("toggle_state", "false");
                case 1 -> properties.addProperty("toggle_group_forced_index", 2.0);
                case 2 -> properties.addProperty("toggle_name", "unknown_group");
                case 3 -> properties.add("recipe_actions", new JsonArray());
                case 4 -> properties.addProperty("toggle_group_forced_index", 0);
                case 5 -> {
                    mapping.addProperty("from_button_id", "any");
                    mapping.addProperty("scope", "global");
                }
                case 6 -> properties.addProperty("inventory_slot", 0);
                case 7 -> {
                    properties.addProperty("toggle_name", "layout_toggle");
                    properties.addProperty("toggle_group_forced_index", 3);
                }
                case 8 -> {
                    properties.addProperty("toggle_name", "layout_toggle");
                    properties.addProperty("toggle_group_forced_index", "1");
                }
                case 9 -> {
                    properties.addProperty("toggle_name", "layout_toggle");
                    properties.addProperty("toggle_group_forced_index", 1.0);
                }
            }
            assertThrows(RuntimeException.class, () -> new NativeContainerGeometry(List.of(toggle), 1, Map.of(), true));
        }
    }

    @Test
    void disabledTooltipControlsStayInactiveAndAreRevalidatedBeforeTheyBecomeActionable() {
        final var properties = new JsonObject();
        properties.add("button_mappings", JsonParser.parseString("""
            [{"from_button_id":"button.menu_select","to_button_id":"button.tapped_bundle_tooltip","mapping_type":"pressed"}]
            """).getAsJsonArray());
        final var node = new NativeUiScene.Node("empty_button", "button", properties, List.of(), Integer.MIN_VALUE);
        final var rect = new NativeUiLayout.Rect(0, 0, 18, 18);
        final var box = new NativeUiLayout.Box(node, rect, rect, new NativeUiLayout.Size(18, 18), rect, 0, List.of());
        final var disabled = new NativeUiPresentation.Draw(box, 1, 1, false);
        final var enabled = new NativeUiPresentation.Draw(box, 1, 1, true);
        final var geometry = new NativeContainerGeometry(List.of(disabled), 46, Map.of(), false, true);
        assertEquals(-1, geometry.hovered(9, 9));
        assertFalse(geometry.reusableFor(List.of(enabled)));
        assertThrows(IllegalArgumentException.class, () -> new NativeContainerGeometry(List.of(enabled), 46, Map.of(), false, true));
    }

    private static NativeUiPresentation.Draw preference() {
        final var properties = JsonParser.parseString("""
                {"toggle_name":"navigation_tab","toggle_group_forced_index":2,"toggle_state":false,
                 "button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.menu_select","mapping_type":"pressed"}]}
                """).getAsJsonObject();
        final var node = new NativeUiScene.Node("preference", "toggle", properties, List.of(), Integer.MIN_VALUE);
        final var rect = new NativeUiLayout.Rect(0, 0, 18, 18);
        return new NativeUiPresentation.Draw(new NativeUiLayout.Box(node, rect, new NativeUiLayout.Rect(8, 0, 10, 18),
                new NativeUiLayout.Size(18, 18), rect, 1, List.of()), 1, 1, true);
    }

    @Test
    void cancelMappingsDoNotTurnInventoryClicksIntoCloseCommands() {
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 1);
        final var props = slot.box().node().properties();
        props.addProperty("inventory_command", "close");
        props.add("button_mappings", JsonParser.parseString("""
            [{"from_button_id":"button.menu_cancel","to_button_id":"button.try_menu_exit","mapping_type":"pressed"},
             {"from_button_id":"button.menu_select","to_button_id":"button.take_all_place_all","mapping_type":"pressed"}]
            """));
        props.getAsJsonArray("inventory_actions").add(props.getAsJsonArray("button_mappings").get(1).deepCopy());
        final var geometry = new NativeContainerGeometry(List.of(slot), 1);
        assertEquals(0, geometry.hovered(1, 1));
        assertFalse(geometry.closes(1, 1, "button.menu_select"));
        assertFalse(geometry.closes(1, 1, "button.menu_secondary_select"));
        assertTrue(geometry.closes(1, 1, "button.menu_cancel"));
    }

    @Test
    void closeCommandsAndSlotsUseTheSameClippedPainterOrder() {
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 1);
        final var properties = new JsonObject();
        properties.addProperty("inventory_command", "close");
        properties.add("button_mappings", JsonParser.parseString("""
            [{"from_button_id":"button.menu_select","to_button_id":"button.menu_exit","mapping_type":"pressed"},
             {"from_button_id":"button.menu_secondary_select","to_button_id":"button.menu_exit","mapping_type":"pressed","ignored":true}]
            """));
        final var node = new NativeUiScene.Node("close", "button", properties, List.of(), Integer.MIN_VALUE);
        final var rect = new NativeUiLayout.Rect(0, 0, 18, 18);
        final var box = new NativeUiLayout.Box(node, rect, new NativeUiLayout.Rect(8, 0, 10, 18),
                new NativeUiLayout.Size(18, 18), rect, 1, List.of());
        final var close = new NativeUiPresentation.Draw(box, 1, 1, true);
        final var front = new NativeContainerGeometry(List.of(slot, close), 1);
        assertEquals(0, front.hovered(1, 1));
        assertFalse(front.closes(1, 1, "button.menu_select"));
        assertEquals(-1, front.hovered(9, 1));
        assertFalse(front.contains(0, 9, 1));
        assertTrue(front.closes(9, 1, "button.menu_select"));
        assertFalse(front.closes(9, 1, "button.menu_secondary_select"));
        final var covered = new NativeContainerGeometry(List.of(close, slot), 1);
        assertEquals(0, covered.hovered(9, 1));
        assertFalse(covered.closes(9, 1, "button.menu_select"));
        for (final var inactive : List.of(new NativeUiPresentation.Draw(box, 0, 1, true),
                new NativeUiPresentation.Draw(box, 1, 1, false))) {
            final var geometry = new NativeContainerGeometry(List.of(slot, inactive), 1);
            assertEquals(0, geometry.hovered(9, 1));
            assertFalse(geometry.closes(9, 1, "button.menu_select"));
        }
    }

    @Test
    void itemBoundsDoNotReplaceClippedSlotInputBounds() {
        final var button = draw(0, true, 1, 10, 10, 18, new NativeUiLayout.Rect(12, 10, 16, 18), 1);
        final var itemProperties = new JsonObject();
        itemProperties.addProperty("inventory_slot", 0);
        final var item = new NativeUiScene.Node("item", "custom", itemProperties, List.of(), -2);
        final var rect = new NativeUiLayout.Rect(11, 11, 16, 16);
        final var itemBox = new NativeUiLayout.Box(item, rect, rect, new NativeUiLayout.Size(16, 16), rect, 2, List.of());
        final var geometry = new NativeContainerGeometry(List.of(button, new NativeUiPresentation.Draw(itemBox, 1, 1, true)), 1);
        assertEquals(-1, geometry.hovered(11, 12));
        assertEquals(0, geometry.hovered(12, 10));
        assertEquals(0, geometry.hovered(27.5, 27.5));
        assertEquals(-1, geometry.hovered(28, 28));
        geometry.requireComplete(1);
    }

    @Test
    void mirrorsOverlapAndInactiveSlotsShareOneHitPolicy() {
        final var clip = new NativeUiLayout.Rect(0, 0, 100, 100);
        final var geometry = new NativeContainerGeometry(List.of(
            draw(0, true, 1, 0, 0, 18, clip, 1), draw(0, true, 1, 40, 0, 18, clip, 1),
            draw(1, true, 1, 8, 0, 18, clip, 2), draw(2, false, 1, 70, 0, 18, clip, 3),
            draw(3, true, 0, 90, 0, 18, clip, 4)), 5);
        assertEquals(1, geometry.hovered(10, 2));
        assertEquals(0, geometry.hovered(41, 2));
        assertTrue(geometry.contains(0, 41, 2));
        assertFalse(geometry.contains(2, 72, 2));
        assertEquals(-1, geometry.hovered(95, 2));
        assertThrows(IllegalArgumentException.class, () -> geometry.requireComplete(5));
    }

    @Test
    void registeredScrolledRowsRemainCompleteWithoutPickingOutsideTheViewport() {
        final var clip = new NativeUiLayout.Rect(0, 0, 18, 18);
        final var geometry = new NativeContainerGeometry(List.of(
            draw(0, true, 1, 0, 0, 18, clip, 1), draw(1, true, 1, 0, 36, 18, clip, 1)), 2);
        geometry.requireComplete(2);
        assertEquals(0, geometry.hovered(1, 1));
        assertEquals(-1, geometry.hovered(1, 37));
    }

    @Test
    void nativeSlotButtonDefaultsUseItsAuthoredCellWhileExplicitOverridesRemainIntact() {
        final var props = new JsonObject();
        props.add("inventory_actions", new JsonArray());
        props.addProperty("inventory_slot", 0);
        final var button = new NativeUiScene.Node("button", "button", props, List.of(), Integer.MIN_VALUE);
        final var ownerProps = new JsonObject();
        ownerProps.add("size", JsonParser.parseString("[18,18]"));
        final var owner = new NativeUiScene.Node("cell", "input_panel", ownerProps, List.of(button), Integer.MIN_VALUE);
        final var solver = new NativeUiLayout(_ -> new NativeUiLayout.Size(200, 20));
        final var box = solver.layout(owner, 18, 18, Map.of());
        assertEquals(18, box.children().getFirst().bounds().width());
        assertEquals(18, box.children().getFirst().bounds().height());
        props.add("size", JsonParser.parseString("[12,16]"));
        final var explicit = solver.layout(owner, 18, 18, Map.of());
        assertEquals(12, explicit.children().getFirst().bounds().width());
        assertEquals(16, explicit.children().getFirst().bounds().height());
        props.remove("inventory_actions");
        props.remove("size");
        final var ordinary = solver.layout(owner, 18, 18, Map.of());
        assertEquals(18, ordinary.children().getFirst().bounds().width());
        assertEquals(18, ordinary.children().getFirst().bounds().height());
    }

    @Test
    void animatedSlotExtentUpdatesPickingWithoutLosingItsAuthoritativeAddress() {
        final var props = new JsonObject();
        props.add("inventory_actions", new JsonArray());
        props.addProperty("inventory_slot", 0);
        props.addProperty("anchor_from", "top_left");
        props.addProperty("anchor_to", "top_left");
        final var track = JsonParser.parseString("""
            {"anim_type":"size","from":[0,0],"to":[40,20],"duration":1,"play_event":"screen.entrance_push"}
            """).getAsJsonObject();
        final var program = new JsonObject();
        final var roots = new JsonArray();
        roots.add(0);
        final var tracks = new JsonArray();
        tracks.add(track);
        program.add("roots", roots);
        program.add("tracks", tracks);
        props.add("animation_program", program);
        final var scene = new NativeUiScene.Node("slot", "button", props, List.of(), Integer.MIN_VALUE);
        final var lifecycle = new NativeUiAnimationLifecycle(scene);
        final var animations = lifecycle.animations();
        animations.event(scene, "screen.entrance_push", 0);
        final var solver = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0), animations);
        final var initial = solver.layout(scene, 100, 100, Map.of());
        final var empty = new NativeContainerGeometry(NativeUiPresentation.draws(initial, _ -> false, node -> animations.opacityAt(node, 0)), 1);
        assertDoesNotThrow(() -> empty.requireComplete(1));
        assertEquals(-1, empty.hovered(0, 0));
        lifecycle.advance(500_000_000);
        final var expanded = solver.layout(scene, 100, 100, Map.of());
        final var geometry = new NativeContainerGeometry(NativeUiPresentation.draws(expanded, _ -> false, node -> animations.opacityAt(node, 500_000_000)), 1);
        assertEquals(0, geometry.hovered(19, 9));
        assertEquals(-1, geometry.hovered(21, 9));
        assertDoesNotThrow(() -> geometry.requireComplete(1));
        assertThrows(IllegalArgumentException.class, () -> geometry.requireComplete(2));
    }

    @Test
    void recipeCellsShareSlotPainterOrderClippingAndSourceSpecificCommands() {
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 1);
        final var recipe = recipe(7, 1);
        final var authority = Map.of(7, Set.of(NativeCookingAction.Mode.PRIMARY.button(), NativeCookingAction.Mode.SECONDARY.button()));
        final var geometry = new NativeContainerGeometry(List.of(slot, recipe), 1, authority);
        assertEquals(0, geometry.hovered(1, 1));
        assertNull(geometry.recipe(1, 1));
        assertEquals(-1, geometry.hovered(9, 1));
        assertFalse(geometry.contains(0, 9, 1));
        assertEquals(7, geometry.recipe(9, 1).id());
        assertEquals(NativeCookingAction.Mode.PRIMARY, geometry.recipe(9, 1).inputs().get("button.menu_select"));
        assertEquals(NativeCookingAction.Mode.SECONDARY, geometry.recipe(9, 1).inputs().get("button.menu_secondary_select"));
        assertFalse(geometry.closes(9, 1, "button.menu_select"));
        assertNull(new NativeContainerGeometry(List.of(recipe, slot), 1, authority).recipe(9, 1));
        for (final var inactive : List.of(new NativeUiPresentation.Draw(recipe.box(), 0, 1, true),
                new NativeUiPresentation.Draw(recipe.box(), 1, 1, false))) {
            final var hidden = new NativeContainerGeometry(List.of(slot, inactive), 1, authority);
            assertNull(hidden.recipe(9, 1));
            assertEquals(0, hidden.hovered(9, 1));
        }
    }

    @Test
    void recipeAdmissionRequiresActualScopeAndUnambiguousConsumedMappings() {
        final var authority = Map.of(7, Set.of(NativeCookingAction.Mode.PRIMARY.button(), NativeCookingAction.Mode.SECONDARY.button()));
        assertThrows(IllegalArgumentException.class, () -> new NativeContainerGeometry(List.of(recipe(7, 1)), 1));
        assertThrows(IllegalArgumentException.class, () -> new NativeContainerGeometry(List.of(recipe(8, 1)), 1, authority));
        for (int change = 0; change < 7; change++) {
            final var recipe = recipe(7, 1);
            final var props = recipe.box().node().properties();
            final var mapping = props.getAsJsonArray("recipe_actions").get(0).getAsJsonObject();
            switch (change) {
                case 0 -> props.addProperty("inventory_slot", 0);
                case 1 -> {
                    mapping.addProperty("consume_event", false);
                    props.getAsJsonArray("button_mappings").set(0, mapping.deepCopy());
                }
                case 2 -> {
                    mapping.addProperty("mapping_type", "global");
                    props.getAsJsonArray("button_mappings").set(0, mapping.deepCopy());
                }
                case 3 -> props.getAsJsonArray("button_mappings").add(JsonParser.parseString("""
                    {"from_button_id":"button.menu_select","to_button_id":"button.drop_one","mapping_type":"pressed"}
                    """));
                case 4 -> {
                    mapping.addProperty("from_button_id", "button.menu_secondary_select");
                    props.getAsJsonArray("button_mappings").set(0, mapping.deepCopy());
                }
                case 5 -> {
                    mapping.addProperty("handle_select", false);
                    props.getAsJsonArray("button_mappings").set(0, mapping.deepCopy());
                }
                case 6 -> {
                    mapping.addProperty("consume_event", "true");
                    props.getAsJsonArray("button_mappings").set(0, mapping.deepCopy());
                }
            }
            assertThrows(RuntimeException.class, () -> new NativeContainerGeometry(List.of(recipe), 1, authority));
        }
    }

    /** Hover rebuilds lend parsed controls to the next geometry. A withdrawn recipe action must not stay admitted. */
    @Test
    void aRebuiltGeometryRevalidatesRecipesWhoseAuthorityChanged() {
        final var slot = draw(0, true, 1, 0, 0, 18, new NativeUiLayout.Rect(0, 0, 100, 100), 0);
        final var recipe = recipe(7, 1);
        final var authority = Map.of(7, Set.of(NativeCookingAction.Mode.PRIMARY.button(), NativeCookingAction.Mode.SECONDARY.button()));
        final var first = new NativeContainerGeometry(List.of(recipe), 1, authority, false, false, false, Set.of(), null);
        final var hovered = new NativeContainerGeometry(List.of(slot, recipe), 1, authority, false, false, false, Set.of(), first);
        assertEquals(7, hovered.recipe(9, 1).id());
        assertEquals(0, hovered.hovered(1, 1));
        final var withdrawn = Map.of(7, Set.of(NativeCookingAction.Mode.PRIMARY.button()));
        assertThrows(IllegalArgumentException.class,
                () -> new NativeContainerGeometry(List.of(slot, recipe), 1, withdrawn, false, false, false, Set.of(), hovered));
    }

    private static NativeUiPresentation.Draw recipe(final int id, final float layer) {
        final var props = new JsonObject();
        props.addProperty("recipe_id", id);
        props.addProperty("collection", "recipe_book");
        final var mappings = JsonParser.parseString("""
            [{"from_button_id":"button.menu_select","to_button_id":"button.recipe_select","mapping_type":"pressed"},
             {"from_button_id":"button.menu_secondary_select","to_button_id":"button.recipe_secondary","mapping_type":"pressed"}]
            """).getAsJsonArray();
        props.add("button_mappings", mappings.deepCopy());
        props.add("recipe_actions", mappings);
        final var node = new NativeUiScene.Node("recipe", "button", props, List.of(), Integer.MIN_VALUE);
        final var bounds = new NativeUiLayout.Rect(0, 0, 18, 18);
        return new NativeUiPresentation.Draw(new NativeUiLayout.Box(node, bounds, new NativeUiLayout.Rect(8, 0, 10, 18),
                new NativeUiLayout.Size(18, 18), bounds, layer, List.of()), 1, 1, true);
    }

    private static NativeUiPresentation.Draw draw(final int slot, final boolean enabled, final float alpha,
            final float x, final float y, final float size, final NativeUiLayout.Rect clip, final float layer) {
        final var properties = new JsonObject();
        properties.addProperty("inventory_slot", slot);
        properties.add("inventory_actions", new JsonArray());
        final var node = new NativeUiScene.Node("slot", "button", properties, List.of(), -2);
        final var rect = new NativeUiLayout.Rect(x, y, size, size);
        return new NativeUiPresentation.Draw(new NativeUiLayout.Box(node, rect, clip, new NativeUiLayout.Size(size, size), rect, layer, List.of()), alpha, alpha, enabled);
    }

}
