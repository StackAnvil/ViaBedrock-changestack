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

import net.pistonmaster.stackanvil.jsonui.NativeUiImageRegions;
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

    private static final List<Hotbar> CLASSIC_HOTBAR = List.of(new Hotbar(0, -1.5F));
    private static final float LOCATOR_OFFSET_X = 0.5F;
    private static final Set<String> EXPERIENCE_TEXTURES = Set.of(
            JsonUiProgram.textureId("textures/ui/experiencebarempty.png"), JsonUiProgram.textureId("textures/ui/experiencebarempty.jpg"),
            JsonUiProgram.textureId("textures/ui/experiencebarfull.png"), JsonUiProgram.textureId("textures/ui/experiencebarfull.jpg"),
            JsonUiProgram.textureId("textures/ui/experiencenub.png"), JsonUiProgram.textureId("textures/ui/experiencenub.jpg"));
    private static final Set<String> RENDERERS = Set.of(
            "locator_bar", "horse_jump_renderer", "dash_renderer", "hotbar_slots_renderer");
    private Inputs previous;
    private Geometry geometry;

    Geometry geometry(final JsonUiProgram program, final boolean spectator, final int width, final int height) {
        return this.geometry(program, spectator, width, height, true, false);
    }

    Geometry geometry(final JsonUiProgram program, final boolean spectator, final int width, final int height,
                      final boolean locator, final boolean creative) {
        return this.geometry(program, spectator, width, height, locator, creative, 0, 0, 0);
    }

    Geometry geometry(final JsonUiProgram program, final boolean spectator, final int width, final int height,
                      final boolean locator, final boolean creative, final float progress, final int level, final int levelWidth) {
        final var inputs = new Inputs(program, spectator, width, height, locator, creative, progress, level, levelWidth);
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
        final var defaultBar = new Bar(locatorBounds, null, 1F);
        final var ride = new Bar(fallback, null, 1F);
        final var defaults = new Geometry(inputs.locator() ? List.of(defaultBar) : List.of(), borders, List.of(
                new Riding(ride, false, inputs.locator()), new Riding(ride, true, inputs.locator())), CLASSIC_HOTBAR, true, true, List.of(), null);
        final boolean custom = inputs.program() != null && inputs.program().customizes("ui/hud_screen.json");
        if (!custom && (inputs.locator() || inputs.creative() || inputs.spectator())) {
            return defaults;
        }
        final var bindings = new HudFactoryUi("", "", Map.ofEntries(
                Map.entry("$desktop_screen", new JsonPrimitive(true)),
                Map.entry("$pocket_screen", new JsonPrimitive(false)),
                Map.entry("$xp_control_offset", pair(0, -13)),
                Map.entry("#is_spectator_mode", new JsonPrimitive(inputs.spectator())),
                Map.entry("#hotbar_with_locator_bar", new JsonPrimitive(inputs.locator())),
                Map.entry("#hotbar_with_xp_bar", new JsonPrimitive(!inputs.locator() && !inputs.creative())),
                Map.entry("#hotbar_no_xp_bar", new JsonPrimitive(!inputs.locator() && inputs.creative())),
                Map.entry("#exp_progress", new JsonPrimitive(1F - Math.clamp(inputs.progress(), 0F, 1F))),
                Map.entry("#hotbar_visible", new JsonPrimitive(true)),
                Map.entry("#level_number_visible", new JsonPrimitive(inputs.level() > 0)),
                Map.entry("#level_number", new JsonPrimitive(Integer.toString(inputs.level()))),
                Map.entry("#hotbar_grid_dimensions", pair(9, 1)))) {
        };
        try {
            final var program = inputs.program() == null ? Builtin.PROGRAM : inputs.program();
            final var resolution = program.resolve("hud.exp_progress_bar_and_hotbar", bindings);
            final var root = resolution.root();
            if (root == null || !resolution.missingTemplates().isEmpty()) {
                return defaults;
            }
            pinHotbar(root);
            final var document = new JsonObject();
            document.addProperty("format", 1);
            document.add("root", root);
            final var scene = NativeUiScene.parse(document, RENDERERS);
            final var box = new NativeUiLayout(node -> node.type().equals("label")
                    ? new NativeUiLayout.Size(inputs.levelWidth(), 9) : new NativeUiLayout.Size(0, 0))
                    .layout(scene.root(), inputs.width(), inputs.height(), Map.of());
            final var riding = new ArrayList<Riding>();
            final var locators = new ArrayList<Bar>();
            final var hotbar = new HotbarControls();
            collectControls(box, 1F, riding, locators, hotbar);
            final var experience = List.copyOf(hotbar.experience);
            if (!custom) {
                return new Geometry(defaults.locators(), borders, defaults.riding(), CLASSIC_HOTBAR, true, true, experience, hotbar.label);
            }
            // Classic 1.26.70.3 centers a 182x22 chooser with offset [4,16] inside the 31-high panel at [0,-13].
            // Java places its hotbar 22 units above the bottom of the viewport.
            final var slots = hotbar.choosers.isEmpty() && hotbar.slots ? CLASSIC_HOTBAR : hotbar.choosers.stream()
                    .map(chooser -> Hotbar.at(chooser, inputs.width(), inputs.height()))
                    .toList();
            return new Geometry(List.copyOf(locators), borders, List.copyOf(riding), slots,
                    !experience.isEmpty(), hotbar.label != null, experience, hotbar.label);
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

    private static void collectControls(final NativeUiLayout.Box box, final float inherited, final List<Riding> bars, final List<Bar> locators,
                                        final HotbarControls hotbar) {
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
            if (!spacer(node)) {
                hotbar.slots = true;
                if (node.name().equals("hotbar")) {
                    hotbar.choosers.add(box);
                }
            }
        }
        if (node.type().equals("image")) {
            if (EXPERIENCE_TEXTURES.contains(node.string("texture", "")) || node.name().equals("empty_progress_bar")
                    || node.name().equals("full_progress_bar") || node.name().equals("progress_bar_nub")) {
                hotbar.experience.add(new ExperienceLayer(box, alpha));
            }
        } else if (node.type().equals("label")) {
            if (node.name().equals("progress_text_label") || node.string("text", "").equals("#level_number")) {
                hotbar.label = new ExperienceLayer(box, alpha);
            }
        }
        final var rect = box.bounds();
        if (renderer.equals("locator_bar") && rect.width() > 0 && rect.height() > 0) {
            final var bounds = new NativeUiLayout.Rect(rect.x() + LOCATOR_OFFSET_X, rect.y() + 1, rect.width(), rect.height());
            locators.add(new Bar(bounds, box.clip(), alpha));
        } else if (renderer.equals("horse_jump_renderer") || renderer.equals("dash_renderer")) {
            final var bounds = new NativeUiLayout.Rect(rect.x(), rect.y() + 1, rect.width(), rect.height());
            bars.add(new Riding(new Bar(bounds, box.clip(), alpha), renderer.equals("dash_renderer"), node.flag("replaced_while_inactive", false)));
        }
        for (final var child : box.children()) {
            collectControls(child, alpha, bars, locators, hotbar);
        }
    }

    private static final class HotbarControls {
        private final List<NativeUiLayout.Box> choosers = new ArrayList<>();
        private boolean slots;
        private final List<ExperienceLayer> experience = new ArrayList<>();
        private ExperienceLayer label;
    }

    private static final class Builtin {
        private static final JsonUiProgram PROGRAM = new JsonUiProgram(List.of(), _ -> false, key -> key);
    }

    record ExperienceLayer(NativeUiLayout.Box box, float alpha) {
        List<NativeUiImageRegions.Region> regions(final int width, final int height) {
            final var regions = NativeUiImageRegions.regions(this.box.node(), this.box.bounds(), width, height);
            if (this.box.node().number("clip_ratio", 0) <= 0) {
                return regions;
            }
            // Native quantizes the clipped vertex before resolving half-pixel ties on the physical grid.
            return regions.stream().map(region -> new NativeUiImageRegions.Region(
                    LocatorBarImages.Image.markerEdge(region.x0()), LocatorBarImages.Image.markerEdge(region.y0()),
                    LocatorBarImages.Image.markerEdge(region.x1()), LocatorBarImages.Image.markerEdge(region.y1()),
                    region.u0(), region.v0(), region.u1(), region.v1())).toList();
        }
    }

    record Riding(Bar bar, boolean dash, boolean replaced) {
    }

    record Bar(NativeUiLayout.Rect bounds, NativeUiLayout.Rect clip, float alpha) {
        NativeUiScissor scissor(final int scale, final int width, final int height) {
            if (this.clip == null) {
                return null;
            }
            // The HUD parent is bottom-centered in a viewport one GUI unit larger on each axis.
            // Project the mask separately so clipping never rescales the charge texture.
            final float scaleX = scale * width / (width + 1F);
            final float scaleY = scale * height / (height + 1F);
            return new NativeUiScissor(new NativeUiLayout.Rect((this.clip.x() + 0.5F) * scaleX, (this.clip.y() + 1F) * scaleY,
                    this.clip.width() * scaleX, this.clip.height() * scaleY));
        }
    }

    record Hotbar(float x, float y, NativeUiLayout.Rect clip) {
        Hotbar(final float x, final float y) {
            this(x, y, null);
        }

        static Hotbar at(final NativeUiLayout.Box box, final int width, final int height) {
            final var rect = box.bounds();
            final var clip = box.clip();
            final boolean full = clip == null || clip.x() == 0 && clip.y() == 0 && clip.width() == width && clip.height() == height;
            return new Hotbar(rect.x() - ((width - 182) / 2F + 4), rect.y() - (height - 22), full ? null : clip);
        }

        boolean showsFrame(final int width) {
            // The zero-width hotbar_slots_renderer starts one unit after the left cap.
            final float origin = (width - 182) / 2F + this.x + 1;
            return this.clip == null || origin >= this.clip.x() && origin < this.clip.x() + this.clip.width();
        }

        NativeUiScissor scissor(final int scale, final int width, final int height) {
            if (this.clip == null) {
                return null;
            }
            final float scaleX = scale * width / (width + 1F);
            final float scaleY = scale * height / (height + 1F);
            return new NativeUiScissor(new NativeUiLayout.Rect(this.clip.x() * scaleX, this.clip.y() * scaleY,
                    this.clip.width() * scaleX, this.clip.height() * scaleY));
        }
    }

    record Geometry(List<Bar> locators, Borders borders, List<Riding> riding, List<Hotbar> hotbars,
                    boolean experience, boolean level, List<ExperienceLayer> layers, ExperienceLayer label) {
        boolean visible() {
            return !this.locators.isEmpty();
        }
    }

    record Borders(float left, float top, float right, float bottom, float baseWidth, float baseHeight) {
        private static final Borders DEFAULT = new Borders(5, 1, 5, 1, 0, 0);
    }

    private record Inputs(JsonUiProgram program, boolean spectator, int width, int height, boolean locator, boolean creative,
                          float progress, int level, int levelWidth) {
    }

}
