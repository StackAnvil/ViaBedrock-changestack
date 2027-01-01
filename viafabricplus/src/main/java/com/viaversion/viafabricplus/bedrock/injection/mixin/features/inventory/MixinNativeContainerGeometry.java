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

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.screen.container.BedrockNativeContainerScreen;
import com.viaversion.viafabricplus.bedrock.screen.container.BedrockNativeContainers;
import com.viaversion.viafabricplus.bedrock.screen.container.CursorPressPayload;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class MixinNativeContainerGeometry {

    @Shadow
    private SlotWidget lastClickSlotWidget;
    @Unique
    private boolean bedrockCursorPressed;

    @Inject(method = "setupQuickCrafting", at = @At("TAIL"))
    private void beginCursorPress(final boolean left, final boolean right, final boolean clone,
                                  final int button, final CallbackInfo ci) {
        final var screen = (AbstractContainerScreen<?>) (Object) this;
        if (screen instanceof BedrockNativeContainerScreen || this.lastClickSlotWidget == null || clone
                || !left && !right || !ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST)) {
            return;
        }
        CursorPressPayload.send(screen.getMenu().containerId, true);
        this.bedrockCursorPressed = true;
    }

    @Inject(method = "mouseReleased", at = @At("RETURN"))
    private void endCursorPress(final MouseButtonEvent event, final CallbackInfoReturnable<Boolean> cir) {
        this.releaseBedrockCursor();
    }

    @Unique
    private void releaseBedrockCursor() {
        if (!this.bedrockCursorPressed) {
            return;
        }
        this.bedrockCursorPressed = false;
        CursorPressPayload.send(((AbstractContainerScreen<?>) (Object) this).getMenu().containerId, false);
    }

    @Inject(method = "removed", at = @At("HEAD"), cancellable = true)
    private void retainPresentedMenu(final CallbackInfo ci) {
        this.releaseBedrockCursor();
        if (BedrockNativeContainers.replacing(((AbstractContainerScreen<?>) (Object) this).getMenu())) {
            ci.cancel();
        }
    }

}
