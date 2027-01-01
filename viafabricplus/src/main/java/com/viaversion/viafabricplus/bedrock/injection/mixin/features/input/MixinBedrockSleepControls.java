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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.input;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.BedrockBedtimeNotice;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InBedChatScreen.class)
public abstract class MixinBedrockSleepControls extends ChatScreen {

    @Shadow
    private Button leaveBedButton;

    @Unique
    private boolean bedrockFading;

    protected MixinBedrockSleepControls() {
        super("", false);
    }

    @Unique
    private LocalPlayer bedrockSleeper() {
        final var player = this.minecraft.player;
        if (player == null || !player.isSleeping() || !BedrockInputPermissions.isBedrockConnection()
                || !FeelFeature.NATIVE_SLEEP_CONTROLS.enabled()) {
            return null;
        }
        return player;
    }

    @Inject(method = "init", at = @At("TAIL"), require = 1)
    private void initBedrockWakeButton(final CallbackInfo ci) {
        this.updateBedrockWakeButton();
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (this.bedrockSleeper() != null) {
            BedrockBedtimeNotice.draw(this.minecraft, graphics, this.width, this.height);
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.updateBedrockWakeButton();
    }

    @Unique
    private void updateBedrockWakeButton() {
        final LocalPlayer player = this.bedrockSleeper();
        if (player == null && !this.bedrockFading) {
            return;
        }
        // The native button fades in after the first second in bed.
        final float progress = player == null ? 1F : Math.clamp((player.getSleepTimer() - 20) / 24F, 0F, 1F);
        this.bedrockFading = progress < 1F;
        this.leaveBedButton.setVisible(progress > 0);
        this.leaveBedButton.setAlpha(progress * progress);
    }

    @Inject(method = "sendWakeUp", at = @At("HEAD"), cancellable = true, require = 1)
    private void waitForBedrockWakeControls(final CallbackInfo ci) {
        // Escape and clicks become effective partway through the fade.
        final LocalPlayer player = this.bedrockSleeper();
        if (player != null && player.getSleepTimer() < 32) {
            ci.cancel();
        }
    }

    @Inject(method = "sendWakeUp", at = @At("RETURN"), require = 1)
    private void leaveBedAfterRequest(final CallbackInfo ci) {
        final LocalPlayer player = this.bedrockSleeper();
        if (player != null) {
            // Complete the exit before the next prediction can report another sleeping frame.
            // The pointer motion that selected Leave Bed belongs to the screen, not the next look input.
            final var mouse = (BedrockSleepMouseAccess) this.minecraft.mouseHandler;
            mouse.viaFabricPlusBedrock$setAccumulatedDX(0D);
            mouse.viaFabricPlusBedrock$setAccumulatedDY(0D);
            player.stopSleepInBed(false, false);
        }
    }

}
