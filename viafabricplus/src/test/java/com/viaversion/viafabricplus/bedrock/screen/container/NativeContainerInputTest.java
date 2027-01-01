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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class NativeContainerInputTest {

    @Test
    void slotEventsReadTheRetainedPropertyBagInsteadOfRenderSlotAnnotations() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var properties = toggle("slot", 0, false).properties();
        properties.addProperty("inventory_slot", 5);
        properties.addProperty("collection", "hotbar_items");
        properties.addProperty("collection_index", 5);
        final var bag = new JsonObject();
        bag.addProperty("#collection_name", "bundle_items");
        bag.addProperty("#collection_index", 2);
        properties.add("property_bag", bag);
        final var node = new NativeUiScene.Node("slot", "button", properties, List.of(), Integer.MIN_VALUE);
        refresh(input, node);
        input.pointer(5, 5, 1, 0, true);
        final var event = input.button("button.menu_select", true, 1, 0, true).events().getFirst();
        assertEquals("bundle_items", event.collection());
        assertEquals(2, event.collectionIndex());
        bag.addProperty("#collection_name", "inventory_items");
        bag.addProperty("#collection_index", 17);
        assertEquals("inventory_items", event.collection());
        assertEquals(17, event.collectionIndex());
        bag.addProperty("#collection_name", true);
        bag.addProperty("#collection_index", "17");
        assertEquals("", event.collection());
        assertEquals(-1, event.collectionIndex());
        properties.remove("property_bag");
        assertEquals("", event.collection());
        assertEquals(-1, event.collectionIndex());
    }

    @Test
    void collectionIndicesRequireNativeIntegerValuesBeforeNarrowingToSlotWidth() {
        final var bag = new JsonObject();
        final var properties = new JsonObject();
        properties.add("property_bag", bag);
        final var node = new NativeUiScene.Node("slot", "button", properties, List.of(), Integer.MIN_VALUE);
        final var event = new NativeContainerInput.Event(node, null, null);
        for (final var value : List.of("null", "true", "1.0", "1e0", "18446744073709551616", "-9223372036854775809")) {
            bag.add("#collection_index", JsonParser.parseString(value));
            assertEquals(-1, event.collectionIndex(), value);
        }
        bag.add("#collection_index", JsonParser.parseString("4294967298"));
        assertEquals(2, event.collectionIndex());
        bag.add("#collection_index", JsonParser.parseString("-9223372036854775808"));
        assertEquals(0, event.collectionIndex());
    }

    @Test
    void viewTabsUseAuthoredIndicesAndRetainTheirPhaseAcrossRefreshes() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var root = tabRoot();
        directionalRefresh(input, root);
        final var first = input.button("button.menu_tab_right", true, 1, 0, true);
        assertEquals(3, first.events().getFirst().change().index());
        assertFalse(first.events().getFirst().change().notifyController());
        assertTrue(root.children().getFirst().node().flag("toggle_state", false));
        assertFalse(root.children().getLast().node().flag("toggle_state", true));
        directionalRefresh(input, root);
        assertTrue(input.button("button.menu_tab_right", true, 1, 1, true).events().isEmpty());
        assertTrue(input.button("button.menu_tab_right", false, 1, 2, true).events().isEmpty());
        assertEquals(1, input.button("button.menu_tab_right", true, 1, 3, true).events().getFirst().change().index());
    }

    @Test
    void viewTabsSkipDisabledControlsButRetainZeroExtentAndTransparentToggles() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var root = tabRoot();
        root.children().getFirst().node().properties().addProperty("alpha", 0);
        root.children().get(1).node().properties().addProperty("enabled", false);
        directionalRefresh(input, root);
        assertTrue(input.button("button.menu_tab_right", true, 2, 0, true).events().isEmpty());
        assertEquals(3, input.button("button.menu_tab_right", false, 2, 1, true).events().getFirst().change().index());
        input.button("button.menu_tab_right", true, 2, 2, true);
        assertEquals(2, input.button("button.menu_tab_right", false, 2, 3, true).events().getFirst().change().index());
    }

    @Test
    void focusEnabledViewTabsDeliverHoverBeforeTheirGroupChange() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var root = tabRoot();
        final var target = root.children().getFirst().node();
        target.properties().addProperty("focus_enabled", true);
        final var hover = new JsonObject();
        hover.addProperty("to_button_id", "fixture.tab_hover");
        hover.addProperty("mapping_type", "pressed");
        final var mappings = new JsonArray();
        mappings.add(hover);
        target.properties().add("button_mappings", mappings);
        directionalRefresh(input, root);
        final var result = input.button("button.menu_tab_right", true, 1, 0, true);
        assertSame(target, input.focused());
        assertEquals(2, result.events().size());
        assertEquals(NativeUiInput.symbol("fixture.tab_hover"), result.events().getFirst().button().target());
        assertEquals(3, result.events().getLast().change().index());
        assertFalse(result.events().getLast().change().notifyController());
    }

    @Test
    void focusedViewTabsUseTheGeometryAfterRevealRelayout() {
        final var retained = new AtomicReference<NativeContainerInput>();
        final var root = tabRoot();
        final var target = root.children().getFirst().node();
        target.properties().addProperty("focus_enabled", true);
        final var hover = new JsonObject();
        hover.addProperty("to_button_id", "fixture.tab_hover");
        hover.addProperty("mapping_type", "pressed");
        final var mappings = new JsonArray();
        mappings.add(hover);
        target.properties().add("button_mappings", mappings);
        final var input = new NativeContainerInput(node -> {
            assertSame(target, node);
            final var bounds = new NativeUiLayout.Rect(100, 0, 20, 20);
            final var moved = new NativeUiLayout.Box(target, bounds, root.clip(), new NativeUiLayout.Size(20, 20), bounds, 0, List.of());
            final var children = new ArrayList<>(root.children());
            children.set(0, moved);
            directionalRefresh(retained.get(), new NativeUiLayout.Box(root.node(), root.bounds(), root.clip(), root.content(), root.scrollViewport(), 0, children));
        });
        retained.set(input);
        directionalRefresh(input, root);
        final var result = input.button("button.menu_tab_right", true, 1, 0, true);
        assertEquals(NativeUiInput.symbol("fixture.tab_hover"), result.events().getFirst().button().target());
        assertTrue(result.events().getFirst().button().pressed());
        assertEquals(3, result.events().getLast().change().index());
    }

    @Test
    void focusedOwnershipDoesNotLatchAnotherControlsFocusedButtonMapping() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var root = tabRoot();
        final List<NativeUiLayout.Box> children = new ArrayList<>();
        for (final var child : root.children()) {
            final var properties = child.node().properties();
            properties.addProperty("focus_enabled", true);
            properties.addProperty("consume_hover_events", true);
            final var mappings = new JsonArray();
            final var focused = mapping("button.menu_ok", "button.menu_select", "default");
            focused.addProperty("mapping_type", "focused");
            focused.addProperty("consume_event", false);
            mappings.add(focused);
            properties.add("button_mappings", mappings);
            final var bounds = new NativeUiLayout.Rect(0, 0, 20, 20);
            children.add(new NativeUiLayout.Box(child.node(), bounds, root.clip(), new NativeUiLayout.Size(20, 20), bounds, 0, List.of()));
        }
        directionalRefresh(input, new NativeUiLayout.Box(root.node(), root.bounds(), root.clip(), root.content(), root.scrollViewport(), 0, children));
        input.button("button.menu_tab_right", true, 1, 0, true);
        assertSame(children.getFirst().node(), input.focused());
        final var result = input.button("button.menu_ok", true, 1, 1, true);
        final var changes = result.events().stream().filter(event -> event.change() != null).toList();
        assertEquals(1, changes.size());
        assertEquals(2, changes.getFirst().change().index());
        assertTrue(children.getFirst().node().flag("toggle_state", false));
        assertTrue(children.getLast().node().flag("toggle_state", false));
    }

    private static NativeUiLayout.Box tabRoot() {
        final var properties = new JsonObject();
        properties.addProperty("hover_enabled", false);
        final var mappings = new JsonArray();
        for (final String direction : List.of("left", "right")) {
            mappings.add(mapping("button.menu_tab_" + direction, "button.menu_tab_" + direction, "view"));
        }
        properties.add("button_mappings", mappings);
        final List<NativeUiLayout.Box> children = new ArrayList<>();
        for (final int index : List.of(3, 1, 2)) {
            final var toggle = new JsonObject();
            toggle.addProperty("toggle_name", "navigation_tab");
            toggle.addProperty("toggle_group_forced_index", index);
            toggle.addProperty("toggle_state", index == 2);
            final var node = new NativeUiScene.Node("tab" + index, "toggle", toggle, List.of(), Integer.MIN_VALUE);
            final var bounds = new NativeUiLayout.Rect(index * 30, 0, 0, 0);
            children.add(new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(0, 0), bounds, 0, List.of()));
        }
        final var node = new NativeUiScene.Node("root", "input_panel", properties, children.stream().map(NativeUiLayout.Box::node).toList(), Integer.MIN_VALUE);
        final var bounds = new NativeUiLayout.Rect(0, 0, 200, 100);
        return new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(200, 100), bounds, 0, children);
    }

    @Test
    void globalReinjectionPreservesAnUnavailablePhaseBeforeForwardingTheOriginal() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var properties = new JsonObject();
        final var first = mapping("button.menu_right", "fixture.alias", "global");
        first.addProperty("input_mode_condition", "gamepad");
        final var mappings = new JsonArray();
        mappings.add(first);
        mappings.add(mapping("fixture.alias", "fixture.controller", "default"));
        properties.add("button_mappings", mappings);
        final var node = new NativeUiScene.Node("alias", "panel", properties, List.of(), Integer.MIN_VALUE);
        refresh(input, node);
        assertTrue(input.button("button.menu_right", true, 1, 0, true).events().isEmpty());
        final var result = input.button("button.menu_right", true, 3, 1, true);
        assertEquals(2, result.events().size());
        final var reinjected = result.events().getFirst().button();
        assertEquals(NativeUiInput.symbol("fixture.controller"), reinjected.target());
        assertEquals(2, reinjected.phase());
        assertFalse(reinjected.pressed());
        assertFalse(reinjected.transition());
        final var original = result.events().getLast().button();
        assertEquals(NativeUiInput.symbol("fixture.alias"), original.target());
        assertEquals(2, original.previous());
        assertTrue(original.pressed());
        assertTrue(original.transition());
    }

    @Test
    void globalHoverReinjectionUsesTheCurrentInputModeInsteadOfItsZeroModeHeader() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var root = directionalRoot();
        final var mappings = new JsonArray();
        mappings.add(mapping("button.menu_left", "button.menu_left", "view"));
        mappings.add(mapping("button.menu_right", "fixture.alias", "global"));
        mappings.add(mapping("fixture.alias", "button.menu_right", "view"));
        root.node().properties().add("button_mappings", mappings);
        final var hover = new JsonObject();
        hover.addProperty("to_button_id", "fixture.alias");
        hover.addProperty("mapping_type", "pressed");
        hover.addProperty("scope", "global");
        final var hoverMappings = new JsonArray();
        hoverMappings.add(hover);
        root.children().get(1).node().properties().add("button_mappings", hoverMappings);
        directionalRefresh(input, root);
        input.button("button.menu_right", true, 2, 0, true);
        input.button("button.menu_right", true, 2, 1, true);
        input.button("button.menu_left", true, 2, 2, true);
        assertNull(input.focused());
        input.button("button.menu_left", false, 2, 3, true);
        assertSame(root.children().getLast().node(), input.focused());
    }

    @Test
    void focusHoverDoesNotReplaceThePhysicalPointerUsedForReinjectedClipping() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var root = directionalRoot();
        final var mappings = new JsonArray();
        mappings.add(mapping("button.menu_left", "button.menu_left", "view"));
        mappings.add(mapping("button.menu_right", "fixture.alias", "global"));
        root.node().properties().add("button_mappings", mappings);
        final var scoped = mapping("fixture.alias", "fixture.controller", "default");
        scoped.addProperty("mapping_type", "pressed");
        final var scopedMappings = new JsonArray();
        scopedMappings.add(scoped);
        root.children().get(1).node().properties().add("button_mappings", scopedMappings);
        final var properties = new JsonObject();
        properties.addProperty("clips_children", true);
        final var clipNode = new NativeUiScene.Node("clip", "panel", properties, List.of(), Integer.MIN_VALUE);
        final var bounds = new NativeUiLayout.Rect(0, 0, 100, 100);
        final var clip = new NativeUiLayout.Box(clipNode, bounds, bounds, new NativeUiLayout.Size(100, 100), bounds, 0, root.children());
        final var clipped = new NativeUiLayout.Box(root.node(), root.bounds(), root.clip(), root.content(), root.scrollViewport(), 0, List.of(clip));
        directionalRefresh(input, clipped);
        input.pointer(190, 90, 1, 0, true);
        input.button("button.menu_left", true, 1, 1, true);
        assertSame(root.children().get(1).node(), input.focused());
        for (int step = 0; step < 2; step++) {
            final var result = input.button("button.menu_right", true, 1, step + 2, true);
            assertEquals(1, result.events().size());
            assertEquals(NativeUiInput.symbol("fixture.alias"), result.events().getFirst().button().target());
        }
    }

    private static JsonObject mapping(final String source, final String target, final String scope) {
        final var mapping = new JsonObject();
        mapping.addProperty("from_button_id", source);
        mapping.addProperty("to_button_id", target);
        mapping.addProperty("mapping_type", "global");
        mapping.addProperty("scope", scope);
        mapping.addProperty("button_up_right_of_first_refusal", false);
        return mapping;
    }

    @Test
    void focusHoverUsesTheGeometryAfterRevealRelayout() {
        final var retained = new AtomicReference<NativeContainerInput>();
        final var root = directionalRoot();
        final var selected = root.children().get(1).node();
        final var mapping = new JsonObject();
        mapping.addProperty("to_button_id", "fixture.hover");
        mapping.addProperty("mapping_type", "pressed");
        final var mappings = new JsonArray();
        mappings.add(mapping);
        selected.properties().add("button_mappings", mappings);
        final var input = new NativeContainerInput(focused -> {
            assertSame(selected, focused);
            final var before = root.children().get(1);
            final var bounds = new NativeUiLayout.Rect(120, 20, 20, 20);
            final var after = new NativeUiLayout.Box(selected, bounds, before.clip(), before.content(), before.scrollViewport(), 0, List.of());
            final var relaid = new NativeUiLayout.Box(root.node(), root.bounds(), root.clip(), root.content(), root.scrollViewport(), 0,
                List.of(root.children().getFirst(), after, root.children().getLast()));
            directionalRefresh(retained.get(), relaid);
        });
        retained.set(input);
        directionalRefresh(input, root);
        final var events = input.button("button.menu_right", true, 1, 0, true).events();
        assertEquals(1, events.size());
        assertSame(selected, events.getFirst().node());
        assertTrue(events.getFirst().button().pressed());
    }

    @Test
    void viewDirectionsUseActivationEdgesAndRetainHeldPhasesAcrossRefresh() {
        final var input = new NativeContainerInput(_ -> {
        });
        var root = directionalRoot();
        directionalRefresh(input, root);
        final var preferred = root.children().get(1).node();
        assertTrue(input.button("button.menu_right", true, 1, 0, true).consumed());
        assertSame(preferred, input.focused());
        input.button("button.menu_right", true, 1, 1, true);
        assertSame(preferred, input.focused());
        root = directionalRoot();
        directionalRefresh(input, root);
        input.button("button.menu_right", true, 1, 2, true);
        assertSame(root.children().get(1).node(), input.focused());
        input.button("button.menu_right", false, 1, 3, true);
        input.button("button.menu_right", true, 1, 4, true);
        assertSame(root.children().get(2).node(), input.focused());

        final var touch = new NativeContainerInput(_ -> {
        });
        directionalRefresh(touch, root);
        touch.button("button.menu_right", true, 2, 0, true);
        assertNull(touch.focused());
        touch.button("button.menu_right", false, 2, 1, true);
        assertSame(root.children().get(1).node(), touch.focused());
    }

    @Test
    void viewFocusDeliversNestedHoverBeforePreviouslyQueuedControllerButtons() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var root = directionalRoot();
        final var source = root.children().getFirst().node();
        final var mapping = new JsonObject();
        mapping.addProperty("from_button_id", "button.menu_right");
        mapping.addProperty("to_button_id", "fixture.controller");
        mapping.addProperty("mapping_type", "global");
        mapping.addProperty("consume_event", false);
        final var mappings = new JsonArray();
        mappings.add(mapping);
        source.properties().add("button_mappings", mappings);
        final var target = root.children().get(1).node();
        final var hover = new JsonObject();
        hover.addProperty("to_button_id", "fixture.hover");
        hover.addProperty("mapping_type", "pressed");
        final var hoverMappings = new JsonArray();
        hoverMappings.add(hover);
        target.properties().add("button_mappings", hoverMappings);
        directionalRefresh(input, root);
        final var result = input.button("button.menu_right", true, 1, 0, true);
        assertEquals(2, result.events().size());
        assertSame(target, result.events().getFirst().node());
        assertEquals(NativeUiInput.symbol("fixture.hover"), result.events().getFirst().button().target());
        assertTrue(result.events().getFirst().button().pressed());
        assertSame(source, result.events().getLast().node());
        assertEquals(NativeUiInput.symbol("fixture.controller"), result.events().getLast().button().target());
    }

    private static NativeUiLayout.Box directionalRoot() {
        final var rootNode = navigation();
        rootNode.properties().addProperty("hover_enabled", false);
        final var bounds = new NativeUiLayout.Rect(0, 0, 200, 100);
        final List<NativeUiLayout.Box> children = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            final var properties = new JsonObject();
            properties.addProperty("focus_enabled", true);
            properties.addProperty("focus_wrap_enabled", false);
            properties.addProperty("default_focus_precedence", index == 1 ? 2 : 0);
            final var node = new NativeUiScene.Node("candidate" + index, "panel", properties, List.of(), Integer.MIN_VALUE);
            final var rect = new NativeUiLayout.Rect(index * 40, 0, 20, 20);
            children.add(new NativeUiLayout.Box(node, rect, bounds, new NativeUiLayout.Size(20, 20), bounds, 0, List.of()));
        }
        final var scene = new NativeUiScene.Node(rootNode.name(), rootNode.type(), rootNode.properties(),
            children.stream().map(NativeUiLayout.Box::node).toList(), rootNode.action());
        return new NativeUiLayout.Box(scene, bounds, bounds, new NativeUiLayout.Size(200, 100), bounds, 0, List.copyOf(children));
    }

    private static void directionalRefresh(final NativeContainerInput input, final NativeUiLayout.Box root) {
        final var draws = new ArrayList<NativeUiPresentation.Draw>();
        collectDraws(root, draws);
        input.prepare(root.node());
        input.layout(root, draws, 200, 100);
    }

    private static void collectDraws(final NativeUiLayout.Box box, final List<NativeUiPresentation.Draw> draws) {
        draws.add(new NativeUiPresentation.Draw(box, 1, 1, true));
        for (final var child : box.children()) {
            collectDraws(child, draws);
        }
    }

    @Test
    void touchReleaseQueuesItsToggleChangeEvenWhenTheButtonHasViewScope() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var node = toggle("filter", 0, false);
        node.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("scope", "view");
        refresh(input, node);
        input.pointer(5, 5, 1, 0, true);
        assertTrue(input.button("button.menu_select", true, 2, 0, true).events().isEmpty());
        final var release = input.button("button.menu_select", false, 2, 1, true);
        assertEquals(1, release.events().size());
        assertNull(release.events().getFirst().button());
        assertTrue(release.events().getFirst().change().checked());
        assertTrue(input.button("button.menu_select", true, 2, 2, true).events().isEmpty());
        assertFalse(input.button("button.menu_select", false, 2, 3, true).events().getFirst().change().checked());
    }

    @Test
    void capturedReleasesFollowRetainedControlsButCannotResurrectRemovedControls() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var node = toggle("filter", 0, false);
        node.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("button_up_right_of_first_refusal", true);
        refresh(input, node);
        input.pointer(5, 5, 1, 0, true);
        input.button("button.menu_select", true, 1, 0, true);
        assertTrue(input.captures("button.menu_select"));
        final var replacement = new NativeUiScene.Node(node.name(), node.type(), node.properties().deepCopy(), List.of(), Integer.MIN_VALUE);
        replacement.properties().addProperty("toggle_state", false);
        refresh(input, replacement);
        assertTrue(replacement.flag("toggle_state", false));
        input.pointer(80, 80, 1, 0, true);
        final var released = input.button("button.menu_select", false, 1, 1, true);
        assertEquals(1, released.events().size());
        assertSame(replacement, released.events().getFirst().node());
        assertEquals(1, released.events().getFirst().button().previous());
        assertFalse(input.captures("button.menu_select"));
        input.pointer(5, 5, 1, 0, true);
        input.button("button.menu_select", true, 1, 2, true);
        refresh(input);
        assertFalse(input.captures("button.menu_select"));
        refresh(input, replacement);
        input.pointer(80, 80, 1, 0, true);
        assertTrue(input.button("button.menu_select", false, 1, 3, true).events().isEmpty());
    }

    @Test
    void replacingTheSameNamedFactoryControlDoesNotInheritItsCapturedReleaseOrToggleState() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var node = toggle("popup_tip_text", 0, false);
        node.properties().addProperty("factory_instance_id", 1);
        node.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("button_up_right_of_first_refusal", true);
        refresh(input, node);
        input.pointer(5, 5, 1, 0, true);
        input.button("button.menu_select", true, 1, 0, true);
        assertTrue(input.captures("button.menu_select"));
        final var replacement = new NativeUiScene.Node(node.name(), node.type(), node.properties().deepCopy(), List.of(), Integer.MIN_VALUE);
        replacement.properties().addProperty("factory_instance_id", 2);
        replacement.properties().addProperty("toggle_state", false);
        refresh(input, replacement);
        assertFalse(input.captures("button.menu_select"));
        assertFalse(replacement.flag("toggle_state", false));
        input.pointer(80, 80, 1, 0, true);
        assertTrue(input.button("button.menu_select", false, 1, 1, true).events().isEmpty());
    }

    @Test
    void radioChangesClearHiddenOrdinarySiblingsButKeepDuplicateIndices() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var selected = toggle("selected", 1, false);
        selected.properties().addProperty("radio_toggle_group", true);
        selected.properties().addProperty("toggle_group_default_selected", 2);
        final var sibling = toggle("sibling", 2, true);
        sibling.properties().addProperty("visible", false);
        final var duplicate = toggle("duplicate", 1, true);
        duplicate.properties().addProperty("visible", false);
        refresh(input, selected, sibling, duplicate);
        input.pointer(5, 5, 1, 0, true);
        final var result = input.button("button.menu_select", true, 1, 0, true);
        assertEquals(1, result.events().stream().filter(event -> event.change() != null).count());
        assertTrue(selected.flag("toggle_state", false));
        assertFalse(sibling.flag("toggle_state", true));
        assertTrue(duplicate.flag("toggle_state", false));
    }

    @Test
    void focusedMappingsUseRetainedFocusAndHoverEventsDoNotMoveFocus() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var node = toggle("filter", 1, false);
        node.properties().addProperty("focus_enabled", true);
        final var mapping = node.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject();
        mapping.addProperty("from_button_id", "button.menu_ok");
        mapping.addProperty("mapping_type", "focused");
        final var hover = new JsonObject();
        hover.addProperty("to_button_id", "button.filter_toggle_hovered");
        hover.addProperty("mapping_type", "pressed");
        node.properties().getAsJsonArray("button_mappings").add(hover);
        refresh(input, navigation(), node);
        final var pointer = input.pointer(5, 5, 1, 0, true);
        assertNull(input.focused());
        assertFalse(pointer.events().getFirst().button().transition());
        input.pointer(80, 80, 1, 0, true);
        assertTrue(input.button("button.menu_ok", true, 1, 0, true).events().isEmpty());
        assertTrue(input.button("button.menu_right", true, 1, 1, true).consumed());
        assertTrue(input.button("button.menu_ok", true, 1, 1, true).events().getFirst().change().checked());
        final var next = new NativeUiScene.Node(node.name(), node.type(), node.properties().deepCopy(), List.of(), Integer.MIN_VALUE);
        refresh(input, next);
        assertSame(next, input.focused());
        input.button("button.menu_ok", false, 1, 2, true);
        assertFalse(input.button("button.menu_ok", true, 1, 3, true).events().getFirst().change().checked());
    }

    @Test
    void pointerAdmissionUsesTheScrollViewportInsteadOfTheOwnerBounds() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var node = toggle("clipped", 0, false);
        final var bounds = new NativeUiLayout.Rect(0, 0, 100, 100);
        final var viewport = new NativeUiLayout.Rect(0, 0, 10, 100);
        final var child = new NativeUiLayout.Box(node, new NativeUiLayout.Rect(50, 0, 20, 20), viewport,
            new NativeUiLayout.Size(20, 20), viewport, 0, List.of());
        final var scroll = new NativeUiScene.Node("scroll", "scroll_view", new JsonObject(), List.of(node), Integer.MIN_VALUE);
        final var root = new NativeUiLayout.Box(scroll, bounds, bounds, new NativeUiLayout.Size(100, 100), viewport, 0, List.of(child));
        input.prepare(root.node());
        input.layout(root, List.of(new NativeUiPresentation.Draw(child, 1, 1, true)), 100, 100);
        input.pointer(55, 5, 1, 0, true);
        assertTrue(input.button("button.menu_select", true, 1, 0, true).events().isEmpty());
        assertFalse(node.flag("toggle_state", true));
    }

    @Test
    void unsupportedScreenRoutingIsRejectedBeforeNonPreferenceControlsReceiveInput() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var properties = toggle("slot", 0, false).properties();
        final var mapping = properties.getAsJsonArray("button_mappings").get(0).getAsJsonObject();
        mapping.addProperty("scope", "view");
        mapping.addProperty("to_button_id", "button.cast_subpage_right");
        final var node = new NativeUiScene.Node("slot", "button", properties, List.of(), Integer.MIN_VALUE);
        assertThrows(IllegalArgumentException.class, () -> refresh(input, node));
        mapping.addProperty("scope", "global");
        mapping.addProperty("from_button_id", "any");
        assertThrows(IllegalArgumentException.class, () -> refresh(input, node));
    }

    @Test
    void blockedComponentsRetireButtonPhasesWithoutChangingTheirCheckedState() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var node = toggle("filter", 0, false);
        refresh(input, node);
        input.pointer(5, 5, 1, 0, true);
        assertTrue(input.button("button.menu_select", true, 1, 0, false).events().stream().noneMatch(event -> event.change() != null));
        input.button("button.menu_select", false, 1, 1, false);
        assertFalse(node.flag("toggle_state", true));
        assertTrue(input.button("button.menu_select", true, 1, 2, true).events().getFirst().change().checked());
    }

    @Test
    void slotInputConsumesBeforeTheCoveredPreference() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var preference = toggle("preference", 1, false);
        final var slotProperties = preference.properties().deepCopy();
        slotProperties.addProperty("inventory_slot", 0);
        final var slot = new NativeUiScene.Node("slot", "button", slotProperties, List.of(), Integer.MIN_VALUE);
        refresh(input, preference, slot);
        input.pointer(5, 5, 1, 0, true);
        final var result = input.button("button.menu_select", true, 1, 0, true);
        assertTrue(result.consumed());
        assertEquals(1, result.events().size());
        assertSame(slot, result.events().getFirst().node());
        assertNull(result.events().getFirst().change());
        assertFalse(preference.flag("toggle_state", true));
    }

    private static NativeUiScene.Node navigation() {
        final var properties = new JsonObject();
        final var mapping = new JsonObject();
        mapping.addProperty("from_button_id", "button.menu_right");
        mapping.addProperty("to_button_id", "button.menu_right");
        mapping.addProperty("mapping_type", "global");
        mapping.addProperty("scope", "view");
        properties.add("button_mappings", new JsonArray());
        properties.getAsJsonArray("button_mappings").add(mapping);
        return new NativeUiScene.Node("navigation", "panel", properties, List.of(), Integer.MIN_VALUE);
    }

    private static NativeUiScene.Node toggle(final String name, final int index, final boolean checked) {
        final var properties = new JsonObject();
        properties.addProperty("toggle_name", "toggle.enable_filtering");
        properties.addProperty("toggle_group_forced_index", index);
        properties.addProperty("toggle_state", checked);
        final var mappings = new JsonArray();
        final var mapping = new JsonObject();
        mapping.addProperty("from_button_id", "button.menu_select");
        mapping.addProperty("to_button_id", "button.menu_select");
        mapping.addProperty("mapping_type", "pressed");
        mappings.add(mapping);
        properties.add("button_mappings", mappings);
        return new NativeUiScene.Node(name, "toggle", properties, List.of(), Integer.MIN_VALUE);
    }

    private static void refresh(final NativeContainerInput input, final NativeUiScene.Node... nodes) {
        final var bounds = new NativeUiLayout.Rect(0, 0, 100, 100);
        final var children = Arrays.stream(nodes).map(node -> new NativeUiLayout.Box(node,
            new NativeUiLayout.Rect(0, 0, 20, 20), bounds, new NativeUiLayout.Size(20, 20), bounds, 0, List.of())).toList();
        final var rootNode = new NativeUiScene.Node("root", "panel", new JsonObject(), List.of(nodes), Integer.MIN_VALUE);
        final var root = new NativeUiLayout.Box(rootNode, bounds, bounds, new NativeUiLayout.Size(100, 100), bounds, 0, children);
        final var draws = children.stream().filter(box -> box.node().flag("visible", true)).map(box -> new NativeUiPresentation.Draw(box, 1, 1, true)).toList();
        input.prepare(root.node());
        input.layout(root, draws, 100, 100);
    }

}
