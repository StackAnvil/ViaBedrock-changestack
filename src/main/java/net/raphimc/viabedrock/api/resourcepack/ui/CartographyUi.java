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

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bindings of the vanilla cartography screen. The native controller keeps one mode and derives each mode flag from it
 * (lambdas 0x1474d30a0 to 0x1474d3160). Its description lambda (0x1474d2ef0) maps the same mode to a text key.
 */
public final class CartographyUi {

    public static final int NONE = 0;
    public static final int RENAME = 1;
    public static final int BASIC_MAP = 2;
    public static final int LOCATOR_MAP = 3;
    public static final int EXTEND = 4;
    public static final int CLONE = 5;
    public static final int LOCKED = 6;

    private static final List<String> MODES = List.of("#is_none_mode", "#is_rename_mode", "#is_basic_map_mode",
            "#is_locator_map_mode", "#is_extend_mode", "#is_clone_mode", "#is_locked_mode");
    private static final List<String> DESCRIPTIONS = List.of("", "map.rename", "map.basicMap", "map.locatorMap",
            "map.extendAndClear", "map.clone", "map.lock");

    private CartographyUi() { }

    static Map<String, JsonElement> bindings(final List<Integer> data) {
        ContainerUi.Kind.CARTOGRAPHY.validateData(data);
        final int mode = data.getFirst();
        if (mode < NONE || mode > LOCKED) {
            throw new IllegalArgumentException("Unsupported cartography mode");
        }
        final Map<String, JsonElement> bindings = new HashMap<>();
        for (int index = 0; index < MODES.size(); index++) {
            bindings.put(MODES.get(index), new JsonPrimitive(index == mode));
        }
        bindings.put("#output_description", new JsonPrimitive(DESCRIPTIONS.get(mode)));
        // Native shows a name stored by the model (0x1474d2dd0); the screen data carries no text, so it stays empty.
        bindings.put("#text_box_placeholder_name", new JsonPrimitive(""));
        return bindings;
    }

}
