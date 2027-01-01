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

import com.viaversion.viafabricplus.bedrock.screen.container.BedrockNativeContainerScreen;
import com.viaversion.viafabricplus.bedrock.screen.container.BedrockNativeContainers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class MixinNativeContainerPresentation {

    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    private void afterSlot(final ClientboundContainerSetSlotPacket packet, final CallbackInfo callback) {
        if (Minecraft.getInstance().gui.screen() instanceof BedrockNativeContainerScreen screen) {
            screen.slotReceived((ClientPacketListener) (Object) this, packet.getContainerId(), packet.getSlot(), packet.getItem());
        }
    }

    @Inject(method = "handleContainerContent", at = @At("RETURN"))
    private void afterContents(
            final ClientboundContainerSetContentPacket packet, final CallbackInfo callback) {
        if (Minecraft.getInstance().gui.screen() instanceof BedrockNativeContainerScreen screen) {
            screen.contentsReceived((ClientPacketListener) (Object) this, packet.containerId(), packet.items());
        }
        BedrockNativeContainers.contents(
                (ClientPacketListener) (Object) this, packet.containerId());
    }

}
