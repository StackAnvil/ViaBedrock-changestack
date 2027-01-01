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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.libs.gson.JsonParser;

import java.util.List;
import java.util.function.Function;

/** Formats native names and lore after the item definition selects the ordinary name. */
public final class NativeItemHoverText {

    public static final String RETAINED_TEXT_TAG = "viabedrock:hover_text";
    public static final String SELECTED_TEXT_TAG = "viabedrock:selected_text";
    private static final int MAX_TEXT = 32768;

    private NativeItemHoverText() { }

    /** Null means the retained inputs require an unsupported native formatter branch. */
    public static String custom(final boolean empty, final CompoundTag data) {
        return custom(empty, data, null);
    }

    /** Additional stack fields are admitted only with their definition-owned description. */
    public static String custom(final boolean empty, final CompoundTag data, final Description description) {
        return describe(empty, data, description, null);
    }

    public static String describe(final boolean empty, final CompoundTag data, final Description description, final String ordinaryName) {
        if (empty) {
            return "";
        }
        if (data == null) {
            return null;
        }
        for (final String key : data.keySet()) {
            if (!key.equals("display") && !key.equals("minecraft:item_lock") && !key.equals("minecraft:keep_on_death")
                    && !(description != null && (key.equals("ench") || key.equals("customColor")))) {
                return null;
            }
        }
        if (data.contains("display") && !(data.get("display") instanceof CompoundTag)) {
            return null;
        }
        final CompoundTag display = data.get("display") instanceof CompoundTag value ? value : new CompoundTag();
        for (final String key : display.keySet()) {
            if (!key.equals("Name") && !key.equals("Lore")) {
                return null;
            }
        }
        final boolean custom = display.contains("Name");
        final String name = custom ? (display.get("Name") instanceof StringTag value ? value.getValue() : "") : ordinaryName;
        if (name == null || name.length() > MAX_TEXT) {
            return null;
        }
        final String color = description == null ? "§f" : description.nameColor();
        final String sections = description == null ? "" : description.beforeLore();
        if (color == null || sections == null || color.length() > 16 || sections.length() > MAX_TEXT) {
            return null;
        }
        final StringBuilder text = new StringBuilder(custom ? "§o" : "").append(color).append(name).append("§r").append(sections);
        if (text.length() > MAX_TEXT) {
            return null;
        }
        if (display.get("Lore") instanceof final ListTag<?> lore) {
            if (lore.size() > 256) {
                return null;
            }
            for (final var entry : lore.getValue()) {
                final String line =
                        entry instanceof final StringTag value
                                ? literalRawText(value.getValue())
                                : "";
                if (line == null || text.length() + line.length() + 5 > MAX_TEXT) {
                    return null;
                }
                text.append('\n').append("§5§o").append(line);
            }
        }
        return text.toString();
    }

    /**
     * Appends the native adventure-mode sections that follow lore. Each list holds the compiled name keys of its
     * resolved Blocks in native order. Null text stays unsupported and empty text stays empty.
     */
    public static String withBlockLists(final String text, final List<String> canBreak, final List<String> canPlace,
                                        final Function<String, String> translate) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        final StringBuilder result = new StringBuilder(text);
        appendBlockList(result, "item.canBreak", canBreak, translate);
        appendBlockList(result, "item.canPlace", canPlace, translate);
        return result.length() > MAX_TEXT ? null : result.toString();
    }

    private static void appendBlockList(final StringBuilder text, final String header, final List<String> blocks,
                                        final Function<String, String> translate) {
        if (blocks.isEmpty()) {
            return;
        }
        text.append("\n\n§7").append(translate.apply(header));
        for (final String block : blocks) {
            text.append("\n§8").append(translate.apply(block));
            if (text.length() > MAX_TEXT) {
                return;
            }
        }
        text.append("§r");
    }

    private static String literalRawText(final String value) {
        if (value.length() > MAX_TEXT) {
            return null;
        }
        if (!value.stripLeading().startsWith("{")) {
            return value;
        }
        try {
            final var parsed = JsonParser.parseString(value);
            if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("rawtext")) {
                return value;
            }
            final var raw = parsed.getAsJsonObject().get("rawtext");
            if (!raw.isJsonArray()) {
                return null;
            }
            final StringBuilder result = new StringBuilder();
            for (final var element : raw.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    return null;
                }
                final var component = element.getAsJsonObject();
                if (component.size() != 1
                        || !component.has("text")
                        || !component.get("text").isJsonPrimitive()
                        || !component.get("text").getAsJsonPrimitive().isString()) {
                    return null;
                }
                result.append(component.get("text").getAsString());
                if (result.length() > MAX_TEXT) {
                    return null;
                }
            }
            return result.toString();
        } catch (final RuntimeException malformed) {
            return value;
        }
    }

    /** Definition-owned name color and sections before lore, resolved against the current language. */
    public record Description(String nameColor, String beforeLore) { }

}
