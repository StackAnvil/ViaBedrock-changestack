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
package com.viaversion.viafabricplus.bedrock.screen.form;

import net.pistonmaster.stackanvil.forms.CustomFormState;
import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;

/** Edits local input state through the same core resolver used by direct and proxy connections. */
final class BedrockCustomFormState extends CustomFormState implements NativeUiController.Inputs {

    private final ServerFormUi resolver;
    private final JsonObject form;

    BedrockCustomFormState(final ServerFormUi resolver, final JsonObject form, final JsonObject scene) {
        super(form.toString(), scene.toString());
        this.resolver = resolver;
        this.form = form.deepCopy();
    }

    BedrockFormScene scene() {
        final var resolved = this.resolver.resolve(this.form, this.array(this.values().toString()), this.expanded());
        if (resolved == null) {
            throw new IllegalArgumentException("Unsupported custom form state");
        }
        return BedrockFormScene.parse(resolved.toString());
    }

    private JsonArray array(final String json) {
        return JsonParser.parseString(json).getAsJsonArray();
    }

    CompoundTag response() {
        final JsonArray validated = this.array(this.responseValues().toString());
        final CompoundTag payload = new CompoundTag();
        int slot = 0;
        for (int index = 0; index < validated.size(); index++) {
            final var value = validated.get(index);
            final String key = String.valueOf(slot++);
            if (value.isJsonNull()) {
                continue;
            }
            switch (this.type(index)) {
                case "multiselect" -> {
                    // The dialog host reserves a caption followed by one checkbox per option.
                    final int count = this.form.getAsJsonArray("content").get(index).getAsJsonObject().getAsJsonArray("options").size();
                    final boolean[] checked = new boolean[count];
                    for (final var selection : value.getAsJsonArray()) {
                        checked[selection.getAsInt()] = true;
                    }
                    for (final boolean selected : checked) {
                        payload.putBoolean(String.valueOf(slot++), selected);
                    }
                }
                case "toggle" -> payload.putBoolean(key, value.getAsBoolean());
                case "slider" -> payload.putFloat(key, value.getAsFloat());
                case "dropdown", "step_slider", "input" -> payload.putString(key, value.getAsString());
                default -> throw new IllegalArgumentException("Unsupported custom form response");
            }
        }
        return payload;
    }

}
