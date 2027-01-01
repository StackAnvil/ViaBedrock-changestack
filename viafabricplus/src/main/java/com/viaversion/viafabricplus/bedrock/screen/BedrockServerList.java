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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viafabricplus.bedrock.screen.impl.realms.BedrockRealmsScreen;

import com.viaversion.viafabricplus.screen.base.VFPScreen;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Bedrock destinations that open a server browser before connecting. */
public enum BedrockServerList {

    REALMS(BedrockRealmsScreen.TITLE, true, BedrockRealmsScreen::new),
    LAN(Component.translatable("bedrock_lan.viafabricplus.button"), false, BedrockLanScreen::new),
    FEATURED(Component.translatable("bedrock_servers.viafabricplus.button"), false, BedrockServersScreen::new);

    private final Component title;
    private final boolean requiresAccount;
    private final Supplier<? extends VFPScreen> screen;

    BedrockServerList(final Component title, final boolean requiresAccount, final Supplier<? extends VFPScreen> screen) {
        this.title = title;
        this.requiresAccount = requiresAccount;
        this.screen = screen;
    }

    public Button createButton(final Screen parent, final boolean accountPresent, final boolean connected) {
        final Button.Builder builder = Button.builder(this.title, _ -> this.screen.get().open(parent));
        if (this.requiresAccount && !accountPresent) {
            builder.tooltip(Tooltip.create(Component.translatable("bedrock_realms.viafabricplus.warning")));
        }
        final Button button = builder.build();
        button.active = !connected && (!this.requiresAccount || accountPresent);
        return button;
    }

}
