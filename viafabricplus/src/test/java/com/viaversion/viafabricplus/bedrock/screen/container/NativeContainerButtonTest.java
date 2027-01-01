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
import com.google.gson.JsonPrimitive;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeContainerButtonTest {

    @Test
    void matchingSceneCopiesDoNotReplayAliasedVisibilityCallbacks() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var owner = nestedInput(false, true);
        owner.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("handle_select", false);
        layout(input, owner);
        final var first = input.button("button.menu_ok", true, 1, 1, true);
        assertSame(owner.children().getFirst(), first.events().get(1).node());
        assertEquals(2, first.events().get(1).button().previous());

        final var replacement = nestedInput(false, true);
        replacement.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("handle_select", false);
        layout(input, replacement);
        final var repeated = input.button("button.menu_ok", true, 1, 2, true);
        assertSame(replacement.children().getFirst(), repeated.events().get(1).node());
        assertEquals(1, repeated.events().get(1).button().previous());
        assertTrue(replacement.children().getFirst().flag("visible", false));
    }

    @Test
    void namedVisibilityCallbacksPrecedeLaterControlsButRegistrationWaitsForPrepare() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var owner = nestedInput(false, false);
        final var child = owner.children().getFirst();
        layout(input, owner);
        final var pressed = input.button("button.menu_ok", true, 1, 1, true);
        assertEquals(2, pressed.events().size());
        assertSame(child, pressed.events().get(1).node());
        assertEquals(2, pressed.events().get(1).button().previous());
        assertFalse(child.flag("visible", true));
        assertTrue(input.enabled(child));
        layout(input, owner);
        assertFalse(input.enabled(child));
        assertEquals(1, input.button("button.menu_ok", false, 1, 2, true).events().size());
        assertTrue(child.flag("visible", false));
        assertFalse(input.enabled(child));
        layout(input, owner);
        assertTrue(input.enabled(child));
    }

    @Test
    void aLaterParentSetterInvalidatesTheChildsAlreadyDeliveredMapping() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var owner = nestedInput(true, false);
        final var child = owner.children().getFirst();
        layout(input, owner);
        final var first = input.button("button.menu_ok", true, 1, 1, true);
        assertSame(child, first.events().getFirst().node());
        assertEquals(0, first.events().getFirst().button().previous());
        final var repeated = input.button("button.menu_ok", true, 1, 2, true);
        assertSame(child, repeated.events().getFirst().node());
        assertEquals(2, repeated.events().getFirst().button().previous());
    }

    @Test
    void initialAliasedSettersReachChildComponentsBeforeTheirFinalVisibleState() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var owner = nestedInput(true, true);
        final var child = owner.children().getFirst();
        layout(input, owner);
        assertTrue(child.flag("visible", false));
        final var first = input.button("button.menu_ok", true, 1, 1, true);
        assertSame(child, first.events().getFirst().node());
        assertEquals(2, first.events().getFirst().button().previous());
    }

    @Test
    void aSelfReferenceResetsButtonAppearanceBeforeTheSenderCommitsItsPhase() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var owner = button(false, true);
        owner.properties().addProperty("default_control", owner.name());
        owner.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("mapping_type", "global");
        layout(input, owner);
        final var first = input.button("button.menu_ok", true, 1, 1, true);
        assertEquals(0, first.events().getFirst().button().previous());
        assertTrue(owner.flag("visible", false));
        assertFalse(owner.children().get(2).flag("visible", true));
        final var repeated = input.button("button.menu_ok", true, 1, 2, true);
        assertEquals(1, repeated.events().getFirst().button().previous());
        assertFalse(repeated.events().getFirst().button().transition());
        assertFalse(owner.children().get(2).flag("visible", true));
    }

    @Test
    void hiddenControlsRetireMappingsButDeliverTheirCapturedGlobalRelease() {
        for (final boolean own : List.of(false, true)) {
            for (final String property : List.of("visible", "ignored")) {
                final var input = new NativeContainerInput(_ -> {
                });
                final var button = button(true, true);
                final var mapping = button.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject();
                mapping.addProperty("mapping_type", "global");
                mapping.addProperty("button_up_right_of_first_refusal", true);
                final var host = new NativeUiScene.Node("host", "panel", properties(100, 100), List.of(button), Integer.MIN_VALUE);
                final var target = own ? button : host;
                layout(input, host);
                input.pointer(5, 5, 1, 0, true);
                input.button("button.menu_ok", true, 1, 1, true);
                target.properties().addProperty(property, property.equals("ignored"));
                layout(input, host);
                assertTrue(button.children().getFirst().flag("visible", true));
                assertTrue(input.captures("button.menu_ok"));
                assertTrue(input.button("button.menu_ok", true, 1, 2, true).events().isEmpty());
                final var release = input.button("button.menu_ok", false, 1, 3, true);
                assertEquals(1, release.events().size());
                assertEquals(2, release.events().getFirst().button().previous());
                assertFalse(input.captures("button.menu_ok"));
                layout(input, host);
                assertTrue(input.button("button.menu_ok", false, 1, 4, true).events().isEmpty());
                target.properties().addProperty(property, property.equals("visible"));
                layout(input, host);
                final var reopened = input.button("button.menu_ok", true, 1, 5, true);
                assertEquals(own ? 2 : 0, reopened.events().getFirst().button().previous());
                assertTrue(button.children().get(2).flag("visible", true));
            }
        }
    }

    @Test
    void initiallyHiddenControlsInvalidateMappingsWhenTheScreenAdmitsItsTree() {
        for (final boolean own : List.of(false, true)) {
            for (final String property : List.of("visible", "ignored")) {
                final var input = new NativeContainerInput(_ -> {
                });
                final var button = button(true, true);
                button.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("mapping_type", "global");
                final var host = new NativeUiScene.Node("host", "panel", properties(100, 100), List.of(button), Integer.MIN_VALUE);
                final var target = own ? button : host;
                target.properties().addProperty(property, property.equals("ignored"));
                layout(input, host);
                assertTrue(input.button("button.menu_ok", true, 1, 1, true).events().isEmpty());
                target.properties().addProperty(property, property.equals("visible"));
                layout(input, host);
                assertEquals(2, input.button("button.menu_ok", true, 1, 2, true).events().getFirst().button().previous());
            }
        }
    }

    @Test
    void retainedPressChangesLayoutAndConsumptionBeforeTheNextMatchingScene() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var original = button(false, true);
        final var hover = new JsonObject();
        hover.addProperty("to_button_id", "fixture.hover");
        hover.addProperty("mapping_type", "pressed");
        original.properties().getAsJsonArray("button_mappings").add(hover);
        assertEquals(10, layout(input, original).bounds().width(), 0.0001);
        assertFalse(input.pointer(5, 5, 1, 0, true).consumed());
        assertFalse(input.button("button.menu_ok", true, 1, 1, true).consumed());
        assertEquals(30, layout(input, original).bounds().width(), 0.0001);
        final var replacement = button(false, true);
        replacement.properties().getAsJsonArray("button_mappings").add(hover.deepCopy());
        assertEquals(30, layout(input, replacement).bounds().width(), 0.0001);
        assertTrue(replacement.children().get(2).flag("visible", true));
        assertFalse(input.button("button.menu_ok", false, 1, 2, true).consumed());
        assertEquals(20, layout(input, replacement).bounds().width(), 0.0001);
    }

    @Test
    void ancestorAndOwnEnabledChangesKeepTheirSeparatePressLifetimes() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var button = button(true, true);
        final var host = new NativeUiScene.Node("host", "panel", properties(100, 100), List.of(button), Integer.MIN_VALUE);
        layout(input, host);
        input.pointer(5, 5, 1, 0, true);
        input.button("button.menu_ok", true, 1, 1, true);
        host.properties().addProperty("enabled", false);
        layout(input, host);
        assertTrue(button.children().getLast().flag("visible", true));
        host.properties().addProperty("enabled", true);
        layout(input, host);
        assertTrue(button.children().get(2).flag("visible", true));
        button.properties().addProperty("enabled", false);
        layout(input, host);
        button.properties().addProperty("enabled", true);
        layout(input, host);
        assertTrue(button.children().get(1).flag("visible", true));
        assertFalse(button.children().get(2).flag("visible", true));
    }

    @Test
    void suppressedSelectionSurvivesReplacementUntilAnActualPropertyEvent() {
        final var input = new NativeContainerInput(_ -> {
        });
        final var original = button(true, false);
        final var originalHost = new NativeUiScene.Node("host", "panel", properties(100, 100), List.of(original), Integer.MIN_VALUE);
        layout(input, originalHost);
        input.pointer(5, 5, 1, 0, true);
        input.button("button.menu_ok", true, 1, 1, true);
        assertTrue(original.children().get(1).flag("visible", true));
        final var replacement = button(true, false);
        final var host = new NativeUiScene.Node("host", "panel", properties(100, 100), List.of(replacement), Integer.MIN_VALUE);
        layout(input, host);
        assertTrue(replacement.children().get(1).flag("visible", true));
        assertFalse(replacement.children().get(2).flag("visible", true));
        host.properties().addProperty("enabled", false);
        layout(input, host);
        host.properties().addProperty("enabled", true);
        layout(input, host);
        assertTrue(replacement.children().get(2).flag("visible", true));
    }

    private static NativeUiScene.Node nestedInput(final boolean childFirst, final boolean alias) {
        final var owner = button(false, true);
        owner.properties().addProperty("layer", 10);
        final var mapping = owner.properties().getAsJsonArray("button_mappings").get(0).getAsJsonObject();
        mapping.addProperty("mapping_type", "global");
        if (alias) {
            owner.properties().addProperty("hover_control", "default");
            owner.properties().addProperty("pressed_control", "default");
        }
        final var children = new ArrayList<>(owner.children());
        final var original = children.getFirst();
        original.properties().addProperty("layer", childFirst ? 1 : -1);
        final var childMapping = mapping.deepCopy();
        childMapping.addProperty("to_button_id", "fixture.child");
        childMapping.addProperty("consume_event", false);
        final var mappings = new JsonArray();
        mappings.add(childMapping);
        original.properties().add("button_mappings", mappings);
        children.set(0, new NativeUiScene.Node(original.name(), "input_panel", original.properties(), original.children(), original.action()));
        return new NativeUiScene.Node(owner.name(), owner.type(), owner.properties(), List.copyOf(children), owner.action());
    }

    private static NativeUiLayout.Box layout(final NativeContainerInput input, final NativeUiScene.Node node) {
        input.prepare(node);
        final var root = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(node, 100, 100, Map.of());
        final var draws = NativeUiPresentation.draws(root, _ -> true, _ -> new NativeUiPresentation.Opacity(1, 1), input::hasButtonState);
        input.layout(root, draws, 100, 100);
        return root;
    }

    private static NativeUiScene.Node button(final boolean consume, final boolean select) {
        final var properties = properties(0, 20);
        properties.getAsJsonArray("size").set(0, new JsonPrimitive("100%c"));
        properties.addProperty("consume_event", consume);
        final var mapping = new JsonObject();
        mapping.addProperty("from_button_id", "button.menu_ok");
        mapping.addProperty("to_button_id", "button.menu_select");
        mapping.addProperty("mapping_type", "pressed");
        mapping.addProperty("handle_select", select);
        final var mappings = new JsonArray();
        mappings.add(mapping);
        properties.add("button_mappings", mappings);
        final List<NativeUiScene.Node> children = new ArrayList<>();
        for (final String role : List.of("default", "hover", "pressed", "locked")) {
            final var child = new NativeUiScene.Node(role, "panel", properties((children.size() + 1) * 10, 20), List.of(), Integer.MIN_VALUE);
            children.add(child);
            properties.addProperty(role + "_control", role);
        }
        return new NativeUiScene.Node("owner", "button", properties, List.copyOf(children), 0);
    }

    private static JsonObject properties(final int width, final int height) {
        final var properties = new JsonObject();
        properties.addProperty("anchor_from", "top_left");
        properties.addProperty("anchor_to", "top_left");
        final var size = new JsonArray();
        size.add(width);
        size.add(height);
        properties.add("size", size);
        return properties;
    }

}
