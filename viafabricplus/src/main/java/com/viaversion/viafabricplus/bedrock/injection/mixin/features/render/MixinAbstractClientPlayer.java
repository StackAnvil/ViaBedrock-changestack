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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockRenderingMetadata;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class MixinAbstractClientPlayer {

    @Shadow
    private PlayerInfo playerInfo;

    @Inject(method = "getPlayerInfo", at = @At("HEAD"))
    private void refreshBedrockProfile(final CallbackInfoReturnable<PlayerInfo> cir) {
        if (!BedrockRenderingMetadata.active()
                && !ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST)) {
            return;
        }
        // Bedrock can replace a profile without replacing its live player entity.
        final var connection = Minecraft.getInstance().getConnection();
        this.playerInfo = connection == null ? null : connection.getPlayerInfo(((AbstractClientPlayer) (Object) this).getUUID());
    }

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void bedrockSkin(final CallbackInfoReturnable<PlayerSkin> cir) {
        final AbstractClientPlayer player = (AbstractClientPlayer) (Object) this;
        cir.setReturnValue(BedrockPlayerSkins.skin(player.getUUID(), cir.getReturnValue()));
    }

}
