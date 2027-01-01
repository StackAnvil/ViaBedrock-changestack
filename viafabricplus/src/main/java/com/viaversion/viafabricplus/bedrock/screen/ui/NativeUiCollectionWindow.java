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

import net.pistonmaster.stackanvil.jsonui.GridWindow;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.raphimc.viabedrock.api.resourcepack.ui.UiBindings;

/** A bounded set of cell views retains the complete source's indices and scroll extent. */
public record NativeUiCollectionWindow(String key, int size, UiBindings.Window range, float cellWidth, float cellHeight) {

    public static NativeUiCollectionWindow from(final NativeUiScene.Node node) {
        final var grid = GridWindow.from(node);
        if (grid == null) {
            return null;
        }
        final var range = new UiBindings.Window(grid.start(), grid.count(), grid.retainedStart(), grid.retainedCount());
        return new NativeUiCollectionWindow(grid.key(), grid.size(), range, grid.cellWidth(), grid.cellHeight());
    }

    public static Map<String, UiBindings.Window> visible(final NativeUiLayout.Box root) {
        return visible(root, null);
    }

    public static Map<String, UiBindings.Window> visible(final NativeUiLayout.Box root, final NativeUiScene.Node focused) {
        return visible(root, focused, NativeUiCollectionWindow::from);
    }

    /** {@code windows} may return a retained {@link #from} result for a node of the same scene. */
    public static Map<String, UiBindings.Window> visible(final NativeUiLayout.Box root, final NativeUiScene.Node focused,
                                                         final Function<NativeUiScene.Node, NativeUiCollectionWindow> windows) {
        final Map<String, UiBindings.Window> result = new HashMap<>();
        collect(root, focused, windows, result, null);
        return Map.copyOf(result);
    }

    /**
     * {@code view} is the clip inside the nearest scroll view, or null outside every scroll view. A window covers the
     * rows that its scroll view shows and ignores clipping by the screen edge: the container entrance animation slides
     * the panel in from below the screen, and rows that only the screen edge hid would change the window, and resolve
     * the scene again, on the first frames of every opening.
     */
    private static void collect(final NativeUiLayout.Box box, final NativeUiScene.Node focused,
                                final Function<NativeUiScene.Node, NativeUiCollectionWindow> windows, final Map<String, UiBindings.Window> result,
                                NativeUiLayout.Rect view) {
        if (box.node().scroll()) {
            final var viewport = box.bounds().intersect(box.scrollViewport());
            view = view == null ? viewport : view.intersect(viewport);
        } else if (view != null && box.node().flag("clips_children", false)) {
            view = view.intersect(box.bounds());
        }
        final var window = box.node().has("collection_window_key") ? windows.apply(box.node()) : null;
        if (window != null) {
            final var clip = view == null ? box.visibleBounds() : box.bounds().intersect(view);
            final int columns = Math.clamp((int) Math.floor(box.bounds().width() / window.cellWidth), 1, 128);
            final int rows = Math.ceilDiv(window.size, columns);
            final int firstRow = (int) Math.clamp(Math.floor(((double) clip.y() - box.bounds().y()) / window.cellHeight) - 1, 0, rows - 1);
            final int endRow = (int) Math.clamp(Math.ceil(((double) clip.y() + clip.height() - box.bounds().y()) / window.cellHeight) + 1, firstRow + 1, rows);
            final int start = clip.width() <= 0 || clip.height() <= 0 ? 0 : Math.min(window.size - 1, firstRow * columns);
            final int end = clip.width() <= 0 || clip.height() <= 0 ? 1 : Math.min(window.size, endRow * columns);
            int retainedStart = 0;
            int retainedCount = 0;
            if (focused != null && focused.has("collection_index") && contains(box.node(), focused)) {
                final int selected = integer(focused.get("collection_index"));
                if (selected >= 0 && selected < window.size) {
                    final int focusRow = selected / columns;
                    final int first = Math.max(0, focusRow - 1) * columns;
                    final int last = Math.min(window.size, (focusRow + 2) * columns);
                    if (first < start || last > end) {
                        retainedStart = first;
                        retainedCount = last - first;
                    }
                }
            }
            if (result.put(window.key, new UiBindings.Window(start, Math.max(1, end - start), retainedStart, retainedCount)) != null) {
                throw new IllegalArgumentException("Duplicate native collection window identity");
            }
        }
        for (final var child : box.children()) {
            collect(child, focused, windows, result, view);
        }
    }

    private static boolean contains(final NativeUiScene.Node node, final NativeUiScene.Node selected) {
        if (node == selected) {
            return true;
        }
        for (final var child : node.children()) {
            if (contains(child, selected)) {
                return true;
            }
        }
        return false;
    }

    private static int integer(final JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Invalid native collection window integer");
        }
        try {
            return value.getAsBigDecimal().intValueExact();
        } catch (final ArithmeticException invalid) {
            throw new IllegalArgumentException("Invalid native collection window integer", invalid);
        }
    }

}
