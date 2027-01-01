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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import net.pistonmaster.stackanvil.jsonui.NativeUiCursorPlacement;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import net.pistonmaster.stackanvil.jsonui.NativeUiScroll;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiLayoutTest {

    @Test
    void nestedFillRowsLayOutTheLastButtonAtTheRemainingHeight() {
        final JsonObject root = node("stack_panel", 640, 360);
        JsonObject parent = root;
        float used = 0;
        for (float height = 128; height >= 1F / 256; height /= 2) {
            final JsonObject row = node("stack_panel", "100%", "fill");
            children(parent, node("panel", "100%", height), row);
            used += height;
            parent = row;
        }
        children(parent, node("button", "100%", "100%"));
        var result = layout(scene(root), 640, 360);
        while (!result.children().isEmpty()) {
            result = result.children().getLast();
        }
        assertEquals(new NativeUiLayout.Rect(0, used, 640, 360 - used), result.bounds());
    }

    @Test
    void contentSizedToggleRowKeepsItsWrappedLabelAboveTheFollowingCaption() {
        final JsonObject root = node("stack_panel", 200, "100%c");
        final JsonObject row = node("panel", "100%", "100%c - 16px + 2px");
        row.add("min_size", pair(0, 16));
        final JsonObject toggle = node("toggle", 16, 16);
        final JsonObject label = node("label", 140, 20);
        label.addProperty("anchor_from", "top_left");
        label.addProperty("anchor_to", "top_left");
        label.add("offset", pair(34, 0));
        children(row, toggle, label);
        children(root, row, node("label", 200, 12));

        final var box = layout(scene(root), 640, 360);
        final var toggleRow = box.children().getFirst();
        final var wrappedLabel = toggleRow.children().get(1).bounds();
        assertEquals(22, toggleRow.bounds().height());
        assertTrue(box.children().get(1).bounds().y() >= wrappedLabel.y() + wrappedLabel.height());
    }

    @Test
    void anEditBoxWithoutTheSizeFillsItsParent() {
        // Mystrick's cosmetics search field declares only its wrapper size; native Bedrock draws it across that wrapper.
        final JsonObject root = node("panel", 200, 24);
        final JsonObject edit = new JsonObject();
        edit.addProperty("type", "edit_box");
        children(root, edit);

        final var field = layout(scene(root), 640, 360).children().getFirst().bounds();
        assertEquals(200, field.width());
        assertEquals(24, field.height());
    }

    @Test
    void childSizeSumsBothAxesIndependentlyOfStackOrientationAndMaximumChildSizing() {
        for (final String type : new String[]{"panel", "stack_panel"}) {
            for (final String orientation : new String[]{"vertical", "horizontal"}) {
                final JsonObject root = node(type, "100%c", "100%c");
                root.addProperty("orientation", orientation);
                children(root, node("panel", 16, 16), node("panel", 20, 20));
                final var summed = layout(scene(root), 640, 360);
                assertEquals(36, summed.bounds().width());
                assertEquals(36, summed.bounds().height());
                root.add("size", pair("100%cm", "100%cm"));
                final var maximum = layout(scene(root), 640, 360);
                assertEquals(20, maximum.bounds().width());
                assertEquals(20, maximum.bounds().height());
            }
        }
    }

    @Test
    void measuresNestedContentAtItsAuthoredWidthWithoutSpeculativeDescendantPasses() {
        JsonObject root = node("label", "100%", 16);
        for (int depth = 0; depth < 20; depth++) {
            final JsonObject parent = node("panel", "100% - 2px", "100%c + 1px");
            children(parent, root);
            root = parent;
        }
        final int[] calls = {0};
        final var solver = new NativeUiLayout(_ -> {
            calls[0]++;
            return new NativeUiLayout.Size(0, 16);
        });
        final var box = solver.layout(scene(root).root(), 360, 240, Map.of());
        assertEquals(36, box.bounds().height(), .0001F);
        var leaf = box;
        while (!leaf.children().isEmpty()) {
            leaf = leaf.children().getFirst();
        }
        assertEquals(320, leaf.bounds().width());
        assertTrue(calls[0] < 100, "Each ancestor should pass its resolved width to descendants");
    }

    @Test
    void looseMaximumConstraintsRetainBoundedGeometryAndRejectNonFiniteValues() {
        final JsonObject root = node("panel", 200, 100);
        final JsonObject child = node("panel", "100% + 3px", "100% + 6px");
        children(root, child);
        final var expected = layout(scene(root), 640, 360).children().getFirst().bounds();
        for (final Object maximum : new Object[]{100000, "100000px", "100000% + 1px"}) {
            child.add("max_size", pair(maximum, maximum));
            assertEquals(expected, layout(scene(root), 640, 360).children().getFirst().bounds());
        }
        child.add("max_size", pair(Double.POSITIVE_INFINITY, 100000));
        assertThrows(IllegalArgumentException.class, () -> layout(scene(root), 640, 360));
        child.add("max_size", pair(100000, 100000));
        child.add("size", pair(100000, 20));
        assertEquals(100000, layout(scene(root), 640, 360).children().getFirst().bounds().width());
    }

    @Test
    void clampsOffsetPositionsToTheNativeRangeInsteadOfRejectingTheScreen() {
        final JsonObject root = node("panel", 200, 100);
        final JsonObject child = node("panel", 20, 20);
        child.addProperty("anchor_from", "center");
        child.addProperty("anchor_to", "center");
        child.add("offset", pair(32700, -100000));
        children(root, child);
        assertEquals(new NativeUiLayout.Rect(32767, -32768, 20, 20), layout(scene(root), 640, 360).children().getFirst().bounds());
        child.add("offset", pair(20000, "-50%"));
        assertEquals(new NativeUiLayout.Rect(20090, -10, 20, 20), layout(scene(root), 640, 360).children().getFirst().bounds());
    }

    @Test
    void leavesCyclicContentSizesUnsolvedWithoutRejectingTheScreen() {
        // Four 100% children of a 100%c panel grew past the old layout limit before the solver gave up on the cycle.
        final JsonObject root = node("panel", 300, 200);
        final JsonObject row = node("stack_panel", "100%c", 40);
        row.addProperty("orientation", "horizontal");
        final JsonObject cyclic = node("panel", "100%c", 20);
        final JsonObject nested = node("panel", "100% + 10px", 10);
        children(nested, node("panel", "100%", 5));
        children(cyclic, nested, node("panel", "100%", 10), node("panel", "100%", 10), node("panel", "100%", 10));
        children(row, cyclic, node("panel", 30, 20));
        children(root, row, node("panel", 50, 50));

        final var box = layout(scene(root), 640, 360);
        final var stack = box.children().getFirst();
        final var unsolved = stack.children().getFirst();
        assertEquals(0, unsolved.bounds().width());
        assertEquals(20, unsolved.bounds().height());
        for (final var child : unsolved.children()) {
            assertEquals(0, child.bounds().width());
        }
        assertEquals(0, unsolved.children().getFirst().children().getFirst().bounds().width());
        // A content size that depends on an unsolved child stays unsolved, while its solved children keep their size.
        assertEquals(0, stack.bounds().width());
        assertEquals(new NativeUiLayout.Rect(0, 0, 30, 20), stack.children().get(1).bounds());
        assertEquals(50, box.children().get(1).bounds().width());
    }

    @Test
    void clampsLargeSumsToTheNativeRangeUnlessAnAuthoredMaximumAllowsMore() {
        final JsonObject root = node("stack_panel", 100, "100%c");
        final JsonObject wide = node("panel", 50000, 20000);
        children(root, wide, node("panel", 100, 20000));
        final var box = layout(scene(root), 640, 360);
        assertEquals(32767, box.bounds().height());
        assertEquals(32767, box.children().getFirst().bounds().width());
        wide.add("max_size", pair(40000, 0));
        assertEquals(40000, layout(scene(root), 640, 360).children().getFirst().bounds().width());
    }

    @Test
    void keepsNegativeSizesForPlacementAndDependentsButShowsNothing() {
        final JsonObject root = node("panel", 150, 100);
        final JsonObject child = node("panel", "100% - 200px", 20);
        child.addProperty("anchor_from", "center");
        child.addProperty("anchor_to", "center");
        final JsonObject nested = node("panel", "50%", "100%");
        children(child, nested);
        children(root, child);

        final var box = layout(scene(root), 640, 360).children().getFirst();
        assertEquals(new NativeUiLayout.Rect(100, 40, -50, 20), box.bounds());
        assertEquals(-25, box.children().getFirst().bounds().width());
        assertEquals(0, box.visibleBounds().width());
        assertFalse(box.visibleBounds().contains(90, 50));
        child.add("min_size", pair(10, 0));
        assertEquals(new NativeUiLayout.Rect(70, 40, 10, 20), layout(scene(root), 640, 360).children().getFirst().bounds());
    }

    @Test
    void appliesTheMinimumAboveTheMaximumOnlyWhenTheSizeFitsTheMaximum() {
        final JsonObject root = node("panel", 200, 100);
        final JsonObject child = node("panel", 20, 20);
        child.add("min_size", pair(60, 0));
        child.add("max_size", pair(40, 0));
        children(root, child);
        assertEquals(60, layout(scene(root), 640, 360).children().getFirst().bounds().width());
        child.add("size", pair(50, 20));
        assertEquals(40, layout(scene(root), 640, 360).children().getFirst().bounds().width());
    }

    @Test
    void maximumSiblingSizeSkipsSiblingsThatAlsoUseIt() {
        final JsonObject root = node("panel", 200, 100);
        children(root, node("panel", 50, 10), node("panel", "100%sm + 10px", 10), node("panel", "100%sm + 10px", 10));
        final var children = layout(scene(root), 640, 360).children();
        assertEquals(60, children.get(1).bounds().width());
        assertEquals(60, children.get(2).bounds().width());
    }

    @Test
    void maximumSiblingSizeAfterAnotherTermDependsOnItselfAndStaysUnsolved() {
        final JsonObject root = node("panel", 200, 100);
        final JsonObject trailing = node("panel", "10px + 100%sm", 10);
        children(root, node("panel", 50, 10), trailing, node("panel", "100%sm", 10));
        var children = layout(scene(root), 640, 360).children();
        assertEquals(0, children.get(1).bounds().width());
        assertEquals(0, children.get(2).bounds().width());
        trailing.add("size", pair("100%sm + 10px", 10));
        children = layout(scene(root), 640, 360).children();
        assertEquals(60, children.get(1).bounds().width());
        assertEquals(50, children.get(2).bounds().width());
    }

    @Test
    void inheritsTheLargestSiblingSizeAndResizesDependentsAfterTheSolve() {
        final JsonObject root = node("stack_panel", "100%c", "100%cm");
        root.addProperty("orientation", "horizontal");
        final JsonObject tall = node("panel", 20, "100%c");
        children(tall, node("panel", 5, 40));
        final JsonObject inheriting = node("panel", 25, 10);
        inheriting.addProperty("inherit_max_sibling_width", true);
        inheriting.addProperty("inherit_max_sibling_height", true);
        children(inheriting, node("panel", "100%", "100%"));
        children(root, node("panel", 30, 10), tall, inheriting);

        final var box = layout(scene(root), 640, 360);
        final var inherited = box.children().get(2);
        assertEquals(new NativeUiLayout.Rect(50, 0, 30, 40), inherited.bounds());
        assertEquals(30, inherited.children().getFirst().bounds().width(), .0001F);
        assertEquals(40, inherited.children().getFirst().bounds().height());
        assertEquals(new NativeUiLayout.Rect(0, 0, 80, 40), box.bounds());
        assertEquals(10, box.children().getFirst().bounds().height());
    }

    @Test
    void excludesIgnoredBranchesFromStackRemaindersAndSiblingMetrics() {
        final JsonObject ignored = node("panel", 400, 90);
        ignored.addProperty("ignored", true);
        children(ignored, node("label", 800, 100));
        final JsonObject filling = node("panel", "fill", 20);
        final JsonObject sibling = node("panel", "100%sm", 20);
        final JsonObject fixed = node("panel", 40, 20);
        final JsonObject root = node("stack_panel", 200, 20);
        root.addProperty("orientation", "horizontal");
        children(root, ignored, filling, fixed);
        final var scene = scene(root);
        final var box = layout(scene, 200, 20);
        assertEquals(0, box.children().getFirst().bounds().width());
        assertEquals(0, box.children().getFirst().children().getFirst().bounds().height());
        assertEquals(160, box.children().get(1).bounds().width());
        assertEquals(0, box.children().get(1).bounds().x());
        assertEquals(160, box.children().get(2).bounds().x());

        children(root, ignored, sibling, fixed);
        assertEquals(40, layout(scene(root), 200, 20).children().get(1).bounds().width());
        ignored.addProperty("ignored", false);
        assertEquals(400, layout(scene(root), 200, 20).children().get(1).bounds().width());
    }

    @Test
    void retainsSiblingExtentWhenFillingTheOtherStackAxis() {
        for (final boolean vertical : new boolean[]{false, true}) {
            final JsonObject root = node("stack_panel", 200, 160);
            root.addProperty("orientation", vertical ? "vertical" : "horizontal");
            final JsonObject fixed = node("panel", vertical ? 70 : 80, vertical ? 60 : 90);
            final JsonObject filling = node("panel", vertical ? "100%sm" : "fill", vertical ? "fill" : "100%sm");
            final JsonObject button = node("button", "100%", "100%");
            button.addProperty("action", 2);
            children(filling, button);
            children(root, fixed, filling);

            final var box = layout(scene(root), 200, 160).children().get(1);
            assertEquals(vertical ? 70 : 120, box.bounds().width());
            assertEquals(vertical ? 100 : 90, box.bounds().height());
            assertEquals(vertical ? 0 : 80, box.bounds().x());
            assertEquals(vertical ? 60 : 0, box.bounds().y());
            assertEquals(box.bounds(), box.children().getFirst().visibleBounds());
        }
    }

    @Test
    void placesStackChildrenWithoutAnchorsUnlessExplicitlyEnabled() {
        for (final boolean vertical : new boolean[] {false, true}) {
            for (final boolean anchored : new boolean[] {false, true}) {
                final JsonObject stack = node("stack_panel", vertical ? 100 : 372, vertical ? 372 : 100);
                stack.addProperty("orientation", vertical ? "vertical" : "horizontal");
                stack.addProperty("use_child_anchors", anchored);
                final JsonObject first = node("panel", 186, 186);
                first.remove("anchor_from");
                first.remove("anchor_to");
                first.add("offset", pair(7, 11));
                final JsonObject second = first.deepCopy();
                children(stack, first, second);
                final var boxes = layout(scene(stack), 400, 400).children();
                final float cross = anchored ? -43 : 0;
                assertEquals(new NativeUiLayout.Rect(vertical ? cross : 0, vertical ? 0 : cross, 186, 186),
                    boxes.getFirst().bounds());
                assertEquals(new NativeUiLayout.Rect(vertical ? cross : 186, vertical ? 186 : cross, 186, 186),
                    boxes.get(1).bounds());
            }
        }
    }

    @Test
    void appliesStackAnchorsUsingTheChildExtentAlongTheStackAxis() {
        final JsonObject stack = node("stack_panel", 372, 100);
        stack.addProperty("orientation", "horizontal");
        stack.addProperty("use_child_anchors", true);
        final JsonObject first = node("panel", 186, 186);
        first.addProperty("anchor_from", "bottom_right");
        first.addProperty("anchor_to", "bottom_right");
        final JsonObject second = node("panel", 186, 186);
        second.addProperty("anchor_to", "top_right");
        children(stack, first, second);
        final var boxes = layout(scene(stack), 400, 400).children();
        assertEquals(new NativeUiLayout.Rect(0, -86, 186, 186), boxes.getFirst().bounds());
        assertEquals(new NativeUiLayout.Rect(0, 0, 186, 186), boxes.get(1).bounds());
    }

    @Test
    void buttonsSizeTheirChildrenFromOneStateControl() {
        // BonfireMC's close button is "100%c" around 17x17 default, hover and pressed panels; native shows one state.
        final JsonObject header = node("panel", 200, 21);
        final JsonObject close = node("button", "100%c", "100%c");
        close.addProperty("default_control", "default");
        close.addProperty("hover_control", "hover");
        close.addProperty("pressed_control", "pressed");
        close.addProperty("anchor_from", "top_right");
        close.addProperty("anchor_to", "top_right");
        for (final String state : new String[]{"default", "hover", "pressed"}) {
            final JsonObject panel = node("panel", 17, 17);
            panel.addProperty("name", state);
            children(close, panel);
        }
        children(header, close);
        final var button = layout(scene(header), 400, 400).children().getFirst().bounds();
        assertEquals(17, button.width());
        assertEquals(17, button.height());
        assertEquals(layout(scene(header), 400, 400).bounds().x() + 183, button.x());
        assertEquals(new NativeUiColor(1, 1, 0, 1).argb(1),
            NativeUiRenderer.color(scene(labelWithColor("yellow")).root(), 1));
    }

    private static JsonObject labelWithColor(final String color) {
        final JsonObject label = node("label", 40, 10);
        label.addProperty("color", color);
        return label;
    }

    @Test
    void unrecognizedAnchorNamesKeepTheDefaultCenteredPlacement() {
        // Mystrick Games' scoreboard anchors its rows "middle_left"; native centers them like an unanchored panel.
        final JsonObject owner = node("image", 100, 60);
        final JsonObject rows = node("panel", 40, 20);
        rows.addProperty("anchor_from", "middle_left");
        rows.addProperty("anchor_to", "middle_left");
        children(owner, rows);
        final var box = layout(scene(owner), 400, 400);
        final var bounds = box.children().getFirst().bounds();
        assertEquals(box.bounds().x() + 30, bounds.x());
        assertEquals(box.bounds().y() + 20, bounds.y());
    }

    @Test
    void retainsAnchorsAndOffsetsInsidePanelChildrenOfStacks() {
        final JsonObject stack = node("stack_panel", 372, 100);
        stack.addProperty("orientation", "horizontal");
        final JsonObject owner = node("panel", 186, 100);
        final JsonObject child = node("panel", 40, 20);
        child.addProperty("anchor_from", "center");
        child.addProperty("anchor_to", "center");
        child.add("offset", pair(7, 11));
        children(owner, child);
        children(stack, owner);
        final var box = layout(scene(stack), 400, 400).children().getFirst().children().getFirst();
        assertEquals(new NativeUiLayout.Rect(80, 51, 40, 20), box.bounds());
    }

    @Test
    void inheritsImageOwnerExtentWithoutUsingSkinPixelDimensions() {
        final JsonObject owner = node("panel", 209, 10);
        final JsonObject absent = node("image", "default", "default");
        absent.remove("size");
        final JsonObject defaults = node("image", "default", "default");
        final JsonObject percentages = node("image", "100%", "100%");
        final JsonObject explicit = node("image", 10, 16);
        final JsonObject minimum = node("image", "default", "default");
        minimum.add("min_size", pair(300, 20));
        final JsonObject maximum = node("image", "default", "default");
        maximum.add("max_size", pair(100, 5));
        final JsonObject hidden = node("image", "default", "default");
        hidden.addProperty("visible", false);
        children(owner, absent, defaults, percentages, explicit, minimum, maximum, hidden);
        for (final int pixels : new int[] {3, 6}) {
            final var boxes = new NativeUiLayout(_ -> new NativeUiLayout.Size(pixels, pixels))
                .layout(scene(owner).root(), 400, 200, Map.of()).children();
            for (int index = 0; index < 3; index++) {
                assertEquals(0, boxes.get(index).bounds().x());
                assertEquals(0, boxes.get(index).bounds().y());
                assertEquals(209, boxes.get(index).bounds().width(), .001F);
                assertEquals(10, boxes.get(index).bounds().height(), .001F);
            }
            assertEquals(new NativeUiLayout.Rect(0, 0, 10, 16), boxes.get(3).bounds());
            assertEquals(new NativeUiLayout.Rect(0, 0, 300, 20), boxes.get(4).bounds());
            assertEquals(new NativeUiLayout.Rect(0, 0, 100, 5), boxes.get(5).bounds());
            assertEquals(0, boxes.get(6).bounds().width());
            assertEquals(0, boxes.get(6).bounds().height());
        }
    }

    @Test
    void scalesOnlyDefaultImageAxesWhenRatioSizingIsExplicitlyEnabled() {
        final JsonObject owner = node("panel", 209, 10);
        final JsonObject both = node("image", "default", "default");
        final JsonObject width = node("image", "default", 10);
        final JsonObject height = node("image", 20, "default");
        final JsonObject explicit = node("image", 20, 10);
        for (final JsonObject image : new JsonObject[] {both, width, height, explicit}) {
            image.addProperty("default_size_scales_to_ratio", true);
        }
        children(owner, both, width, height, explicit);
        final var boxes = new NativeUiLayout(_ -> new NativeUiLayout.Size(64, 32))
            .layout(scene(owner).root(), 400, 200, Map.of()).children();
        assertEquals(new NativeUiLayout.Rect(0, 0, 64, 32), boxes.getFirst().bounds());
        for (int index = 1; index < boxes.size(); index++) {
            assertEquals(new NativeUiLayout.Rect(0, 0, 20, 10), boxes.get(index).bounds());
        }
    }

    @Test
    void inheritsDefaultStackCrossAxisAndSumsOnlyComputedMainAxisMetrics() {
        for (final boolean vertical : new boolean[] {false, true}) {
            final JsonObject parent = node("panel", 300, 300);
            final JsonObject stack = node("stack_panel", "default", "default");
            stack.addProperty("orientation", vertical ? "vertical" : "horizontal");
            final JsonObject[] entries = new JsonObject[19];
            for (int i = 0; i < entries.length; i++) {
                entries[i] = node("panel", 20, 12);
                entries[i].addProperty("visible", i == 1 || i == 7 || i == 18);
            }
            children(stack, entries);
            children(parent, stack);
            final var box = layout(scene(parent), 300, 300).children().getFirst();
            assertEquals(vertical ? 300 : 60, box.bounds().width());
            assertEquals(vertical ? 36 : 300, box.bounds().height());
            assertEquals(19, box.children().size());
            assertEquals(0, box.children().getFirst().bounds().width());
        }
    }

    @Test
    void resetsComputedMetricsOnVisibilityChangesAndKeepsDisabledControlsMeasured() {
        final JsonObject root = node("stack_panel", 100, "100%c");
        final JsonObject changing = node("panel", 100, 120);
        changing.addProperty("visible", false);
        final JsonObject response = node("button", 100, 20);
        response.addProperty("action", 3);
        children(changing, response);
        children(root, changing, node("panel", 100, 35));
        final var scene = scene(root);
        final var control = scene.root().children().getFirst();
        final var layout = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0));
        for (final boolean visible : new boolean[] {false, true, false, true}) {
            control.properties().addProperty("visible", visible);
            control.properties().addProperty("enabled", false);
            final var box = layout.layout(scene.root(), 100, 200, Map.of());
            assertEquals(visible ? 155 : 35, box.bounds().height());
            assertEquals(visible ? 120 : 0, box.children().getFirst().bounds().height());
            assertEquals(visible ? 20 : 0, box.children().getFirst().children().getFirst().bounds().height());
            assertEquals(visible ? 120 : 0, box.children().get(1).bounds().y());
            assertEquals(120, NativeUiLayout.vector(control, "size", 1, -1));
            assertEquals(3, box.children().getFirst().children().getFirst().node().action());
        }
    }

    @Test
    void keepsInactiveCollectionRowsWithoutStarvingHeaderFillOrContentSizedResponses() {
        final JsonObject header = node("stack_panel", 320, 20);
        header.addProperty("orientation", "horizontal");
        final JsonObject title = node("panel", "fill", 20);
        final JsonObject factory = node("stack_panel", "default", "default");
        factory.addProperty("orientation", "horizontal");
        final JsonObject[] controls = new JsonObject[5];
        for (int i = 0; i < controls.length; i++) {
            controls[i] = node("button", 20, 12);
            controls[i].addProperty("action", i);
            controls[i].addProperty("visible", i == 1 || i == 3);
        }
        children(factory, controls);
        children(header, title, factory, node("panel", 20, 12));
        final var headerBox = layout(scene(header), 320, 200);
        assertEquals(260, headerBox.children().getFirst().bounds().width());
        assertEquals(40, headerBox.children().get(1).bounds().width());
        assertEquals(5, headerBox.children().get(1).children().size());
        assertEquals(3, headerBox.children().get(1).children().get(3).node().action());

        final JsonObject rows = node("stack_panel", 100, "100%c");
        final JsonObject inactive = node("panel", 100, "100%cm");
        final JsonObject template = node("button", 100, 36);
        template.addProperty("visible", false);
        template.addProperty("action", 1);
        children(inactive, template);
        final JsonObject active = node("panel", 100, "100%cm");
        final JsonObject category = node("button", 100, 18);
        category.addProperty("action", 4);
        children(active, category);
        children(rows, inactive, active);
        final var rowsBox = layout(scene(rows), 100, 200);
        assertEquals(18, rowsBox.bounds().height());
        assertEquals(2, rowsBox.children().size());
        assertEquals(0, rowsBox.children().getFirst().bounds().height());
        final var categoryBox = rowsBox.children().get(1).children().getFirst();
        assertEquals(0, categoryBox.bounds().y());
        assertEquals(18, categoryBox.visibleBounds().height());
        assertEquals(4, categoryBox.node().action());
    }

    @Test
    void keepsAuthoredHiddenDimensionsAndCollectionIndicesWithoutComputingTheirStackMetrics() {
        for (final boolean vertical : new boolean[] {true, false}) {
            final JsonObject root = node("stack_panel", 160, 160);
            root.addProperty("orientation", vertical ? "vertical" : "horizontal");
            final JsonObject hidden = node("panel", 120, 120);
            hidden.addProperty("visible", false);
            hidden.add("offset", pair(true, false));
            final JsonObject filling = node("button", vertical ? 35 : "fill", vertical ? "fill" : 35);
            filling.addProperty("action", 4);
            children(root, hidden, filling);
            final var box = layout(scene(root), 160, 160);
            assertEquals(0, box.children().get(0).bounds().width());
            assertEquals(0, box.children().get(0).bounds().height());
            assertEquals(120, NativeUiLayout.vector(box.children().get(0).node(), "size", 0, -1));
            assertEquals(120, NativeUiLayout.vector(box.children().get(0).node(), "size", 1, -1));
            assertEquals(0, vertical ? box.children().get(1).bounds().y() : box.children().get(1).bounds().x());
            assertEquals(160, vertical ? box.children().get(1).bounds().height() : box.children().get(1).bounds().width());
            assertEquals(4, box.children().get(1).node().action());
        }
    }

    @Test
    void mapsDifferentParentAndChildAnchorsWithoutReversingThem() {
        final JsonObject root = node("panel", 320, 200);
        final JsonObject child = node("panel", 40, 20);
        child.addProperty("anchor_from", "bottom_right");
        child.addProperty("anchor_to", "top_left");
        children(root, child);
        assertEquals(new NativeUiLayout.Rect(320, 200, 40, 20), layout(scene(root), 320, 200).children().getFirst().bounds());
    }

    @Test
    void measuresWrappedDefaultHeightWithinResolvedWidthButRetainsAuthoredHeight() {
        final JsonObject root = node("stack_panel", 100, "100%c");
        final JsonObject wrapping = node("label", 100, "default");
        wrapping.add("max_size", pair(30, 0));
        final JsonObject fixed = node("label", 30, 12);
        children(root, wrapping, fixed);
        final var metrics = new NativeUiLayout.Metrics() {
            @Override
            public NativeUiLayout.Size intrinsic(final NativeUiScene.Node node) {
                return new NativeUiLayout.Size(90, 9);
            }

            @Override
            public NativeUiLayout.Size constrained(final NativeUiScene.Node node, final float width) {
                return new NativeUiLayout.Size(width, Math.ceilDiv(90, Math.max(1, (int) width)) * 9);
            }
        };
        final var box = new NativeUiLayout(metrics).layout(scene(root).root(), 100, 200, new IdentityHashMap<>());
        assertEquals(30, box.children().get(0).bounds().width());
        assertEquals(27, box.children().get(0).bounds().height());
        assertEquals(12, box.children().get(1).bounds().height());
        assertEquals(39, box.bounds().height());
    }

    @Test
    void resolvesAnchorsOffsetsAndOriginalResponseIndices() {
        final JsonObject root = node("screen", 320, 200);
        final JsonObject button = node("button", 100, 40);
        button.addProperty("anchor_from", "right_middle");
        button.addProperty("anchor_to", "right_middle");
        button.add("offset", pair(-12, 6));
        button.addProperty("action", 3);
        children(root, button);
        final var box = layout(scene(root), 320, 200).children().getFirst();
        assertEquals(new NativeUiLayout.Rect(208, 86, 100, 40), box.bounds());
        assertEquals(3, box.node().action());
    }

    @Test
    void sizesStacksFromMaximumChildWidthAndSummedHeights() {
        final JsonObject root = node("stack_panel", "100%cm + 10px", "100%c + 8px");
        children(root, node("panel", 40, 18), node("panel", 60, 25));
        final var box = layout(scene(root), 320, 200);
        assertEquals(70, box.bounds().width());
        assertEquals(51, box.bounds().height());
        assertEquals(box.bounds().y() + 18, box.children().get(1).bounds().y());
        assertEquals(60, box.content().width());
        assertEquals(43, box.content().height());
    }

    @Test
    void retainsExactFractionalGridCapacityWithoutFittingLargerCells() {
        for (final boolean vertical : new boolean[]{false, true}) {
            final JsonObject root = node("grid", vertical ? 100 : 421.99F, vertical ? 421.99F : 100);
            root.addProperty("grid_item_template", "shared.cell");
            root.addProperty("grid_rescaling_type", vertical ? "vertical" : "horizontal");
            root.addProperty("grid_fill_direction", vertical ? "vertical" : "horizontal");
            final JsonObject[] cells = new JsonObject[5];
            for (int i = 0; i < cells.length; i++) {
                cells[i] = node("button", vertical ? 20 : "25%", vertical ? "25%" : 20);
            }
            children(root, cells);
            var box = layout(scene(root), 500, 500);
            final var fourth = box.children().get(3).bounds();
            assertEquals(vertical ? box.bounds().x() : box.bounds().y(), vertical ? fourth.x() : fourth.y(), .0001F);
            final var fifth = box.children().get(4).bounds();
            assertTrue(vertical ? fifth.x() > fourth.x() : fifth.y() > fourth.y());

            for (final JsonObject cell : cells) {
                cell.add("size", pair(vertical ? 20 : "25% + 0.01px", vertical ? "25% + 0.01px" : 20));
            }
            box = layout(scene(root), 500, 500);
            final var largerFourth = box.children().get(3).bounds();
            assertTrue(vertical ? largerFourth.x() > box.bounds().x() : largerFourth.y() > box.bounds().y());
        }
    }

    @Test
    void retainsGridRowsAndSparseFormButtonIndices() {
        final JsonObject root = node("grid", 180, "100%c");
        root.addProperty("grid_item_template", "shared.cell");
        root.add("grid_dimensions", pair(3, 1));
        final JsonObject[] cells = new JsonObject[5];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = node("button", 60, 40);
            cells[i].addProperty("action", i * 2);
        }
        children(root, cells);
        final var box = layout(scene(root), 320, 200);
        assertEquals(80, box.bounds().height());
        assertEquals(box.bounds().x(), box.children().get(3).bounds().x());
        assertEquals(box.bounds().y() + 40, box.children().get(3).bounds().y());
        assertEquals(8, box.children().get(4).node().action());
    }

    @Test
    void inheritsDefaultCellDimensionsWithoutChangingCollectionPercentages() {
        final JsonObject root = node("grid", 160, 65);
        root.addProperty("grid_item_template", "shared.cell");
        root.add("grid_dimensions", pair(5, 1));
        final JsonObject[] cells = new JsonObject[5];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = node("panel", "default", "100%");
            children(cells[i], node("button", "default", "default"), node("image", "100% - 1px", "100% - 2px"));
        }
        children(root, cells);
        final var box = layout(scene(root), 640, 360);
        for (int i = 0; i < cells.length; i++) {
            final var cell = box.children().get(i);
            assertEquals(new NativeUiLayout.Rect(box.bounds().x() + i * 32, box.bounds().y(), 32, 65), cell.bounds());
            assertEquals(cell.bounds(), cell.children().getFirst().bounds());
            assertEquals(31, cell.children().get(1).bounds().width());
            assertEquals(63, cell.children().get(1).bounds().height());
        }
    }

    @Test
    void measuresDefaultCollectionHeightAndPercentCellsBeforeParentContentSizing() {
        final JsonObject root = node("stack_panel", 306, "100%c");
        final JsonObject grid = node("grid", "fill", "default");
        grid.addProperty("grid_item_template", "shared.cell");
        grid.add("grid_dimensions", pair(3, 2));
        final JsonObject[] cells = new JsonObject[5];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = node("panel", "33.3333%", 20);
            cells[i].addProperty("name", "cell" + i);
        }
        children(grid, cells);
        children(root, grid);
        final var box = layout(scene(root), 640, 360);
        assertEquals(40, box.bounds().height(), .001F);
        final var collection = box.children().getFirst();
        assertEquals(40, collection.bounds().height(), .001F);
        assertEquals(102, collection.children().getFirst().bounds().width(), .001F);
        assertEquals(collection.bounds().y() + 20, collection.children().get(3).bounds().y(), .001F);
        assertEquals(collection.bounds().x() + 102, collection.children().get(4).bounds().x(), .001F);
    }

    @Test
    void measuresOnlyActualChildrenWithLargeDeclaredGridCapacity() {
        final JsonObject root = node("grid", "100%c", "100%c");
        root.addProperty("grid_item_template", "shared.cell");
        root.add("grid_dimensions", pair(1000000, 1));
        final JsonObject first = node("panel", 20, 18);
        final JsonObject second = node("panel", 30, 24);
        children(root, first, second);
        final var box = layout(scene(root), 320, 200);
        assertEquals(50, box.content().width());
        assertEquals(24, box.content().height());
        assertEquals(2, box.children().size());
        assertEquals(50F / 1000000, box.children().get(1).bounds().x(), .0000001F);
        root.add("grid_dimensions", pair(1, 1000000));
        root.addProperty("grid_fill_direction", "vertical");
        final var vertical = layout(scene(root), 320, 200);
        assertEquals(30, vertical.content().width());
        assertEquals(42, vertical.content().height());
    }

    @Test
    void rejectsMalformedCapacityWithoutChangingOrdinaryGeometryLimits() {
        final JsonObject root = node("grid", 100, 100);
        for (final Object invalid : new Object[] {-1, 1.5, 2147483648L, "1000000"}) {
            root.add("grid_dimensions", pair(invalid, 1));
            assertThrows(IllegalArgumentException.class, () -> layout(scene(root), 320, 200));
        }
        root.add("grid_dimensions", pair(1, 1));
        root.add("offset", pair(1000000, 0));
        assertEquals(32767, layout(scene(root), 320, 200).bounds().x());
        final var props = node("grid", 100, 100);
        final var child = new NativeUiScene.Node("child", "panel", new JsonObject(), List.of(), Integer.MIN_VALUE);
        final var direct = new NativeUiScene.Node("grid", "grid", props,
                Collections.nCopies(8193, child), Integer.MIN_VALUE);
        assertThrows(IllegalArgumentException.class, () -> new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0))
                .layout(direct, 320, 200, Map.of()));
    }

    @Test
    void clipsScrolledChildrenWithoutRenumberingActions() {
        final JsonObject root = node("scroll_view", 120, 70);
        root.add("offset", pair(10, 20));
        final JsonObject stack = node("stack_panel", "100%", "100%c");
        final JsonObject first = node("button", 100, 30);
        first.addProperty("action", 4);
        children(stack, first, node("button", 100, 30), node("button", 100, 30));
        children(root, stack);
        final var scene = scene(root);
        final Map<NativeUiScene.Node, Float> scroll = new IdentityHashMap<>();
        scroll.put(scene.root(), 15F);
        final var box = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(scene.root(), 320, 200, scroll);
        final var clipped = box.children().getFirst().children().getFirst();
        assertEquals(new NativeUiLayout.Rect(10, 20, 100, 15), clipped.visibleBounds());
        assertFalse(clipped.visibleBounds().contains(30, 10));
        assertTrue(clipped.visibleBounds().contains(30, 25));
        assertEquals(4, clipped.node().action());
    }

    @Test
    void allocatesStackRemainderAndSelfAxisSizesWithoutClampingUnboundedMaxima() {
        final JsonObject root = node("stack_panel", 180, 100);
        root.addProperty("orientation", "horizontal");
        final JsonObject fixed = node("panel", 20, "100%");
        final JsonObject flexible = node("panel", "fill", "100%");
        final JsonObject square = node("button", "50%", "100%x");
        square.add("max_size", pair(0, 0));
        square.addProperty("action", 7);
        children(flexible, square);
        children(root, fixed, flexible);
        final var box = layout(scene(root), 320, 200);
        final var remaining = box.children().get(1);
        assertEquals(160, remaining.bounds().width());
        assertEquals(box.bounds().x() + 20, remaining.bounds().x());
        final var response = remaining.children().getFirst();
        assertEquals(80, response.bounds().width());
        assertEquals(80, response.bounds().height());
        assertEquals(7, response.node().action());
    }

    @Test
    void scrollsOnlyNamedContentAndKeepsTheTrackStationary() {
        final JsonObject root = node("scroll_view", 120, 70);
        root.addProperty("scroll_content", "items");
        root.addProperty("scroll_view_port", "viewport");
        final JsonObject viewport = node("panel", 100, 70);
        viewport.addProperty("name", "viewport");
        final JsonObject items = node("stack_panel", 100, "100%c");
        items.addProperty("name", "items");
        children(items, node("button", 100, 30), node("button", 100, 30), node("button", 100, 30));
        children(viewport, items);
        final JsonObject track = node("scroll_track", 10, 70);
        track.add("offset", pair(110, 0));
        children(root, viewport, track);
        final var scene = scene(root);
        final Map<NativeUiScene.Node, Float> scroll = new IdentityHashMap<>();
        scroll.put(scene.root(), 15F);
        final var box = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(scene.root(), 320, 200, scroll);
        assertEquals(0, box.children().get(1).bounds().y());
        assertEquals(-15, box.children().getFirst().children().getFirst().bounds().y());
        assertEquals(70, box.scrollViewport().height());
        assertEquals(90, box.content().height());
    }

    @Test
    void keepsInvisibleSiblingIdentityButResetsItsSubtreeMetricsAndSuppressesItsResponse() {
        final JsonObject root = node("stack_panel", 100, "100%c");
        final JsonObject hidden = node("custom", 100, 40);
        hidden.addProperty("visible", false);
        final JsonObject hiddenAction = node("button", 100, 20);
        hiddenAction.addProperty("action", 3);
        children(hidden, hiddenAction);
        final JsonObject visibleAction = node("button", 100, 20);
        visibleAction.addProperty("action", 7);
        children(root, hidden, visibleAction);
        final var box = layout(scene(root), 320, 200);
        assertEquals(20, box.bounds().height(), .001F);
        assertEquals(0, box.children().getFirst().children().getFirst().bounds().height());
        assertEquals(box.bounds().y(), box.children().get(1).bounds().y(), .001F);
        final var draws = NativeUiPresentation.draws(box, _ -> true);
        assertEquals(List.of(7), draws.stream().filter(draw -> draw.box().node().interactive())
            .map(draw -> draw.box().node().action()).toList());
        assertFalse(draws.stream().anyMatch(draw -> draw.box().node() == box.children().getFirst().node()));
    }

    @Test
    void selectsAuthoredHoverAndLockedVisualTreesWithoutChangingLayout() {
        final JsonObject root = node("panel", 120, 40);
        root.addProperty("alpha", .5);
        root.addProperty("propagate_alpha", true);
        final JsonObject button = node("button", 100, 30);
        button.addProperty("action", 2);
        button.addProperty("alpha", .5);
        button.addProperty("propagate_alpha", true);
        button.addProperty("default_control", "normal");
        button.addProperty("hover_control", "hovered");
        button.addProperty("locked_control", "locked");
        final JsonObject normal = node("image", 100, 30);
        final JsonObject hover = node("image", 100, 30);
        final JsonObject locked = node("image", 100, 30);
        normal.addProperty("name", "normal");
        hover.addProperty("name", "hovered");
        locked.addProperty("name", "locked");
        children(button, normal, hover, locked);
        children(root, button);
        final var box = layout(scene(root), 320, 200);
        final var draws = NativeUiPresentation.draws(box, _ -> true);
        assertEquals(box.children().getFirst().children().get(1), draws.getLast().box());
        assertEquals(.25F, draws.getLast().alpha());
        assertTrue(draws.getLast().enabled());
        root.addProperty("enabled", false);
        final var disabled = layout(scene(root), 320, 200);
        final var lockedDraws = NativeUiPresentation.draws(disabled, _ -> true);
        assertEquals(disabled.children().getFirst().children().get(2), lockedDraws.getLast().box());
        assertTrue(lockedDraws.stream().noneMatch(NativeUiPresentation.Draw::enabled));
        assertEquals(box.bounds(), disabled.bounds());
    }

    @Test
    void keepsToggleStateWhenItsHoverArtIsAbsent() {
        final JsonObject toggle = node("toggle", 40, 20);
        toggle.addProperty("action", 0);
        toggle.addProperty("checked_control", "on");
        toggle.addProperty("unchecked_control", "off");
        final JsonObject checked = node("image", 30, 16);
        final JsonObject unchecked = node("image", 30, 16);
        checked.addProperty("name", "on");
        unchecked.addProperty("name", "off");
        children(toggle, checked, unchecked);
        for (final boolean state : new boolean[] {false, true}) {
            toggle.addProperty("toggle_state", state);
            final var box = layout(scene(toggle), 320, 200);
            for (final boolean hover : new boolean[] {false, true}) {
                final var draws = NativeUiPresentation.draws(box, _ -> hover);
                assertEquals(2, draws.size());
                assertEquals(box.children().get(state ? 0 : 1), draws.getLast().box());
            }
        }
    }

    @Test
    void selectsIndependentSliderTrackAndProgressStates() {
        final JsonObject slider = node("slider", 100, 20);
        slider.addProperty("action", 0);
        slider.addProperty("background_control", "background");
        slider.addProperty("background_hover_control", "background_hover");
        slider.addProperty("progress_control", "progress");
        slider.addProperty("progress_hover_control", "progress_hover");
        final JsonObject[] branches = new JsonObject[4];
        for (int index = 0; index < branches.length; index++) {
            branches[index] = node("image", 100, 20);
        }
        branches[0].addProperty("name", "background");
        branches[1].addProperty("name", "background_hover");
        branches[2].addProperty("name", "progress");
        branches[3].addProperty("name", "progress_hover");
        children(slider, branches);
        final var box = layout(scene(slider), 320, 200);
        final var normal = NativeUiPresentation.draws(box, _ -> false);
        final var hover = NativeUiPresentation.draws(box, _ -> true);
        assertEquals(List.of(box, box.children().get(0), box.children().get(2)), normal.stream().map(NativeUiPresentation.Draw::box).toList());
        assertEquals(List.of(box, box.children().get(1), box.children().get(3)), hover.stream().map(NativeUiPresentation.Draw::box).toList());
    }

    @Test
    void rescalesAuthoredGridCellWidthsAndRetainsInvisibleCellsAndIndices() {
        final JsonObject root = node("grid", 200, "100%c");
        root.addProperty("grid_item_template", "shared.cell");
        root.addProperty("grid_rescaling_type", "horizontal");
        final JsonObject[] cells = new JsonObject[6];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = node("button", "25% - 1px", "100%x");
            cells[i].addProperty("action", i);
        }
        cells[1].addProperty("visible", false);
        children(root, cells);
        final var box = layout(scene(root), 320, 200);
        assertEquals(98, box.bounds().height(), .001F);
        assertEquals(box.bounds().x() + 100, box.children().get(2).bounds().x(), .001F);
        assertEquals(box.bounds().y() + 49, box.children().get(4).bounds().y(), .001F);
        assertEquals(49, box.children().get(4).bounds().width(), .001F);
        final var actions = NativeUiPresentation.draws(box, _ -> false).stream()
            .filter(draw -> draw.box().node().interactive()).map(draw -> draw.box().node().action()).toList();
        assertEquals(List.of(0, 2, 3, 4, 5), actions);
    }

    @Test
    void rescalesVerticalGridAndFillsColumnsBeforeRows() {
        final JsonObject root = node("grid", 120, 100);
        root.addProperty("grid_item_template", "shared.cell");
        root.addProperty("grid_rescaling_type", "vertical");
        root.addProperty("grid_fill_direction", "vertical");
        children(root, node("panel", 40, 30), node("panel", 40, 30), node("panel", 40, 30), node("panel", 40, 30));
        final var box = layout(scene(root), 320, 200);
        assertEquals(box.bounds().x(), box.children().get(2).bounds().x());
        assertEquals(box.bounds().x() + 60, box.children().get(3).bounds().x());
        assertEquals(box.children().getFirst().bounds().y(), box.children().get(3).bounds().y());
        assertEquals(box.bounds().y() + 200F / 3, box.children().get(2).bounds().y(), .001F);
    }

    @Test
    void sizesEmptyContentRelativePanelsWithoutFeedingParentHeightBackIntoTheStack() {
        final JsonObject root = node("stack_panel", 120, "100%c");
        final JsonObject empty = node("panel", "100%", "100%cm + 4px");
        empty.addProperty("visible", false);
        final JsonObject fixed = node("button", 100, 20);
        fixed.addProperty("action", 2);
        children(root, empty, fixed);
        final var box = layout(scene(root), 320, 200);
        assertEquals(20, box.bounds().height(), .001F);
        assertEquals(0, box.children().getFirst().bounds().height(), .001F);
        assertEquals(box.bounds().y(), box.children().get(1).bounds().y(), .001F);
    }

    @Test
    void clampsThumbDraggingAndRecomputesProportionsOnViewportResize() {
        final JsonObject root = node("scroll_view", 120, "100%");
        root.addProperty("scroll_content", "items");
        root.addProperty("scroll_view_port", "viewport");
        root.addProperty("scrollbar_track", "track");
        root.addProperty("scrollbar_box", "thumb");
        root.addProperty("clips_children", true);
        final JsonObject viewport = node("panel", 110, "100%");
        viewport.addProperty("name", "viewport");
        final JsonObject items = node("panel", 110, 300);
        items.addProperty("name", "items");
        children(viewport, items);
        final JsonObject track = node("scroll_track", 10, "100%");
        track.addProperty("name", "track");
        track.add("offset", pair(110, 0));
        final JsonObject thumb = node("scrollbar_box", 10, "100%");
        thumb.addProperty("name", "thumb");
        thumb.addProperty("draggable", "vertical");
        thumb.add("min_size", pair(0, 12));
        final JsonObject image = node("image", "100%", "100%");
        children(thumb, image);
        children(track, thumb);
        children(root, viewport, track);
        final var scene = scene(root);
        final Map<NativeUiScene.Node, Float> scroll = new IdentityHashMap<>();
        scroll.put(scene.root(), 100F);
        final var solver = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0));
        final var box = solver.layout(scene.root(), 320, 100, scroll);
        final var model = NativeUiScroll.model(box, 100);
        assertEquals(200, model.maximum());
        assertEquals(100F / 3, model.thumb().height(), .001F);
        assertEquals(100F / 3, model.thumb().y(), .001F);
        assertEquals(100, model.offsetAt(model.start() + 5, 5), .001F);
        assertEquals(200, model.offsetAt(1000, 5));
        assertEquals(0, model.offsetAt(-100, 5));
        assertTrue(model.containsThumb(115, model.start() + 5));
        assertFalse(model.containsTrack(121, model.start() + 5));
        assertEquals(model.thumb(), model.originalThumb().bounds());
        assertEquals(model.thumb().height(), model.originalThumb().children().getFirst().bounds().height(), .001F);
        final var pointer = new NativeUiCursorPlacement(12, 15, true);
        final var reference = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0));
        for (final float offset : new float[]{111.25F, 197.5F, 0F, 200F}) {
            assertTrue(solver.scrollTo(scene.root(), offset));
            final var expected = reference.layout(scene.root(), 320, 100, Map.of(scene.root(), offset));
            final var actual = solver.reposition(pointer);
            assertEquals(expected.children().getFirst(), actual.children().getFirst());
            assertEquals(NativeUiScroll.model(expected, offset).originalThumb().bounds().y(),
                NativeUiScroll.model(actual, offset).originalThumb().bounds().y(), .001F);
        }
        assertEquals(100F, scroll.get(scene.root()));
        scroll.put(scene.root(), 200F);
        final var resized = solver.layout(scene.root(), 320, 150, scroll);
        final var resizedModel = NativeUiScroll.model(resized, 200);
        assertEquals(150, resizedModel.maximum());
        assertEquals(150, resizedModel.offset());
        assertEquals(75, resizedModel.thumb().height());
        assertEquals(75, resizedModel.thumb().y());
        assertTrue(solver.scrollTo(scene.root(), 50F));
        assertEquals(reference.layout(scene.root(), 320, 150, Map.of(scene.root(), 50F)), solver.reposition(pointer));
    }

    @Test
    void scrollsHorizontalContentAndPreservesAuthoredThumbCrossAxisSize() {
        final JsonObject root = node("scroll_view", 100, 40);
        root.addProperty("scroll_content", "items");
        root.addProperty("scroll_view_port", "viewport");
        root.addProperty("scrollbar_track", "track");
        root.addProperty("scrollbar_box", "thumb");
        final JsonObject viewport = node("panel", 100, 30);
        viewport.addProperty("name", "viewport");
        final JsonObject items = node("panel", 250, 30);
        items.addProperty("name", "items");
        children(viewport, items);
        final JsonObject track = node("scroll_track", 100, 10);
        track.addProperty("name", "track");
        track.add("offset", pair(0, 30));
        final JsonObject thumb = node("scrollbar_box", "100%", 6);
        thumb.addProperty("name", "thumb");
        thumb.addProperty("draggable", "horizontal");
        children(track, thumb);
        children(root, viewport, track);
        final var scene = scene(root);
        final Map<NativeUiScene.Node, Float> scroll = new IdentityHashMap<>();
        scroll.put(scene.root(), 75F);
        final var box = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(scene.root(), 320, 200, scroll);
        final var model = NativeUiScroll.model(box, 75);
        assertTrue(model.horizontal());
        assertEquals(150, model.maximum());
        assertEquals(40, model.thumb().width());
        assertEquals(6, model.thumb().height());
        assertEquals(30, model.thumb().x());
        assertEquals(-75, box.children().getFirst().children().getFirst().bounds().x());
        assertEquals(75, model.offsetAt(32, 2), .001F);
    }

    @Test
    void replacesZeroAuthoredAlphaWithRevealTrackAndMultipliesParentOpacity() {
        final JsonObject root = node("panel", 120, 40);
        root.addProperty("alpha", .5);
        root.addProperty("propagate_alpha", true);
        final JsonObject button = node("button", 100, 30);
        button.addProperty("alpha", 0);
        button.addProperty("action", 2);
        final JsonObject track = new JsonObject();
        track.addProperty("anim_type", "alpha");
        track.addProperty("from", 0);
        track.addProperty("to", 1);
        track.addProperty("duration", .16);
        track.addProperty("easing", "out_quad");
        final JsonArray tracks = new JsonArray();
        tracks.add(track);
        AnimationPrograms.attach(button, tracks, false);
        children(root, button);
        final var box = layout(scene(root), 320, 200);
        final var timeline = new NativeUiAnimations();
        final var initial = NativeUiPresentation.draws(box, _ -> false, node -> timeline.opacity(node, 1_000_000_000L));
        assertEquals(0, initial.getLast().alpha());
        assertEquals(.5F, initial.getLast().potential());
        assertEquals(2, initial.getLast().box().node().action());
        final var middle = NativeUiPresentation.draws(box, _ -> false, node -> timeline.opacity(node, 1_080_000_000L));
        assertEquals(.375F, middle.getLast().alpha(), .001F);
        final var completed = NativeUiPresentation.draws(box, _ -> false, node -> timeline.opacity(node, 2_000_000_000L));
        assertEquals(.5F, completed.getLast().alpha());
    }

    @Test
    void keepsHoverAnimationClockAcrossReentryAndPreservesDelay() {
        final JsonObject root = node("button", 120, 40);
        root.addProperty("action", 1);
        root.addProperty("default_control", "default");
        root.addProperty("hover_control", "hover");
        final JsonObject normal = node("image", 120, 40);
        final JsonObject hover = node("image", 120, 40);
        normal.addProperty("name", "default");
        hover.addProperty("name", "hover");
        final JsonObject track = new JsonObject();
        track.addProperty("anim_type", "alpha");
        track.addProperty("from", 0);
        track.addProperty("to", 1);
        track.addProperty("duration", .1);
        track.addProperty("delay", .02);
        track.addProperty("easing", "linear");
        final JsonArray tracks = new JsonArray();
        tracks.add(track);
        AnimationPrograms.attach(hover, tracks, false);
        children(root, normal, hover);
        final var box = layout(scene(root), 320, 200);
        final var timeline = new NativeUiAnimations();
        NativeUiPresentation.draws(box, _ -> true, node -> timeline.opacity(node, 1_000_000_000L));
        final var progressed = NativeUiPresentation.draws(box, _ -> true, node -> timeline.opacity(node, 1_070_000_000L));
        assertEquals(.5F, progressed.getLast().alpha(), .001F);
        NativeUiPresentation.draws(box, _ -> false, node -> timeline.opacity(node, 1_080_000_000L));
        final var restarted = NativeUiPresentation.draws(box, _ -> true, node -> timeline.opacity(node, 2_000_000_000L));
        assertEquals(1, restarted.getLast().alpha());
        assertEquals(1, restarted.getLast().potential());
    }

    @Test
    void selectsNativeHoverTooltipWithoutChangingResponseOrLayout() {
        final JsonObject root = node("button", 80, 25);
        root.addProperty("action", 7);
        root.addProperty("default_control", "normal");
        root.addProperty("hover_control", "hover");
        final JsonObject normal = node("panel", "100%", "100%");
        normal.addProperty("name", "normal");
        final JsonObject hover = node("panel", "100%", "100%");
        hover.addProperty("name", "hover");
        final JsonObject tooltip = node("custom", 0, 0);
        tooltip.addProperty("renderer", "hover_text_renderer");
        tooltip.addProperty("hover_text", "Additional detail");
        children(hover, tooltip);
        children(root, normal, hover);
        final var box = layout(scene(root), 320, 200);
        assertEquals(80, box.bounds().width());
        assertEquals(25, box.bounds().height());
        assertEquals(7, box.node().action());
        assertTrue(NativeUiPresentation.draws(box, _ -> false).stream().noneMatch(draw -> draw.box().node().type().equals("custom")));
        assertNull(NativeUiPresentation.hoverText(NativeUiPresentation.draws(box, _ -> false)));
        final var hovered = NativeUiPresentation.draws(box, _ -> true);
        assertEquals(1, hovered.stream().filter(draw -> draw.box().node().type().equals("custom")).count());
        assertEquals(7, hovered.getFirst().box().node().action());
        assertEquals("Additional detail", NativeUiPresentation.hoverText(hovered).string("hover_text", ""));
        // An empty resolved binding draws no tooltip, as for an item without retained native hover text.
        tooltip.addProperty("hover_text", "");
        assertNull(NativeUiPresentation.hoverText(NativeUiPresentation.draws(layout(scene(root), 320, 200), _ -> true)));
        tooltip.addProperty("renderer", "unsupported_renderer");
        assertThrows(IllegalArgumentException.class, () -> scene(root));
    }

    @Test
    void manualGridPositionsKeepFullParentPercentageAndExplicitSizes() {
        for (final int columns : new int[] {4, 1000000}) {
            final JsonObject root = node("grid", 300, 100);
            root.add("grid_dimensions", pair(columns, 1));
            final JsonObject percentage = node("panel", "100%", "100%");
            percentage.add("grid_position", pair(2, 0));
            final JsonObject explicit = node("panel", 50, 20);
            explicit.add("grid_position", pair(0, 0));
            final JsonObject hidden = node("panel", "100%", "100%");
            hidden.add("grid_position", pair(3, 0));
            hidden.addProperty("visible", false);
            children(root, percentage, explicit, hidden);
            final var boxes = layout(scene(root), 300, 100).children();
            assertEquals(300F / columns * 2, boxes.getFirst().bounds().x(), .00001F);
            assertEquals(300, boxes.getFirst().bounds().width());
            assertEquals(100, boxes.getFirst().bounds().height());
            assertEquals(new NativeUiLayout.Rect(0, 0, 50, 20), boxes.get(1).bounds());
            assertEquals(0, boxes.get(2).bounds().width());
            assertEquals(0, boxes.get(2).bounds().height());
        }
    }

    @Test
    void manualArmorCellsUseTheirGridOriginsWhenNoAnchorIsAuthored() {
        final JsonObject root = node("grid", 18, 72);
        root.add("grid_dimensions", pair(1, 4));
        final JsonObject[] armor = new JsonObject[4];
        for (int row = 0; row < armor.length; row++) {
            final JsonObject cell = node("panel", 18, 18);
            cell.remove("anchor_from");
            cell.remove("anchor_to");
            cell.add("grid_position", pair(0, row));
            armor[row] = cell;
        }
        children(root, armor);
        final var boxes = layout(scene(root), 18, 72).children();
        for (int row = 0; row < boxes.size(); row++) {
            assertEquals(new NativeUiLayout.Rect(0, row * 18, 18, 18), boxes.get(row).bounds());
        }
    }

    @Test
    void manualGridRowsAnchorsOffsetsAndLimitsUseFullParentContext() {
        final JsonObject root = node("grid", 300, 100);
        root.add("grid_dimensions", pair(4, 2));
        final JsonObject child = node("panel", "100%", "100%");
        child.add("grid_position", pair(2, 1));
        child.addProperty("anchor_from", "center");
        child.addProperty("anchor_to", "center");
        child.add("offset", pair("10%", "10%"));
        child.add("max_size", pair(200, 80));
        final JsonObject nested = node("panel", "100%", "100%");
        children(child, nested);
        children(root, child);
        final var box = layout(scene(root), 300, 100).children().getFirst();
        assertEquals(new NativeUiLayout.Rect(230, 70, 200, 80), box.bounds());
        assertEquals(new NativeUiLayout.Rect(230, 70, 200, 80), box.children().getFirst().bounds());
    }

    @Test
    void manualGridRejectsInvalidPositionsAndKeepsTemplatePlacement() {
        final JsonObject root = node("grid", 300, 100);
        root.add("grid_dimensions", pair(4, 1));
        final JsonObject child = node("panel", "100%", "100%");
        children(root, child);
        for (final Object invalid : new Object[] {-.5, -1, 1.5, "2", 2147483648L}) {
            child.add("grid_position", pair(invalid, 0));
            assertThrows(IllegalArgumentException.class, () -> layout(scene(root), 300, 100));
        }
        child.add("grid_position", pair(2, 0));
        root.addProperty("grid_item_template", "shared.cell");
        child.add("size", pair("25%", "100%"));
        final var box = layout(scene(root), 300, 100).children().getFirst();
        assertEquals(new NativeUiLayout.Rect(0, 0, 75, 100), box.bounds());
    }

    @Test
    void unsizedManualGridFillsItsParentSoEachRowGetsTheCell() {
        // The enchanting dust grid has no size; native places each dust panel beside its option row.
        final JsonObject root = node("panel", 90, 60);
        final JsonObject grid = node("grid", 0, 0);
        grid.remove("size");
        grid.add("grid_dimensions", pair(1, 3));
        final JsonObject[] rows = new JsonObject[3];
        for (int row = 0; row < rows.length; row++) {
            rows[row] = node("panel", 0, 0);
            rows[row].remove("size");
            rows[row].add("grid_position", pair(0, row));
        }
        children(grid, rows);
        children(root, grid);
        final var gridBox = layout(scene(root), 90, 60).children().getFirst();
        assertEquals(new NativeUiLayout.Rect(0, 0, 90, 60), gridBox.bounds());
        for (int row = 0; row < rows.length; row++) {
            assertEquals(new NativeUiLayout.Rect(0, row * 20, 90, 20), gridBox.children().get(row).bounds());
        }
    }

    @Test
    void manualGridDefaultsOverlapAtZeroAndRejectUnboundZeroCapacity() {
        final JsonObject root = node("grid", 300, 100);
        root.add("grid_dimensions", pair(4, 2));
        children(root, node("panel", "100%", "100%"), node("panel", "100%", "100%"));
        final var boxes = layout(scene(root), 300, 100).children();
        assertEquals(new NativeUiLayout.Rect(0, 0, 300, 100), boxes.getFirst().bounds());
        assertEquals(boxes.getFirst().bounds(), boxes.get(1).bounds());
        root.remove("grid_dimensions");
        assertThrows(IllegalArgumentException.class, () -> layout(scene(root), 300, 100));
        for (final JsonArray dimensions : new JsonArray[]{pair(0, 1), pair(1, 0), pair(0, 0)}) {
            root.add("grid_dimensions", dimensions);
            assertThrows(IllegalArgumentException.class, () -> layout(scene(root), 300, 100));
        }
    }

    private static NativeUiLayout.Box layout(final NativeUiScene scene, final int width, final int height) {
        return new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(scene.root(), width, height, Map.of());
    }

    private static NativeUiScene scene(final JsonObject root) {
        return NativeUiScene.parse(json(root).toString(), Set.of("hover_text_renderer"));
    }

    private static JsonObject json(final JsonObject root) {
        final JsonObject value = new JsonObject();
        value.addProperty("format", 1);
        value.add("root", root);
        return value;
    }

    private static JsonObject node(final String type, final Object width, final Object height) {
        final JsonObject node = new JsonObject();
        node.addProperty("type", type);
        node.addProperty("anchor_from", "top_left");
        node.addProperty("anchor_to", "top_left");
        node.add("size", pair(width, height));
        return node;
    }

    private static JsonArray pair(final Object first, final Object second) {
        final JsonArray pair = new JsonArray();
        for (final Object value : new Object[]{first, second}) {
            if (value instanceof Number number) {
                pair.add(number);
            } else {
                pair.add(value.toString());
            }
        }
        return pair;
    }

    private static void children(final JsonObject parent, final JsonObject... values) {
        final JsonArray children = new JsonArray();
        for (final JsonObject value : values) {
            children.add(value);
        }
        parent.add("children", children);
    }

}
