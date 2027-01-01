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

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import net.pistonmaster.stackanvil.jsonui.NativeUiScroll;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Keeps scroll position across real menu model revisions without changing slot addresses. */
final class NativeContainerScroll {

    private final Map<String, Float> positions = new HashMap<>();
    private final Map<NativeUiScene.Node, String> paths = new IdentityHashMap<>();
    private String dragging;
    private NativeUiScene.Node animationTarget;
    private float grab;
    private boolean moved;

    Map<NativeUiScene.Node, Float> offsets(final NativeUiScene.Node root) {
        this.moved = false;
        final String target = this.paths.get(this.animationTarget);
        this.paths.clear();
        final Map<NativeUiScene.Node, Float> result = new IdentityHashMap<>();
        this.index(root, "", result);
        this.animationTarget = this.paths.entrySet().stream().filter(entry -> entry.getValue().equals(target))
            .map(Map.Entry::getKey).findFirst().orElse(null);
        return result;
    }

    boolean moved() {
        return this.moved;
    }

    boolean apply(final NativeUiLayout solver) {
        final Float offset = this.positions.get(this.paths.get(this.animationTarget));
        if (offset == null || !solver.scrollTo(this.animationTarget, offset)) {
            return false;
        }
        this.moved = false;
        return true;
    }

    NativeUiScene.Node animationTarget() {
        return this.animationTarget;
    }

    private void index(final NativeUiScene.Node node, final String parent, final Map<NativeUiScene.Node, Float> result) {
        final String path = parent + "/" + node.name()
            + (node.has("inventory_slot") ? "#" + node.get("inventory_slot").getAsInt() : "");
        if (node.scroll()) {
            this.paths.put(node, path);
            result.put(node, this.positions.getOrDefault(path, 0F));
        }
        for (final var child : node.children()) {
            this.index(child, path, result);
        }
    }

    boolean wheel(final NativeUiLayout.Box root, final double x, final double y, final double horizontal, final double vertical) {
        final var view = this.target(root, x, y, false);
        if (view == null) {
            return false;
        }
        this.animationTarget = view.node();
        final double delta = NativeUiScroll.horizontal(view) && horizontal != 0 ? horizontal : vertical;
        this.set(view, this.offset(view) - (float) delta * view.node().number("scroll_speed", 18));
        return true;
    }

    boolean press(final NativeUiLayout.Box root, final double x, final double y) {
        final var view = this.target(root, x, y, true);
        if (view == null) {
            return false;
        }
        this.animationTarget = view.node();
        final var model = NativeUiScroll.model(view, this.offset(view));
        this.grab = model.containsThumb(x, y) ? model.pointer(x, y) - model.start() : model.extent() / 2;
        this.dragging = this.paths.get(view.node());
        this.set(view, model.offsetAt(model.pointer(x, y), this.grab));
        return true;
    }

    boolean drag(final NativeUiLayout.Box root, final double x, final double y) {
        if (this.dragging == null) {
            return false;
        }
        final var view = this.find(root, this.dragging);
        if (view != null) {
            this.animationTarget = view.node();
        }
        final var model = view == null ? null : NativeUiScroll.model(view, this.offset(view));
        if (model != null) {
            this.set(view, model.offsetAt(model.pointer(x, y), Math.min(this.grab, model.extent())));
        }
        return true;
    }

    boolean reveal(final NativeUiLayout.Box box, final NativeUiScene.Node selected) {
        this.animationTarget = null;
        this.revealPath(box, selected);
        return this.animationTarget != null;
    }

    private boolean revealPath(final NativeUiLayout.Box box, final NativeUiScene.Node selected) {
        if (box.node() == selected) {
            return true;
        }
        for (final var child : box.children()) {
            if (!this.revealPath(child, selected)) {
                continue;
            }
            if (box.node().scroll()) {
                final var control = findNode(box, selected);
                final var viewport = box.scrollViewport().intersect(box.clip());
                final boolean horizontal = NativeUiScroll.horizontal(box);
                final float start = horizontal ? control.bounds().x() : control.bounds().y();
                final float extent = horizontal ? control.bounds().width() : control.bounds().height();
                final float viewportStart = horizontal ? viewport.x() : viewport.y();
                final float viewportExtent = horizontal ? viewport.width() : viewport.height();
                final float delta = start < viewportStart ? start - viewportStart : Math.max(0, start + extent - viewportStart - viewportExtent);
                if (delta != 0) {
                    this.animationTarget = box.node();
                    this.set(box, this.offset(box) + delta);
                }
            }
            return true;
        }
        return false;
    }

    private static NativeUiLayout.Box findNode(final NativeUiLayout.Box box, final NativeUiScene.Node node) {
        if (box.node() == node) {
            return box;
        }
        for (final var child : box.children()) {
            final var result = findNode(child, node);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    boolean release(final NativeUiLayout.Box root, final double x, final double y) {
        // Java may deliver button release before a frame has sampled the last pointer motion.
        return this.drag(root, x, y) && this.release();
    }

    boolean release() {
        if (this.dragging == null) {
            return false;
        }
        this.dragging = null;
        return true;
    }

    private float offset(final NativeUiLayout.Box view) {
        return Math.min(NativeUiScroll.maximum(view), this.positions.getOrDefault(this.paths.get(view.node()), 0F));
    }

    private void set(final NativeUiLayout.Box view, final float offset) {
        final float next = Math.clamp(offset, 0, NativeUiScroll.maximum(view));
        if (next != this.offset(view)) {
            this.positions.put(this.paths.get(view.node()), next);
            this.moved = true;
        }
    }

    private NativeUiLayout.Box find(final NativeUiLayout.Box box, final String path) {
        if (path.equals(this.paths.get(box.node()))) {
            return box;
        }
        for (final var child : box.children()) {
            final var result = this.find(child, path);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    private NativeUiLayout.Box target(final NativeUiLayout.Box box, final double x, final double y, final boolean track) {
        if (!box.node().flag("visible", true) || !box.node().flag("enabled", true) || !box.clip().contains(x, y)) {
            return null;
        }
        for (final var child : box.children().reversed()) {
            final var result = this.target(child, x, y, track);
            if (result != null) {
                return result;
            }
        }
        if (!box.node().scroll() || NativeUiScroll.maximum(box) <= 0) {
            return null;
        }
        if (!track) {
            return box.bounds().contains(x, y) ? box : null;
        }
        final var model = NativeUiScroll.model(box, this.offset(box));
        return model != null && model.originalThumb().node().flag("enabled", true) && model.containsTrack(x, y) ? box : null;
    }

}
