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
package net.raphimc.viabedrock.protocol.data;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.util.Key;

import java.util.HashMap;
import java.util.Map;

/** Java recipe tabs and alternative buttons, indexed by the translated result at each workstation. */
public final class JavaRecipeBook {

    private final Map<Result, Entry> entries = new HashMap<>();

    public void load(final JsonObject sections, final Map<String, Integer> items) {
        this.entries.clear();
        int nextGroup = 0;
        for (final JsonElement element : sections.asMap().values()) {
            final JsonObject section = element.getAsJsonObject();
            final String station = section.get("station").getAsString();
            final int category = section.get("id").getAsInt();
            for (final String kind : new String[]{"outputs", "shapeless"}) {
                if (!section.has(kind)) {
                    continue;
                }
                for (final var group : section.getAsJsonObject(kind).entrySet()) {
                    final Entry entry = new Entry(category, group.getKey().equals("ungrouped") ? null : nextGroup++);
                    for (final JsonElement item : group.getValue().getAsJsonArray()) {
                        final String name = Key.namespaced(item.getAsString());
                        final Integer id = items.get(name);
                        if (id == null || this.entries.put(new Result(station, id, kind.equals("shapeless")), entry) != null) {
                            throw new IllegalStateException("Unknown or duplicate Java recipe output " + name + " for " + station);
                        }
                    }
                }
            }
        }
    }

    public Entry lookup(final String station, final int output, final boolean shapeless) {
        // Dyeing and crafting can make the same item but belong to different recipe groups.
        if (shapeless) {
            final Entry variant = this.entries.get(new Result(station, output, true));
            if (variant != null) {
                return variant;
            }
        }
        return this.entries.get(new Result(station, output, false));
    }

    public record Entry(int category, Integer group) {
    }

    private record Result(String station, int output, boolean shapeless) {
    }

}
