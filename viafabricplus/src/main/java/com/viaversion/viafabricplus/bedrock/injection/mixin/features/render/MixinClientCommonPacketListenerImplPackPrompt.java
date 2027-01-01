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

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.http.ResourcePackHttpServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class MixinClientCommonPacketListenerImplPackPrompt {

    /**
     * ViaBedrock serves only the packs that the player chose to download, plus cached and built-in packs. The Bedrock
     * download dialog already asked, so Java does not prompt again. A server set to Disabled still declines.
     */
    @ModifyVariable(method = "handleResourcePackPush", at = @At("STORE"))
    private ServerData.ServerPackStatus viaFabricPlusBedrock$skipSecondPrompt(final ServerData.ServerPackStatus status,
                                                                              @Local(argsOnly = true) final ClientboundResourcePackPushPacket packet) {
        final ResourcePackHttpServer server = ViaBedrock.getResourcePackServer();
        if (status == ServerData.ServerPackStatus.PROMPT && server != null && server.getServedPack(packet.url()) != null) {
            // Java's prompt allows server packs when accepted; without that, the pushed pack never starts downloading.
            Minecraft.getInstance().getDownloadedPackSource().allowServerPacks();
            return ServerData.ServerPackStatus.ENABLED;
        }
        return status;
    }

}
