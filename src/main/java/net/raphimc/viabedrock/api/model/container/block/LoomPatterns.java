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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntArrayTag;
import java.util.List;
import java.util.Map;

/** Resolves loom choices from Java's advertised registry and preserves native banner data. */
final class LoomPatterns {

    private static final Map<String, String> MATERIALS = Map.ofEntries(
            Map.entry("minecraft:flower_banner_pattern", "flo"),
            Map.entry("minecraft:creeper_banner_pattern", "cre"),
            Map.entry("minecraft:skull_banner_pattern", "sku"),
            Map.entry("minecraft:mojang_banner_pattern", "moj"),
            Map.entry("minecraft:field_masoned_banner_pattern", "bri"),
            Map.entry("minecraft:bordure_indented_banner_pattern", "cbo"),
            Map.entry("minecraft:piglin_banner_pattern", "pig"),
            Map.entry("minecraft:globe_banner_pattern", "glb"),
            Map.entry("minecraft:flow_banner_pattern", "flw"),
            Map.entry("minecraft:guster_banner_pattern", "gus"));

    private LoomPatterns() {
    }

    static String material(final String identifier) {
        return identifier == null ? null : MATERIALS.get(identifier);
    }

    static String button(final int button, final CompoundTag registry, final IntArrayTag choices,
                         final Map<String, String> javaToBedrock) {
        if (choices == null || button < 0 || button >= choices.getValue().length) {
            return null;
        }
        final int id = choices.getValue()[button];
        final List<String> identifiers = registry.keySet().stream().toList();
        return id < 0 || id >= identifiers.size() ? null : javaToBedrock.get(identifiers.get(id));
    }

}
