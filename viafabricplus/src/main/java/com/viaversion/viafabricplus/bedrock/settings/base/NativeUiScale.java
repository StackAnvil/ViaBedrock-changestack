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
import net.minecraft.network.chat.Component;

/** Follow Java GUI Scale unless the player selects a Bedrock desktop offset. */
public enum NativeUiScale implements EnumSetting.EnumValue {

    DEFAULT(0), SMALLER(-1), SMALLER_TWO(-2), SMALLER_THREE(-3), SMALLEST(-4), NATIVE(0);

    private final int offset;

    NativeUiScale(final int offset) {
        this.offset = offset;
    }

    public int offset() {
        return this.offset;
    }

    @Override
    public Component component() {
        return switch (this) {
            case DEFAULT -> Component.translatable("bedrock_settings.viafabricplus.native_ui_scale.default");
            case NATIVE -> Component.translatable("bedrock_settings.viafabricplus.native_ui_scale.native");
            default -> Component.literal(Integer.toString(this.offset));
        };
    }

}
