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
import com.viaversion.viafabricplus.bedrock.appearance.BedrockSkinChange;
import com.viaversion.viafabricplus.bedrock.screen.BedrockDressingRoomScreen;
import com.viaversion.viafabricplus.bedrock.screen.BedrockPausePreview;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Native Bedrock opens the Dressing Room from its pause menu. Offer the same entry while the
 * connection accepts live skin changes, so a new skin applies without leaving the world.
 */
@Mixin(PauseScreen.class)
public abstract class MixinPauseScreenDressingRoom extends Screen {

    protected MixinPauseScreenDressingRoom(final Component title) {
        super(title);
    }

    @Inject(method = "createPauseMenu", at = @At(value = "INVOKE", target = "Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V"))
    private void addDressingRoom(final CallbackInfo ci, @Local final GridLayout.RowHelper rows) {
        if (!BedrockSkinChange.available()) {
            return;
        }
        rows.addChild(Button.builder(BedrockDressingRoomScreen.TITLE, _ -> new BedrockDressingRoomScreen().open(this)).width(204).build(), 2);
    }

    @Inject(method = "createPauseMenu", at = @At("TAIL"))
    private void addPlayerPreview(final CallbackInfo ci) {
        final var preview = BedrockPausePreview.create(this.minecraft, this.width, this.height);
        if (preview != null) {
            this.addRenderableWidget(preview);
        }
    }

}
