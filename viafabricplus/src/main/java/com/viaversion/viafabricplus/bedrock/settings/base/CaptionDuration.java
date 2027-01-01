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

import com.viaversion.viafabricplus.api.settings.base.EnumSetting;
import java.util.Locale;
import net.minecraft.network.chat.Component;

public enum CaptionDuration implements EnumSetting.EnumValue {

    ONE_SECOND(1000), ONE_AND_A_HALF_SECONDS(1500), TWO_SECONDS(2000), TWO_AND_A_HALF_SECONDS(2500),
    THREE_SECONDS(3000), THREE_AND_A_HALF_SECONDS(3500), FOUR_SECONDS(4000);

    private final int millis;

    CaptionDuration(final int millis) {
        this.millis = millis;
    }

    public int millis() {
        return this.millis;
    }

    @Override
    public Component component() {
        return Component.translatable("bedrock_settings.viafabricplus.caption_duration.seconds",
                String.format(Locale.ROOT, "%.1f", this.millis / 1000F));
    }

}
