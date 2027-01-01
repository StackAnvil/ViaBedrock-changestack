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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.inventory;

import com.viaversion.viafabricplus.bedrock.screen.container.BedrockNativeContainers;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class MixinNativeContainerScreenAdmission {

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void deferPlayerInventory(final Screen screen, final CallbackInfo ci) {
        if (!BedrockNativeContainers.admitPlayerScreen(screen)) {
            ci.cancel();
        }
    }

    @Inject(method = "setScreen", at = @At("RETURN"))
    private void playerInventoryLifecycle(final Screen screen, final CallbackInfo ci) {
        BedrockNativeContainers.playerScreenInstalled();
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/MouseHandler;resyncMousePosition()V", shift = At.Shift.AFTER))
    private void initialPointer(final Screen screen, final CallbackInfo ci) {
        BedrockNativeContainers.screenInstalled(screen);
    }

}
