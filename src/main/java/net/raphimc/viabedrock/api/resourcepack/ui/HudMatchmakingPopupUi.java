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
import com.viaversion.viaversion.libs.gson.JsonPrimitive;

import java.util.Map;

/**
 * The toast type 22 matchmaking popup in its keyboard and mouse form. The 1.26.60.5 toast data (0x140faa040) slides it
 * from (-4, -36) to (-4, 4) at the top right and back. The toast controller (0x14523dce0) shows the non-touch panel
 * unless touch is the input mode, with the F4 hint, the queue title and the elapsed queue time as the subtitle.
 */
public final class HudMatchmakingPopupUi extends HudFactoryUi {

    public HudMatchmakingPopupUi(final String title, final String timer, final Phase phase) {
        super("toast_factory", "matchmaking_popup", values(title, timer, phase));
    }

    @Override
    protected JsonUiProgram.Resolution resolution(final JsonUiProgram program, final String factoryName) {
        return program.resolveFactory("toast_screen.toast_screen_content", factoryName, this);
    }

    private static Map<String, JsonElement> values(final String title, final String timer, final Phase phase) {
        final boolean in = phase == Phase.IN;
        return Map.ofEntries(
                Map.entry("$toast_offset", vector(-4, 4)),
                Map.entry("$transition_time", new JsonPrimitive(in ? 0.5 : 0.4)),
                Map.entry("$anim_event_name", new JsonPrimitive(in ? "toast_animation_in_finished" : "toast_animation_out_finished")),
                Map.entry("$popup_distance_from", in ? vector(-4, -36) : vector(-4, 4)),
                Map.entry("$popup_distance_to", in ? vector(-4, 4) : vector(-4, -36)),
                Map.entry("#toast_title", new JsonPrimitive(title)),
                Map.entry("#toast_subtitle", new JsonPrimitive(timer)),
                Map.entry("#matchmaking_non_touch_visible", new JsonPrimitive(true)),
                Map.entry("#matchmaking_touch_collapsed_visible", new JsonPrimitive(false)),
                Map.entry("#matchmaking_touch_expanded_visible", new JsonPrimitive(false)),
                Map.entry("#gesture_control_enabled", new JsonPrimitive(false)),
                Map.entry("#is_using_gamepad", new JsonPrimitive(false)),
                Map.entry("#keyboard_helper_visible", new JsonPrimitive(true)),
                Map.entry("#button_glyph", new JsonPrimitive("")));
    }

    private static JsonArray vector(final int x, final int y) {
        final JsonArray vector = new JsonArray();
        vector.add(x);
        vector.add(y);
        return vector;
    }

}
