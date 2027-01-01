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

import net.pistonmaster.stackanvil.jsonui.NativeUiFocus;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonObject;
import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiFocusTest {

    @Test
    void initialFocusRanksPrecedenceBeforeTopLeftPositionAndExcludesNegativeOnlyCandidates() {
        final var upper = target(0, 0, 100, 100);
        final var preferred = target(40, 40, 1, 1);
        preferred.box().node().properties().addProperty("default_focus_precedence", 2);
        final var targets = List.of(upper, preferred);
        assertSame(preferred, NativeUiFocus.next(targets, null, NativeUiFocus.Direction.LEFT, 200, 200, new NativeUiFocus.History()));
        upper.box().node().properties().addProperty("default_focus_precedence", -1);
        preferred.box().node().properties().addProperty("default_focus_precedence", -2);
        assertNull(NativeUiFocus.next(targets, null, NativeUiFocus.Direction.RIGHT, 200, 200, new NativeUiFocus.History()));
    }

    @Test
    void inertFocusableButtonAboveTheRowsLeavesNoInitialFocus() {
        final var spacer = target(10, 0, 0, 0);
        final var row = target(10, 20, 100, 16);
        final var root = box(new NativeUiScene.Node("root", "panel", new JsonObject(), List.of(), 0),
            new NativeUiLayout.Rect(0, 0, 200, 100), List.of(spacer.box(), row.box()));
        assertNull(NativeUiFocus.initial(root, node -> node == row.box().node(), node -> node == spacer.box().node(), 200));
        assertSame(row.box().node(), NativeUiFocus.initial(root, node -> node == row.box().node(), _ -> false, 200).box().node());
    }

    @Test
    void initialFocusUsesFloatScoresAndRetainsTheFirstEqualScore() {
        final var first = target(16_777_216, 1.00001F, 20, 20);
        final var second = target(16_777_216, 1, 20, 20);
        assertSame(first, NativeUiFocus.next(List.of(first, second), null, NativeUiFocus.Direction.DOWN, 10, 200, new NativeUiFocus.History()));
        final var unranked = target(Float.MAX_VALUE, 0, 20, 20);
        assertNull(NativeUiFocus.next(List.of(unranked), null, NativeUiFocus.Direction.UP, 1, 200, new NativeUiFocus.History()));
    }

    @Test
    void initialFocusNarrowsSignedIntegersAndDoesNotCoerceUnsignedOrRealProperties() {
        final var first = target(0, 0, 20, 20);
        final var second = target(40, 0, 20, 20);
        final var targets = List.of(first, second);
        second.box().node().properties().addProperty("default_focus_precedence", new BigInteger("4294967299"));
        assertSame(second, NativeUiFocus.next(targets, null, NativeUiFocus.Direction.UP, 200, 200, new NativeUiFocus.History()));
        second.box().node().properties().addProperty("default_focus_precedence", new BigInteger("9223372036854775808"));
        assertSame(first, NativeUiFocus.next(targets, null, NativeUiFocus.Direction.UP, 200, 200, new NativeUiFocus.History()));
        second.box().node().properties().addProperty("default_focus_precedence", 3.0);
        assertSame(first, NativeUiFocus.next(targets, null, NativeUiFocus.Direction.UP, 200, 200, new NativeUiFocus.History()));
    }

    @Test
    void measuresTheNearestDirectionalEdgeRatherThanTheCenter() {
        final var current = target(0, 0, 20, 20);
        final var nearerCenter = target(100, 0, 10, 10);
        final var nearerEdge = target(40, 0, 200, 20);
        assertSame(nearerEdge, NativeUiFocus.next(List.of(current, nearerCenter, nearerEdge), current.box().node(), NativeUiFocus.Direction.RIGHT, 800, 480, new NativeUiFocus.History()));
    }

    @Test
    void equalDistancesRetainRegistrationOrder() {
        final var current = target(0, 0, 20, 20);
        final var first = target(50, 0, 20, 20);
        final var second = target(50, 0, 20, 20);
        assertSame(first, NativeUiFocus.next(List.of(current, first, second), current.box().node(), NativeUiFocus.Direction.RIGHT, 800, 480, new NativeUiFocus.History()));
        assertSame(second, NativeUiFocus.next(List.of(current, second, first), current.box().node(), NativeUiFocus.Direction.RIGHT, 800, 480, new NativeUiFocus.History()));
    }

    @Test
    void usesTheNearestClippingAncestorForNavigation() {
        final var current = target(10, 90, 20, 20).box();
        final var next = target(40, 140, 20, 20).box();
        final var inner = clip(new NativeUiLayout.Rect(20, 150, 40, 80), next);
        final var outer = clip(new NativeUiLayout.Rect(0, 0, 100, 100), current, inner);
        final var targets = NativeUiFocus.targets(outer, _ -> true);
        assertEquals(2, targets.size());
        assertSame(inner.node(), targets.getLast().clip().owner());
        assertSame(next.node(), NativeUiFocus.next(targets, current.node(), NativeUiFocus.Direction.DOWN, 800, 480, new NativeUiFocus.History()).box().node());
    }

    @Test
    void appliesContainerPoliciesAndLetsExplicitOverridesBypassThem() {
        final var source = target(0, 0, 20, 20).box();
        final var inside = target(40, 0, 20, 20).box();
        final var destination = target(80, 0, 20, 20).box();
        final var inner = group("inner", inside);
        final var outer = group("outer", source, inner);
        final var other = group("other", destination);
        final var root = box(new NativeUiScene.Node("root", "panel", new JsonObject(), List.of(), 0),
            new NativeUiLayout.Rect(0, 0, 200, 100), List.of(outer, other));
        final var targets = NativeUiFocus.targets(root, _ -> true);
        final var history = new NativeUiFocus.History();
        outer.node().properties().addProperty("focus_navigation_mode_right", "contained");
        assertSame(inside.node(), NativeUiFocus.next(targets, source.node(), NativeUiFocus.Direction.RIGHT, 200, 100, history).box().node());
        outer.node().properties().addProperty("focus_navigation_mode_right", "stop");
        assertSame(source.node(), NativeUiFocus.next(targets, source.node(), NativeUiFocus.Direction.RIGHT, 200, 100, history).box().node());
        destination.node().properties().addProperty("focus_identifier", "explicit_destination");
        source.node().properties().addProperty("focus_change_right", "explicit_destination");
        assertSame(destination.node(), NativeUiFocus.next(targets, source.node(), NativeUiFocus.Direction.RIGHT, 200, 100, history).box().node());
    }

    private static NativeUiLayout.Box group(final String name, final NativeUiLayout.Box... children) {
        final var properties = new JsonObject();
        properties.addProperty("focus_container", true);
        return box(new NativeUiScene.Node(name, "panel", properties, List.of(), 0),
            new NativeUiLayout.Rect(0, 0, 200, 100), List.of(children));
    }

    private static NativeUiFocus.Target target(final float x, final float y, final float width, final float height) {
        final var properties = new JsonObject();
        properties.addProperty("focus_enabled", true);
        final var node = new NativeUiScene.Node("", "button", properties, List.of(), Integer.MIN_VALUE);
        return new NativeUiFocus.Target(box(node, new NativeUiLayout.Rect(x, y, width, height), List.of()), null, List.of());
    }

    private static NativeUiLayout.Box clip(final NativeUiLayout.Rect bounds, final NativeUiLayout.Box... children) {
        final var properties = new JsonObject();
        properties.addProperty("clips_children", true);
        final var node = new NativeUiScene.Node("", "panel", properties, List.of(), Integer.MIN_VALUE);
        return box(node, bounds, List.of(children));
    }

    private static NativeUiLayout.Box box(final NativeUiScene.Node node, final NativeUiLayout.Rect bounds, final List<NativeUiLayout.Box> children) {
        return new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(bounds.width(), bounds.height()), bounds, 0, children);
    }

}
