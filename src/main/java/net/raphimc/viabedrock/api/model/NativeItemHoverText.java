/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.libs.gson.JsonParser;

/** The executed native custom-name/lore branch, without guessed default item localization. */
public final class NativeItemHoverText {

    private static final int MAX_TEXT = 32768;

    private NativeItemHoverText() { }

    /** Null means the retained inputs require an unsupported native formatter branch. */
    public static String custom(final boolean empty, final CompoundTag data) {
        if (empty) {
            return "";
        }
        if (data == null) {
            return null;
        }
        for (final String key : data.keySet()) {
            if (!key.equals("display") && !key.equals("minecraft:item_lock")) {
                return null;
            }
        }
        if (!(data.get("display") instanceof final CompoundTag display)
                || !display.contains("Name")
                || display.contains("FilteredName")) {
            return null;
        }
        for (final String key : display.keySet()) {
            if (!key.equals("Name") && !key.equals("Lore")) {
                return null;
            }
        }
        final String name =
                display.get("Name") instanceof final StringTag value ? value.getValue() : "";
        if (name.length() > MAX_TEXT) {
            return null;
        }
        final StringBuilder text = new StringBuilder("§o§f").append(name).append("§r");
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

}
