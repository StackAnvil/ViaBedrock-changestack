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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.viaversion.viafabricplus.bedrock.screen.BedrockTransferScreen;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.raphimc.viabedrock.protocol.storage.TransferScreenOptions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class MixinBedrockTransfer {

    @Shadow
    @Final
    protected Connection connection;
    @Shadow
    @Final
    protected Minecraft minecraft;

    @WrapMethod(method = "handleTransfer")
    private void applyTransferOptions(final ClientboundTransferPacket packet, final Operation<Void> original) {
        // The first invocation can be on the network thread. Consume options only when the screen will be created.
        final var user = this.minecraft.isSameThread() ? ((IConnection) this.connection).viaFabricPlus$getUserConnection() : null;
        final var options = user == null ? null : user.remove(TransferScreenOptions.class);
        BedrockTransferScreen.duringTransfer(options, packet.host(), packet.port(), () -> original.call(packet));
    }

}
