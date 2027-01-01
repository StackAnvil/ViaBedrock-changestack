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
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;

import java.util.Map;

public final class HudPopupUi extends HudFactoryUi {

    public HudPopupUi(final String text, final boolean jukebox, final boolean survival) {
        super("item_text_factory", jukebox ? "jukebox_text" : "item_text", Map.of(
                "#item_name_text_offset", itemNameOffset(),
                "#hud_visible_centered", new JsonPrimitive(true),
                jukebox ? "#jukebox_text" : "#item_text", new JsonPrimitive(text),
                "$localize", new JsonPrimitive(jukebox),
                "$show_text_background", new JsonPrimitive(true),
                "$item_text_background_alpha", new JsonPrimitive(0.6),
                "$show_survival_padding", new JsonPrimitive(survival),
                "#show_survival_ui", new JsonPrimitive(survival),
                "$wait_duration", new JsonPrimitive(jukebox ? 1F : 0.04F * text.codePointCount(0, text.length()))));
    }

    public HudPopupUi(final String tip) {
        super("hud_tip_text_factory", "", Map.of("#tip_text", new JsonPrimitive(tip)));
    }

    private static JsonArray itemNameOffset() {
        final JsonArray offset = new JsonArray();
        offset.add(0);
        offset.add(-14);
        return offset;
    }

}
