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

import net.pistonmaster.stackanvil.hud.ToastQueue.Phase;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;

import java.util.Map;

/**
 * Resolves the recipe_unlocked popup that the 1.26.60.5 client creates for toast type 13. The toast constructor
 * (0x140fa9f88) selects the recipe_unlocked control and a 34 px offset, so the controller (0x1452403c0) slides the
 * popup 34 px down over 0.5 s and back up over 0.4 s. The icon binding takes the current entry's result item.
 * <p>
 * The first line is the recipe toast title, or "+N more recipes" on the entry after the 30 cycled ones
 * (0x145290380). The second line names the station for the current result.
 */
public final class HudRecipeToastUi extends HudFactoryUi {

    private final String item;

    public HudRecipeToastUi(final String title, final String description, final String longestText, final String item, final Phase phase) {
        super("toast_factory", "recipe_unlocked", values(title, description, longestText, phase));
        this.item = item;
    }

    @Override
    protected JsonUiProgram.Resolution resolution(final JsonUiProgram program, final String factoryName) {
        return program.resolveFactory("toast_screen.toast_screen_content", factoryName, this);
    }

    @Override
    public void decorate(final JsonObject node, final JsonObject control, final Map<String, JsonElement> resolved, final Scope scope) {
        if ("inventory_item_renderer".equals(JsonUiProgram.string(node, "renderer"))) {
            node.addProperty("item", this.item);
        }
    }

    private static Map<String, JsonElement> values(final String title, final String description, final String longestText, final Phase phase) {
        final boolean in = phase == Phase.IN;
        return Map.ofEntries(
                Map.entry("$toast_offset", vector(0, 34)),
                Map.entry("$transition_time", new JsonPrimitive(in ? 0.5 : 0.4)),
                Map.entry("$anim_event_name", new JsonPrimitive(in ? "toast_animation_in_finished" : "toast_animation_out_finished")),
                Map.entry("$popup_distance_from", in ? vector(0, 0) : vector(0, 34)),
                Map.entry("$popup_distance_to", in ? vector(0, 34) : vector(0, 0)),
                Map.entry("$popup_alpha_from", new JsonPrimitive(in ? 0 : 1)),
                Map.entry("$popup_alpha_to", new JsonPrimitive(in ? 1 : 0)),
                Map.entry("$popup_background_alpha_from", new JsonPrimitive(0)),
                Map.entry("$popup_background_alpha_to", new JsonPrimitive(0)),
                Map.entry("#toast_title", new JsonPrimitive(title)),
                Map.entry("#toast_second_line", new JsonPrimitive(description)),
                Map.entry("#longest_text", new JsonPrimitive(longestText)),
                Map.entry("#recipe_unlocked", new JsonPrimitive(0)));
    }

    private static JsonArray vector(final int x, final int y) {
        final JsonArray vector = new JsonArray();
        vector.add(x);
        vector.add(y);
        return vector;
    }

}
