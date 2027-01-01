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
package com.viaversion.viafabricplus.bedrock.settings.base;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.settings.base.BooleanSettingImpl;
import java.util.List;
import net.minecraft.network.chat.Component;

public final class FeelSetting extends BooleanSettingImpl {

    private static final List<String> ORIGINAL_NATIVE = List.of("native_lighting", "native_inventory_screens",
            "screen_animations", "bedrock_fonts", "native_name_tags", "native_sidebar", "allow_camera_shake",
            "native_mouse_sensitivity");
    private final FeelFeature feature;

    public FeelSetting(final FeelFeature feature) {
        super(feature.key(), Component.translatable("bedrock_settings.viafabricplus." + feature.key()), true);
        this.feature = feature;
    }

    public FeelFeature feature() {
        return this.feature;
    }

    @Override
    public void read(final JsonObject settings) {
        // Earlier versions stored only the nine individual values. Preserve a complete Java profile on upgrade.
        if (!settings.has(this.feature.key()) && Boolean.TRUE.equals(booleanValue(settings, "always_use_java_hand"))
                && ORIGINAL_NATIVE.stream().allMatch(key -> Boolean.FALSE.equals(booleanValue(settings, key)))) {
            this.setActive(false);
        } else {
            super.read(settings);
        }
    }

    private static Boolean booleanValue(final JsonObject settings, final String key) {
        final var value = settings.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : null;
    }

}
