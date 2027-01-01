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

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiAnimationLifecycle;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiCollectionWindow;
import net.pistonmaster.stackanvil.jsonui.NativeUiCursorPlacement;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout.Size;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.api.resourcepack.ui.UiBindings;

/** Detached first layout. The worker never reads Minecraft's font, texture manager or window. */
final class NativeOpeningLayout {

    final NativeUiScene.Node scene;
    final Map<Integer, Set<String>> recipeActions = new HashMap<>();
    final Set<Integer> recipeIds = new HashSet<>();
    final NativeUiAnimationLifecycle lifecycle;
    final NativeContainerInput input = new NativeContainerInput();
    final NativeContainerDraws draws = new NativeContainerDraws();
    final NativeContainerScroll scroll = new NativeContainerScroll();
    final Set<NativeUiScene.Node> selected = Collections.newSetFromMap(new IdentityHashMap<>());
    final NativeUiLayout solver;
    final NativeUiLayout.Box root;
    boolean cursorPlacement;
    private final NativeUiViewport viewport;
    private final Metrics metrics = new Metrics(null);

    NativeOpeningLayout(final NativeUiScene.Node scene, final NativeUiViewport viewport) {
        this.scene = scene;
        this.viewport = viewport;
        this.lifecycle = new NativeUiAnimationLifecycle(scene);
        this.lifecycle.animations().event(scene, "screen.entrance_push", 0);
        this.lifecycle.advance(0);
        this.input.prepare(scene);
        selectedCursorNodes(scene, this.selected);
        final var cursor = new NativeUiCursorPlacement(-1, -1, true);
        this.solver = new NativeUiLayout(this.metrics, this.lifecycle.animations());
        this.root = this.solver.layout(scene, viewport.width(), viewport.height(), this.scroll.offsets(scene), node -> {
            if (!follows(node, this.selected)) {
                return null;
            }
            this.cursorPlacement = true;
            return cursor;
        });
    }

    void prepareInput() {
        final var frame = this.draws.update(this.root, -1, -1, this.lifecycle.animations(), this.input, 0);
        this.input.layout(this.root, frame, this.viewport.width(), this.viewport.height());
    }

    Map<String, UiBindings.Window> expandedWindows() {
        final List<NativeUiCollectionWindow> windows = new ArrayList<>();
        final var visible = NativeUiCollectionWindow.visible(this.root, null, node -> {
            final var window = NativeUiCollectionWindow.from(node);
            windows.add(window);
            return window;
        });
        return windows.stream().anyMatch(window -> !window.range().equals(visible.get(window.key()))) ? visible : null;
    }

    boolean fits(final NativeUiViewport viewport) {
        return this.viewport.equals(viewport);
    }

    boolean attach(final NativeUiLayout.Metrics renderer, final int width, final int height) {
        return width == this.viewport.width() && height == this.viewport.height() && this.metrics.attach(renderer);
    }

    static boolean follows(final NativeUiScene.Node node, final Set<NativeUiScene.Node> selected) {
        return selected.contains(node) || showsBundleTooltip(node);
    }

    static boolean showsBundleTooltip(final NativeUiScene.Node node) {
        return node.string("renderer", "").equals("bundle_tooltip_renderer")
                && node.children().stream().anyMatch(child -> child.flag("visible", true) && !child.flag("ignored", false));
    }

    static boolean selectedCursorNodes(final NativeUiScene.Node node, final Set<NativeUiScene.Node> roots) {
        boolean selected = node.has("inventory_selected_slot");
        for (final var child : node.children()) {
            selected |= selectedCursorNodes(child, roots);
        }
        if (selected && node.flag("follows_cursor", false)) {
            roots.add(node);
        }
        return selected;
    }

    // Only the last opening's sizes are hints. Check every measurement against the live renderer before
    // using the boxes, including repeated names, changed translations and reloaded resource packs.
    static final class Metrics implements NativeUiLayout.Metrics {
        private static final Size UNKNOWN = new Size(0, 0);
        private static volatile Map<Key, Size> hints = Map.of();

        private final Map<Key, Size> snapshot = hints;
        private Map<Key, Size> measured = new HashMap<>();
        private final Map<NativeUiScene.Node, Map<Float, Size>> requests = new IdentityHashMap<>();
        private NativeUiLayout.Metrics live;

        Metrics(final NativeUiLayout.Metrics live) {
            this.live = live;
        }

        @Override
        public Size intrinsic(final NativeUiScene.Node node) {
            return this.constrained(node, Float.NaN);
        }

        @Override
        public Size constrained(final NativeUiScene.Node node, final float width) {
            if (this.live != null) {
                final Size size = Float.isNaN(width) ? this.live.intrinsic(node) : this.live.constrained(node, width);
                if (this.measured != null) {
                    this.measured.put(new Key(node, width), size);
                }
                return size;
            }
            return this.requests.computeIfAbsent(node, _ -> new HashMap<>()).computeIfAbsent(width,
                    _ -> this.snapshot.getOrDefault(new Key(node, width), UNKNOWN));
        }

        boolean attach(final NativeUiLayout.Metrics renderer) {
            this.live = renderer;
            boolean matches = true;
            for (final var entry : this.requests.entrySet()) {
                for (final var request : entry.getValue().entrySet()) {
                    matches &= request.getValue().equals(this.constrained(entry.getKey(), request.getKey()));
                }
            }
            this.requests.clear();
            this.publish();
            return matches;
        }

        void publish() {
            hints = Map.copyOf(this.measured);
            this.measured = null;
        }

        private record Key(String type, String name, int textHash, float width) {
            Key(final NativeUiScene.Node node, final float width) {
                this(node.type(), node.name(), node.type().equals("label") ? node.string("text", "").hashCode() : 0, width);
            }
        }
    }

}
