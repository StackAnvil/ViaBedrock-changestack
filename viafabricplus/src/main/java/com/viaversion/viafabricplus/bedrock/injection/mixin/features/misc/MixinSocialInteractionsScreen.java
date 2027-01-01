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

import com.viaversion.viafabricplus.bedrock.features.global.BedrockPlayerNames;
import com.viaversion.viafabricplus.bedrock.screen.BedrockPlayerPermissionsScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SocialInteractionsScreen.class)
public abstract class MixinSocialInteractionsScreen extends Screen {

    @Shadow
    @Final
    private StringWidget titleWidget;
    // Identify this panel across reinitialization without retaining the screen on the connection.
    @Unique
    private final Object bedrockPermissionPanel = new Object();
    @Unique
    private Button bedrockPermissions;

    protected MixinSocialInteractionsScreen(final Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void addBedrockPermissions(final CallbackInfo ci) {
        if (!BedrockPlayerNames.isBedrockConnection() || this.minecraft.getConnection() == null) {
            return;
        }
        this.bedrockPermissions = this.addRenderableWidget(Button.builder(
                Component.translatable("permissions.viafabricplus.button"),
                _ -> BedrockPlayerPermissionsScreen.open(this, this.bedrockPermissionPanel)).bounds(this.width - 84, 2, 80, 17).build());
    }

    @Inject(method = "repositionElements", at = @At("HEAD"))
    private void repositionBedrockPermissions(final CallbackInfo ci) {
        if (!BedrockPlayerNames.isBedrockConnection() || this.minecraft.getConnection() == null) {
            return;
        }
        this.titleWidget.setMaxWidth(Math.max(1, this.width - 176));
        if (this.bedrockPermissions != null) {
            this.bedrockPermissions.setX(this.width - 84);
        }
    }

}
