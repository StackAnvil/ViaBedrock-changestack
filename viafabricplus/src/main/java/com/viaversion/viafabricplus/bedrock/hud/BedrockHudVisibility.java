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
package com.viaversion.viafabricplus.bedrock.hud;

import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.raphimc.viabedrock.api.model.HudVisibilityState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;

/** Connection-scoped server restrictions leave local visibility settings intact. */
public final class BedrockHudVisibility {

    private static HudVisibilityState state = HudVisibilityState.DEFAULT;

    private BedrockHudVisibility() {
    }

    public static HudVisibilityState current() {
        return state;
    }

    public static void accept(final HudVisibilityState snapshot) {
        state = snapshot;
    }

    public static boolean hidden(final HudElement element) {
        return state.hides(element);
    }

    /** An ignored vanilla control does not hide a replacement using the same renderer elsewhere. */
    public static boolean hiddenDefault(final HudElement element) {
        if (hidden(element)) {
            return true;
        }
        if (element == HudElement.PaperDoll) {
            return ignored("hud.hud_player_renderer");
        }
        if (element == HudElement.StatusEffects) {
            return FeelFeature.NATIVE_STATUS_EFFECTS.enabled() && ignored("hud.mob_effects_renderer");
        }
        if (!FeelFeature.NATIVE_HOTBAR.enabled()) {
            return false;
        }
        return switch (element) {
            case Armor -> ignored("hud.armor_renderer");
            case Health -> ignored("hud.heart_renderer");
            case Hunger -> ignored("hud.hunger_renderer");
            case AirBubbles -> ignored("hud.bubbles_renderer");
            case HorseHealth -> ignored("hud.horse_heart_renderer");
            case ItemText -> ignored("hud.item_name_text");
            default -> false;
        };
    }

    public static boolean hiddenLevel() {
        return hidden(HudElement.ProgressBar) || FeelFeature.NATIVE_HOTBAR.enabled() && ignored("hud.progress_text_label");
    }

    private static boolean ignored(final String control) {
        final var program = BedrockUiContext.currentProgram();
        try {
            return program != null && program.ignores(control);
        } catch (final IllegalArgumentException _) {
            return false;
        }
    }

    public static void clear() {
        state = HudVisibilityState.DEFAULT;
        BedrockMobEffects.clear();
    }

}
