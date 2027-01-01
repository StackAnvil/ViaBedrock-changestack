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
package com.viaversion.viafabricplus.bedrock.hud;

import net.pistonmaster.stackanvil.hud.LocatorBarProjection;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScissor;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.pistonmaster.cubeconverter.resource.PackJson;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.api.resourcepack.ui.HudFactoryUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;

final class LocatorBarGeometry {

    private static final float LOCATOR_OFFSET_X = 0.5F;
    private static final Set<String> RENDERERS = Set.of(
            "locator_bar", "horse_jump_renderer", "dash_renderer", "hotbar_slots_renderer");
    private Inputs previous;
    private Geometry geometry;

    Geometry geometry(final JsonUiProgram program, final boolean spectator, final int width, final int height) {
        return this.geometry(program, spectator, width, height, true, false);
    }

    Geometry geometry(final JsonUiProgram program, final boolean spectator, final int width, final int height,
                      final boolean locator, final boolean creative) {
        final var inputs = new Inputs(program, spectator, width, height, locator, creative);
        if (!inputs.equals(this.previous)) {
            this.geometry = resolve(inputs);
            this.previous = inputs;
        }
        return this.geometry;
    }

    void clear() {
        this.previous = null;
    }

    private static Geometry resolve(final Inputs inputs) {
        final float width = LocatorBarProjection.barWidth(inputs.spectator());
        final var fallback = new NativeUiLayout.Rect((inputs.width() - width) / 2, inputs.height() - 30, width, 5);
        final Borders borders = borders(inputs.program());
        // The classic locator keeps its center when spectator mode narrows the bar.
        // Riding controls use their own origin.
        final var locatorBounds = new NativeUiLayout.Rect(fallback.x() + LOCATOR_OFFSET_X, fallback.y(), width, fallback.height());
        final var defaults = new Geometry(locatorBounds, inputs.locator() ? 1F : 0F, borders, List.of(
                new Riding(fallback, null, 1F, false, inputs.locator()), new Riding(fallback, null, 1F, true, inputs.locator())), false);
        if (inputs.program() == null || !inputs.program().customizes("ui/hud_screen.json")) {
            return defaults;
        }
        final var bindings = new HudFactoryUi("", "", Map.of(
                "$desktop_screen", new JsonPrimitive(true),
                "$pocket_screen", new JsonPrimitive(false),
                "$xp_control_offset", pair(0, -13),
                "#is_spectator_mode", new JsonPrimitive(inputs.spectator()),
                "#hotbar_with_locator_bar", new JsonPrimitive(inputs.locator()),
                "#hotbar_with_xp_bar", new JsonPrimitive(!inputs.locator() && !inputs.creative()),
                "#hotbar_no_xp_bar", new JsonPrimitive(!inputs.locator() && inputs.creative()),
                "#hotbar_visible", new JsonPrimitive(true),
                "#hotbar_grid_dimensions", pair(9, 1))) {
        };
        try {
            final var resolution = inputs.program().resolve("hud.exp_progress_bar_and_hotbar", bindings);
            final var root = resolution.root();
            if (root == null || !resolution.missingTemplates().isEmpty()) {
                return defaults;
            }
            pinHotbar(root);
            final var document = new JsonObject();
            document.addProperty("format", 1);
            document.add("root", root);
            final var scene = NativeUiScene.parse(document, RENDERERS);
            final var box = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0))
                    .layout(scene.root(), inputs.width(), inputs.height(), Map.of());
            final var riding = new ArrayList<Riding>();
            final var hotbars = new ArrayList<NativeUiScene.Node>();
            collectControls(box, 1F, riding, hotbars);
            // An empty hotbar can reserve space for a custom HUD. Another visible branch may still draw slots.
            final var locator = locator(box);
            final boolean spacer = hotbars.stream().allMatch(LocatorBarGeometry::spacer);
            if (locator == null) {
                return new Geometry(new NativeUiLayout.Rect(0, 0, 0, 0), 0F, borders, List.copyOf(riding), spacer);
            }
            final var rect = locator.bounds();
            final float alpha = Math.clamp(locator.node().number("alpha", 1F), 0F, 1F);
            // Align the authored subtree with the existing Java HUD origin.
            return new Geometry(new NativeUiLayout.Rect(rect.x() + LOCATOR_OFFSET_X, rect.y() + 1, rect.width(), rect.height()), alpha, borders, List.copyOf(riding), spacer);
        } catch (final RuntimeException _) {
            return defaults;
        }
    }

    /**
     * Reads the native locator texture metadata. The native image loader (0x1400ed150-0x1400ee041) applies
     * {@code nineslice_size} and {@code base_size} from {@code textures/ui/locator_bg.json}; without them the pinned
     * 1.26.60.5 background keeps its [5, 1, 5, 1] borders.
     */
    static Borders borders(final JsonUiProgram program) {
        if (program == null) {
            return Borders.DEFAULT;
        }
        final byte[] metadata = program.textures().get(LocatorBarImages.BACKGROUND + ".json");
        if (metadata == null) {
            return Borders.DEFAULT;
        }
        try {
            final JsonObject root = PackJson.object(metadata);
            final float[] sides = sides(root.get(root.has("nineslice_size") ? "nineslice_size" : "nine_slice"));
            if (sides == null) {
                return Borders.DEFAULT;
            }
            final float[] base = size(root.get("base_size"));
            return new Borders(sides[0], sides[1], sides[2], sides[3],
                    base == null ? 0 : base[0], base == null ? 0 : base[1]);
        } catch (final RuntimeException _) {
            return Borders.DEFAULT;
        }
    }

    private static float[] sides(final JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        final float[] sides = new float[4];
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            final float side = element.getAsFloat();
            Arrays.fill(sides, side);
        } else if (element.isJsonArray() && element.getAsJsonArray().size() == 4) {
            for (int index = 0; index < 4; index++) {
                sides[index] = element.getAsJsonArray().get(index).getAsFloat();
            }
        } else {
            return null;
        }
        for (final float side : sides) {
            if (!Float.isFinite(side) || side < 0 || side > 16384) {
                return null;
            }
        }
        return sides;
    }

    private static float[] size(final JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        final float[] size = new float[2];
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            final float value = element.getAsFloat();
            Arrays.fill(size, value);
        } else if (element.isJsonArray() && element.getAsJsonArray().size() == 2) {
            for (int index = 0; index < 2; index++) {
                size[index] = element.getAsJsonArray().get(index).getAsFloat();
            }
        } else {
            return null;
        }
        for (final float value : size) {
            if (!Float.isFinite(value) || value <= 0 || value > 16384) {
                return null;
            }
        }
        return size;
    }

    private static void pinHotbar(final JsonObject node) {
        if (node.has("name") && node.get("name").getAsString().equals("hotbar")) {
            // The subtree has no live item collection. Use the dimensions of the nine default slots.
            node.add("size", pair(182, 22));
            return;
        }
        final var children = node.getAsJsonArray("children");
        if (children != null) {
            children.forEach(child -> pinHotbar(child.getAsJsonObject()));
        }
    }

    private static NativeUiLayout.Box locator(final NativeUiLayout.Box box) {
        if (box.node().string("renderer", "").equals("locator_bar")) {
            return box;
        }
        for (final var child : box.children()) {
            final var found = locator(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static JsonArray pair(final int first, final int second) {
        final var values = new JsonArray(2);
        values.add(first);
        values.add(second);
        return values;
    }

    private static boolean spacer(final NativeUiScene.Node node) {
        return (node.type().equals("panel") || node.type().equals("stack_panel"))
                && node.children().stream().allMatch(LocatorBarGeometry::spacer);
    }

    private static void collectControls(final NativeUiLayout.Box box, final float inherited, final List<Riding> bars,
                                        final List<NativeUiScene.Node> hotbars) {
        final var node = box.node();
        if (!node.flag("visible", true) || node.flag("ignored", false)) {
            return;
        }
        final float alpha = inherited * Math.clamp(node.number("alpha", 1F), 0F, 1F);
        if (alpha <= 0) {
            return;
        }
        final String renderer = node.string("renderer", "");
        if (node.name().equals("hotbar") || renderer.equals("hotbar_slots_renderer")) {
            hotbars.add(node);
        }
        if (renderer.equals("horse_jump_renderer") || renderer.equals("dash_renderer")) {
            final var rect = box.bounds();
            bars.add(new Riding(new NativeUiLayout.Rect(rect.x(), rect.y() + 1, rect.width(), rect.height()), box.clip(), alpha,
                    renderer.equals("dash_renderer"), node.flag("replaced_while_inactive", false)));
        }
        for (final var child : box.children()) {
            collectControls(child, alpha, bars, hotbars);
        }
    }

    record Riding(NativeUiLayout.Rect bounds, NativeUiLayout.Rect clip, float alpha, boolean dash, boolean replaced) {
        NativeUiScissor scissor(final int scale) {
            if (this.clip == null || this.clip.contains(this.bounds.x(), this.bounds.y())
                    && this.clip.contains(this.bounds.x() + this.bounds.width(), this.bounds.y() + this.bounds.height())) {
                return null;
            }
            // Clip in the parent frame. Only the bar itself has the one-unit vertical offset.
            final var pixels = new NativeUiLayout.Rect(this.clip.x() * scale, this.clip.y() * scale,
                    Math.max(0, this.clip.width() * scale - 1), Math.max(0, this.clip.height() * scale - 1));
            return new NativeUiScissor(pixels);
        }
    }

    record Geometry(NativeUiLayout.Rect bounds, float alpha, Borders borders, List<Riding> riding, boolean hotbarSpacer) {
        boolean visible() {
            return this.bounds.width() > 0 && this.bounds.height() > 0 && this.alpha > 0;
        }
    }

    record Borders(float left, float top, float right, float bottom, float baseWidth, float baseHeight) {
        private static final Borders DEFAULT = new Borders(5, 1, 5, 1, 0, 0);
    }

    private record Inputs(JsonUiProgram program, boolean spectator, int width, int height, boolean locator, boolean creative) {
    }

}
