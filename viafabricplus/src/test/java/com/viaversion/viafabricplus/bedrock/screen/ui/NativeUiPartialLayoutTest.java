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

import net.pistonmaster.stackanvil.jsonui.NativeUiCursorPlacement;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Partial layout updates must produce the same tree as solving the whole scene again. */
final class NativeUiPartialLayoutTest {

    private static final NativeUiLayout.Metrics METRICS = _ -> new NativeUiLayout.Size(0, 0);
    private static final NativeUiCursorPlacement POINTER = new NativeUiCursorPlacement(0, 0, true);

    @Test
    void hoverStateSwapInsideTheFixedSizeButtonMatchesTheFullLayout() {
        final JsonObject button = node("button", 40, 20);
        button.add("offset", pair(30, 10));
        button.addProperty("default_control", "default");
        button.addProperty("hover_control", "hover");
        final JsonObject idle = node("image", "100%", "100%");
        idle.addProperty("name", "default");
        final JsonObject hover = node("image", "100% - 4px", "50%");
        hover.addProperty("name", "hover");
        hover.addProperty("visible", false);
        children(button, idle, hover);
        final JsonObject root = node("panel", 200, 100);
        children(root, button);
        final var scene = scene(root);
        final var solver = new NativeUiLayout(METRICS);
        final var before = solver.layout(scene, 640, 360, Map.of(), _ -> null);

        final var buttonNode = scene.children().getFirst();
        buttonNode.children().get(0).set("visible", false);
        buttonNode.children().get(1).set("visible", true);
        final var partial = solver.restate(List.of(buttonNode), POINTER);

        assertNotEquals(before, partial);
        assertEquals(geometry(new NativeUiLayout(METRICS).layout(scene, 640, 360, Map.of(), _ -> null)), geometry(partial));
    }

    @Test
    void aButtonSizedByItsShownStateNeedsTheFullLayout() {
        final JsonObject button = node("button", "100%c", 20);
        button.addProperty("default_control", "default");
        final JsonObject idle = node("image", 30, 20);
        idle.addProperty("name", "default");
        children(button, idle);
        final JsonObject root = node("panel", 200, 100);
        children(root, button);
        final var scene = scene(root);
        final var solver = new NativeUiLayout(METRICS);
        solver.layout(scene, 640, 360, Map.of(), _ -> null);

        assertNull(solver.restate(List.of(scene.children().getFirst()), POINTER));
    }

    @Test
    void animatedOffsetsAndParentSizedSizesMatchTheFullLayoutAtEachFrame() {
        final JsonObject panel = node("panel", 60, 40);
        animate(panel, vector("offset", 0, "50%", 0, 0));
        children(panel, node("image", "50%", "50%"));
        final JsonObject portrait = node("image", 10, 10);
        portrait.addProperty("anchor_from", "center");
        portrait.addProperty("anchor_to", "center");
        animate(portrait, vector("size", "0%", "0%", "50%", "40%"));
        final JsonObject root = node("panel", 200, 100);
        children(root, panel, portrait);
        final var scene = scene(root);
        final var animations = new NativeUiAnimations();
        animations.advance(scene, 0);
        final var solver = new NativeUiLayout(METRICS, animations);
        NativeUiLayout.Box previous = solver.layout(scene, 640, 360, Map.of(), _ -> null);
        animations.takeMoved();
        animations.takeResized();
        final long structure = animations.structureRevision();

        for (final long time : new long[]{250_000_000L, 600_000_000L, 1_000_000_000L}) {
            animations.advance(scene, time);
            assertEquals(structure, animations.structureRevision());
            final var partial = solver.animate(animations.takeMoved(), animations.takeResized(), POINTER);
            assertNotEquals(previous, partial);
            assertEquals(geometry(new NativeUiLayout(METRICS, animations).layout(scene, 640, 360, Map.of(), _ -> null)), geometry(partial));
            previous = partial;
        }
    }

    /** Each box's geometry in tree order; nodes compare by identity through their position in the list. */
    private static List<String> geometry(final NativeUiLayout.Box box) {
        final List<String> result = new ArrayList<>();
        geometry(box, "", result);
        return result;
    }

    private static void geometry(final NativeUiLayout.Box box, final String path, final List<String> result) {
        // Translating a subtree adds its offset change instead of recomputing each sum, so compare at 1/1000 px.
        result.add(path + " " + rect(box.bounds()) + " clip=" + rect(box.clip()) + " content=" + round(box.content().width())
                + "x" + round(box.content().height()) + " viewport=" + rect(box.scrollViewport()) + " layer=" + box.layer());
        for (int index = 0; index < box.children().size(); index++) {
            geometry(box.children().get(index), path + "/" + index, result);
        }
    }

    @Test
    void aResizedControlInsideTheMovingPanelMatchesTheFullLayout() {
        // An entering container screen slides its panel while the player portrait inside it grows.
        final JsonObject panel = node("panel", 120, 80);
        animate(panel, vector("offset", 0, "50%", 0, 0));
        final JsonObject portrait = node("image", 10, 10);
        portrait.addProperty("anchor_from", "center");
        portrait.addProperty("anchor_to", "center");
        animate(portrait, vector("size", "0%", "0%", "50%", "40%"));
        children(panel, portrait, node("image", 20, 20));
        final JsonObject root = node("panel", 200, 100);
        children(root, panel);
        final var scene = scene(root);
        final var animations = new NativeUiAnimations();
        animations.advance(scene, 0);
        final var solver = new NativeUiLayout(METRICS, animations);
        solver.layout(scene, 640, 360, Map.of(), _ -> null);
        animations.takeMoved();
        animations.takeResized();

        for (final long time : new long[]{300_000_000L, 700_000_000L, 1_000_000_000L}) {
            animations.advance(scene, time);
            final var partial = solver.animate(animations.takeMoved(), animations.takeResized(), POINTER);
            assertEquals(geometry(new NativeUiLayout(METRICS, animations).layout(scene, 640, 360, Map.of(), _ -> null)), geometry(partial));
        }
    }

    private static String rect(final NativeUiLayout.Rect rect) {
        return round(rect.x()) + "," + round(rect.y()) + " " + round(rect.width()) + "x" + round(rect.height());
    }

    private static String round(final float value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static void animate(final JsonObject node, final JsonObject track) {
        final JsonArray tracks = new JsonArray();
        tracks.add(track);
        AnimationPrograms.attach(node, tracks, false);
    }

    private static JsonObject vector(final String type, final Object x0, final Object y0, final Object x1, final Object y1) {
        final JsonObject track = new JsonObject();
        track.addProperty("anim_type", type);
        track.addProperty("duration", 1);
        track.add("from", pair(x0, y0));
        track.add("to", pair(x1, y1));
        return track;
    }

    private static NativeUiScene.Node scene(final JsonObject root) {
        final JsonObject value = new JsonObject();
        value.addProperty("format", 1);
        value.add("root", root);
        return NativeUiScene.parse(value.toString(), Set.of("hover_text_renderer")).root();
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
