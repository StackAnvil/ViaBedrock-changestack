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

import com.viaversion.viafabricplus.api.settings.base.BooleanSetting;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/**
 * Switches a fixed set of presentation settings together. The preset is not stored: it is
 * derived from the settings, so a manual change to one of them shows as a custom mix.
 */
public enum FeelPreset {

    BEDROCK, JAVA;

    public void apply(final List<Choice> choices) {
        for (final Choice choice : choices) {
            choice.setting().setActive(choice.value(this));
        }
    }

    /** Returns the preset that every choice matches, or null for a custom mix. */
    public static FeelPreset current(final List<Choice> choices) {
        for (final FeelPreset preset : values()) {
            if (choices.stream().allMatch(choice -> choice.setting().isActive() == choice.value(preset))) {
                return preset;
            }
        }
        return null;
    }

    /** Applies the other preset, or the Bedrock feel when the settings form a custom mix. */
    public static void applyNext(final List<Choice> choices) {
        final FeelPreset current = current(choices);
        (current == BEDROCK ? JAVA : BEDROCK).apply(choices);
    }

    public static Component component(final FeelPreset preset) {
        final String key = preset == null ? "custom" : preset.name().toLowerCase(Locale.ROOT);
        return Component.translatable("bedrock_settings.viafabricplus.feel_preset." + key);
    }

    /** A setting that the presets switch, with its value in the Bedrock feel. */
    public record Choice(BooleanSetting setting, boolean bedrockValue) {

        boolean value(final FeelPreset preset) {
            return preset == BEDROCK ? this.bedrockValue : !this.bedrockValue;
        }
    }

}
