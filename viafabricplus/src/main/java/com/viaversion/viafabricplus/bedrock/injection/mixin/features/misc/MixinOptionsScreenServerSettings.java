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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.misc;

import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.screen.form.BedrockServerSettings;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Native Bedrock requests the server settings form when its settings screen opens and shows the form as part of
 * that screen. The Java options screen requests it the same way and offers the received form as an extra row.
 */
@Mixin(OptionsScreen.class)
public abstract class MixinOptionsScreenServerSettings extends Screen {

    protected MixinOptionsScreenServerSettings(final Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToContents(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
    private void addServerSettings(final CallbackInfo ci, @Local final GridLayout.RowHelper rows) {
        // The layout survives resize. Append just the new row once the asynchronous reply arrives.
        BedrockServerSettings.open(this, button -> {
            rows.addChild(button, 2);
            this.addRenderableWidget(button);
            this.repositionElements();
        });
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void closeServerSettings(final CallbackInfo ci) {
        BedrockServerSettings.close(this);
    }

}
