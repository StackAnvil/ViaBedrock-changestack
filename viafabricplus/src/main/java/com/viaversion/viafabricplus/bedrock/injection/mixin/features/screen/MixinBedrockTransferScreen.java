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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.screen.BedrockTransferScreen;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public abstract class MixinBedrockTransferScreen extends Screen {

    @Unique
    private final BedrockTransferScreen bedrockTransfer = BedrockTransferScreen.current();
    @Unique
    private Button bedrockCancel;

    protected MixinBedrockTransferScreen(final Component title) {
        super(title);
    }

    @ModifyExpressionValue(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/Button$Builder;build()Lnet/minecraft/client/gui/components/Button;"))
    private Button configureTransferCancel(final Button button) {
        if (this.bedrockTransfer != null) {
            this.bedrockCancel = button;
            final String label = this.bedrockTransfer.options().cancelText();
            if (label != null) {
                button.setMessage(Component.literal(label));
            }
            button.setVisible(this.bedrockTransfer.showCancel(System.nanoTime()));
        }
        return button;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void updateTransferCancel(final CallbackInfo ci) {
        if (this.bedrockCancel != null) {
            this.bedrockCancel.setVisible(this.bedrockTransfer.showCancel(System.nanoTime()));
        }
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
    private void drawTransferStatus(final GuiGraphicsExtractor graphics, final Font font, final Component status,
                                    final int x, final int y, final int color, final Operation<Void> original) {
        if (this.bedrockTransfer == null) {
            original.call(graphics, font, status, x, y, color);
            return;
        }
        final var options = this.bedrockTransfer.options();
        if (options.title() != null && !Boolean.FALSE.equals(options.titleVisible())) {
            graphics.centeredText(font, font.plainSubstrByWidth(options.title(), this.width - 16), x, y - 16, color);
        }
        if (!Boolean.FALSE.equals(options.bodyVisible())) {
            final Component body = options.body() == null ? status : Component.literal(font.plainSubstrByWidth(options.body(), this.width - 16));
            original.call(graphics, font, body, x, y, color);
        }
    }

}
