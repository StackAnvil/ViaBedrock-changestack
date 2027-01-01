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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Definition-owned storage rules, before descriptor resolution through the native registry. */
public record ItemStoragePolicy(int maxSlots, boolean allowNested, List<Map<String, String>> allowedItems,
                                List<Map<String, String>> bannedItems) {

    public ItemStoragePolicy {
        allowedItems = allowedItems.stream().map(Map::copyOf).toList();
        bannedItems = bannedItems.stream().map(Map::copyOf).toList();
    }

    /** Unavailable fields cannot silently become empty filters or an invented slot limit. */
    public static ItemStoragePolicy fromComponent(final CompoundTag component) {
        if (!(component.get("max_slots") instanceof IntTag slots)
                || !(component.get("allow_nested_storage_items") instanceof ByteTag nested)) {
            return null;
        }
        final var allowed = descriptors(component.get("allowed_items"));
        final var banned = descriptors(component.get("banned_items"));
        return allowed != null && banned != null ? new ItemStoragePolicy(slots.asInt(), nested.asByte() != 0, allowed, banned) : null;
    }

    private static List<Map<String, String>> descriptors(final Tag input) {
        if (!(input instanceof ListTag<?> values)) {
            return null;
        }
        final List<Map<String, String>> result = new ArrayList<>(values.size());
        for (final var value : values) {
            if (!(value instanceof CompoundTag descriptor)) {
                return null;
            }
            final Map<String, String> fields = new HashMap<>();
            for (final var field : descriptor.getValue().entrySet()) {
                if (!(field.getValue() instanceof StringTag text)) {
                    return null;
                }
                fields.put(field.getKey(), text.getValue());
            }
            result.add(fields);
        }
        return result;
    }

}
