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

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/** Native loom choices include inventory templates before Java offers a craftable result. */
final class NativeLoomPatterns {

    // Row order in the 1.26.70.3 loom with all ten pattern items present. The Java registry and tag
    // have different orders. Keep unknown pack patterns after the built-in choices.
    private static final List<String> ORDER = List.of(
            "border", "bricks", "circle", "creeper", "skull", "cross", "curly_border",
            "diagonal_up_left", "diagonal_up_right", "diagonal_left", "diagonal_right", "flower", "gradient", "gradient_up",
            "half_horizontal", "half_horizontal_bottom", "half_vertical", "half_vertical_right", "mojang", "rhombus", "small_stripes",
            "square_bottom_left", "square_bottom_right", "square_top_left", "square_top_right", "straight_cross", "stripe_bottom", "stripe_center",
            "stripe_downleft", "stripe_downright", "stripe_left", "stripe_middle", "stripe_right", "stripe_top", "triangle_bottom",
            "triangle_top", "triangles_bottom", "triangles_top", "piglin", "globe", "flow", "guster");

    private NativeLoomPatterns() {
    }

    static <T> List<T> shown(final List<T> available, final Collection<T> withoutItem, final Function<T, String> name) {
        return Stream.concat(withoutItem.stream(), available.stream()).distinct()
                .sorted(Comparator.comparingInt((T pattern) -> position(name.apply(pattern))).thenComparing(name)).toList();
    }

    private static int position(final String name) {
        final int index = ORDER.indexOf(name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name);
        return index < 0 ? ORDER.size() : index;
    }

    /**
     * The grid's selection. A pattern item selects its first pattern unless one of its patterns is kept; otherwise the
     * kept pattern stays while the grid shows it, and the first pattern shown replaces it.
     */
    static <T> T selected(final List<T> shown, final List<T> offered, final boolean patternItem, final T kept) {
        if (patternItem && !offered.isEmpty() && (kept == null || !offered.contains(kept))) {
            return offered.getFirst();
        }
        if (kept != null && shown.contains(kept)) {
            return kept;
        }
        return shown.isEmpty() ? null : shown.getFirst();
    }

    /** Whether choosing the pattern first returns the pattern item, which offers only its own patterns. */
    static <T> boolean returnsItem(final List<T> offered, final boolean patternItem, final T pattern) {
        return patternItem && !offered.contains(pattern);
    }

    /** The Java menu button that selects the pattern, or -1 while Java does not offer it. */
    static <T> int button(final List<T> offered, final T pattern) {
        return pattern == null ? -1 : offered.indexOf(pattern);
    }

    /** The empty slot that takes a returned item: the hotbar first, then the main inventory, or -1. */
    static int returnSlot(final List<Boolean> hotbarEmpty, final List<Boolean> mainEmpty, final int hotbarStart, final int mainStart) {
        for (int index = 0; index < hotbarEmpty.size(); index++) {
            if (hotbarEmpty.get(index)) {
                return hotbarStart + index;
            }
        }
        for (int index = 0; index < mainEmpty.size(); index++) {
            if (mainEmpty.get(index)) {
                return mainStart + index;
            }
        }
        return -1;
    }

}
