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

import com.mojang.authlib.GameProfile;
import com.viaversion.viafabricplus.bedrock.features.global.BedrockPlayerNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.social.SocialInteractionsPlayerList;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SocialInteractionsPlayerList.class)
public abstract class MixinSocialInteractionsPlayerList {

    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    @Final
    private SocialInteractionsScreen interactionsScreen;
    @Unique
    private boolean rosterRefreshPending;

    // Offline Java profiles retain only the invisible UUID after the Bedrock roster entry leaves.
    @ModifyVariable(method = "updatePlayerList", at = @At("HEAD"), argsOnly = true)
    private boolean includeOfflineProfiles(final boolean includeOffline) {
        return includeOffline && !BedrockPlayerNames.isBedrockConnection();
    }

    @Inject(method = "countAllPlayersExceptMe", at = @At("HEAD"), cancellable = true)
    private void countConnectedPlayers(final CallbackInfoReturnable<Integer> cir) {
        final var connection = this.minecraft.getConnection();
        if (connection != null && BedrockPlayerNames.isBedrockConnection()) {
            cir.setReturnValue((int) connection.getOnlinePlayerIds().stream().filter(id -> !this.minecraft.isLocalPlayer(id)).count());
        }
    }

    // Java announces additions before applying the display name and removals before deleting the profile.
    @Inject(method = {"addPlayer", "removePlayer"}, at = @At("HEAD"), cancellable = true)
    private void refreshAfterRosterUpdate(final CallbackInfo ci) {
        if (!BedrockPlayerNames.isBedrockConnection()) {
            return;
        }
        ci.cancel();
        if (!this.rosterRefreshPending) {
            this.rosterRefreshPending = true;
            this.minecraft.schedule(() -> {
                this.rosterRefreshPending = false;
                if (this.minecraft.gui.screen() == this.interactionsScreen) {
                    this.interactionsScreen.refreshLists();
                }
            });
        }
    }

    /** Rows, the search filter and players known only from the chat log all read the profile name. */
    @Redirect(method = {"makePlayerEntry", "addPlayer", "lambda$updatePlayersFromChatLog$1"}, at = @At(value = "INVOKE", target = "Lcom/mojang/authlib/GameProfile;name()Ljava/lang/String;", remap = false))
    private String showBedrockName(final GameProfile profile) {
        return BedrockPlayerNames.visibleName(profile);
    }

}
