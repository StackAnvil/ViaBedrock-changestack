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

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenKeys;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenStages;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenUpdates;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenViewHolder;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.LoadingDotsText;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DeathScreen.class)
public abstract class MixinBedrockRespawnScreen extends Screen {

    @Shadow
    private int delayTicker;
    @Unique
    private int bedrockDelay;

    protected MixinBedrockRespawnScreen(final Component title) {
        super(title);
    }

    @WrapOperation(method = "lambda$init$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;respawn()V"))
    private void requestRespawn(final LocalPlayer player, final Operation<Void> original) {
        if (!BedrockDeathScreenUpdates.requestRespawn(player, (DeathScreen) (Object) this)) {
            original.call(player);
        }
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void rememberStage(final CallbackInfo ci) {
        this.bedrockDelay = this.delayTicker;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void arrangeControls(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        final var screen = (DeathScreen) (Object) this;
        BedrockDeathScreenStages.arrange(screen, this.bedrockDelay, BedrockDeathScreenUpdates.respawning(screen));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void updateControls(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        final var screen = (DeathScreen) (Object) this;
        BedrockDeathScreenStages.update(screen, BedrockDeathScreenUpdates.respawning(screen));
    }

    /** Non-hardcore worlds replace Java's title-screen action with the native game menu. */
    @Inject(method = "lambda$init$1", at = @At("HEAD"), cancellable = true)
    private void openGameMenu(final Button button, final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        final var screen = (DeathScreen) (Object) this;
        if (BedrockDeathScreenUpdates.respawning(screen)) {
            ci.cancel();
        } else if (!((DeathScreenAccess) this).bedrockDeathHardcore()) {
            this.bedrockOpenGameMenu();
            ci.cancel();
        }
    }

    @Inject(method = "visitText", at = @At("HEAD"), cancellable = true)
    private void hideMessage(final ActiveTextCollector output, final CallbackInfo ci) {
        if (BedrockInputPermissions.isBedrockConnection() && !BedrockDeathScreenStages.messageShown(
                (DeathScreen) (Object) this, BedrockDeathScreenUpdates.respawning((DeathScreen) (Object) this))) {
            ci.cancel();
        }
    }

    /** Bedrock's death screen has no score line. */
    @WrapWithCondition(method = "visitText", at = @At(value = "INVOKE", ordinal = 2, target =
            "Lnet/minecraft/client/gui/ActiveTextCollector;accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/network/chat/Component;)V"))
    private boolean showScore(final ActiveTextCollector output, final TextAlignment alignment, final int x, final int y,
                              final Component score) {
        return !BedrockInputPermissions.isBedrockConnection();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void renderProgress(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        final var screen = (DeathScreen) (Object) this;
        if (!BedrockInputPermissions.isBedrockConnection() || !BedrockDeathScreenUpdates.loading(screen)) {
            return;
        }
        graphics.centeredText(this.font, LoadingDotsText.get(Util.getMillis()), this.width / 2, this.height - 64, 0xFF808080);
        graphics.centeredText(this.font, BedrockDeathScreenStages.progress(screen), this.width / 2, this.height - 52, -1);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void openGameMenuWithMouse(final MouseButtonEvent event, final boolean doubleClick,
                                       final CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == BedrockDeathScreenStages.GAME_MENU_MOUSE_BUTTON
                && BedrockInputPermissions.isBedrockConnection() && this.bedrockOpenGameMenu()) {
            cir.setReturnValue(true);
        }
    }

    @Override
    public void removed() {
        ((BedrockDeathScreenViewHolder) this).viaFabricPlusBedrock$hideView();
        super.removed();
        if (BedrockInputPermissions.isBedrockConnection()) {
            BedrockDeathScreenKeys.closed();
        }
    }

    @Override
    public boolean keyPressed(final KeyEvent event) {
        if (event.isEscape() && BedrockInputPermissions.isBedrockConnection() && this.bedrockOpenGameMenu()) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Unique
    private boolean bedrockOpenGameMenu() {
        if (!BedrockDeathScreenUpdates.openGameMenu((DeathScreen) (Object) this)) {
            return false;
        }
        this.minecraft.gui.setScreen(new PauseScreen(true));
        return true;
    }

}
