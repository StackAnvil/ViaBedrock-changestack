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
package net.raphimc.viabedrock.api.model;

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.util.Key;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/** Native unfiltered name selection. The definition owns ordinary names and localization. */
public final class NativeItemNames {

    private NativeItemNames() { }

    /** Null selects the ordinary name; a present tag can select an empty custom name. */
    public static String customName(final CompoundTag data, final boolean writtenBook) {
        if (data == null) {
            return null;
        }
        final CompoundTag display = data.get("display") instanceof CompoundTag value ? value : null;
        if ((display == null || !display.contains("Name")) && (!writtenBook || !data.contains("title"))) {
            return null;
        }
        final String name = string(display, "Name");
        return writtenBook && name.isEmpty() ? string(data, "title") : name;
    }

    /** Registration, rather than stack count, controls whether the native item definition exists. */
    public static String primary(final boolean registered, final CompoundTag data, final boolean writtenBook,
                                 final Supplier<String> ordinaryName, final Function<String, String> translations,
                                 final BiFunction<String, List<String>, String> formatter) {
        if (!registered) {
            return "";
        }
        final String custom = customName(data, writtenBook);
        if (custom != null) {
            return custom;
        }
        return ordinary(data, ordinaryName, translations, formatter);
    }

    /** Definition-owned ordinary text, including its typed userdata append path. */
    public static String ordinary(final CompoundTag data, final Supplier<String> ordinaryName,
                                  final Function<String, String> translations, final BiFunction<String, List<String>, String> formatter) {
        final String name = ordinaryName.get();
        if (data == null || !(data.get("AppendCustomName") instanceof ByteTag append) || append.asByte() == 0) {
            return name;
        }
        final String group = string(data, "GroupName");
        if (!group.isEmpty()) {
            return name + translations.apply(group);
        }
        final String body = string(data, "BodyID");
        if (!body.isEmpty()) {
            final String first = string(data, "ColorID");
            final String second = string(data, "Color2ID");
            final List<String> arguments = !first.isEmpty() && !second.isEmpty()
                    ? List.of(translations.apply(first), translations.apply(second)) : List.of(translations.apply(first));
            return name + formatter.apply(body, arguments);
        }
        return name + string(data, "CustomName");
    }

    /** Preserve custom namespaces in definition-specific bundle descriptions. */
    public static String bundleEmptyDescription(final String identifier, final Function<String, String> translations) {
        final String key = "item." + Key.stripMinecraftNamespace(identifier) + ".empty.description";
        final String translated = translations.apply(key);
        return translated.equals(key) ? translations.apply("item.bundle.empty.description") : translated;
    }

    private static String string(final CompoundTag data, final String key) {
        return data != null && data.get(key) instanceof StringTag value ? value.getValue() : "";
    }

}
