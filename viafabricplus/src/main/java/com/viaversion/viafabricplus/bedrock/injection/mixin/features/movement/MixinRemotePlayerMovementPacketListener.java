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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.movement;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.viaversion.viafabricplus.bedrock.input.BedrockRemotePlayerMovement;
import com.viaversion.viafabricplus.bedrock.movement.RemotePlayerInterpolationHandler;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientPacketListener.class)
public abstract class MixinRemotePlayerMovementPacketListener {

    @WrapMethod(method = "handleEntityPositionSync")
    private void applyNativeRemoteMovement(final ClientboundEntityPositionSyncPacket packet, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(packet);
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        PacketUtils.ensureRunningOnSameThread(packet, (ClientPacketListener) (Object) this, client.packetProcessor());
        if (client.getConnection() == (Object) this && client.level != null) {
            final var actor = client.level.getEntity(packet.id());
            final var movement = BedrockRemotePlayerMovement.consume(packet, actor);
            if (actor instanceof RemotePlayer && actor.getInterpolation() instanceof RemotePlayerInterpolationHandler interpolation
                    && interpolation.receive(movement)) {
                actor.getPositionCodec().setBase(packet.position().endPosition());
                actor.setOnGround(packet.onGround());
                return;
            }
        }
        original.call(packet);
    }

    @WrapMethod(method = "handleMoveEntity")
    private void applyNativeRemoteHead(final ClientboundMoveEntityPacket packet, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(packet);
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        PacketUtils.ensureRunningOnSameThread(packet, (ClientPacketListener) (Object) this, client.packetProcessor());
        if (client.getConnection() == (Object) this && client.level != null && !packet.hasPosition() && packet.hasRotation()) {
            final var actor = packet.getEntity(client.level);
            final var movement = BedrockRemotePlayerMovement.consume(packet, actor);
            if (actor instanceof RemotePlayer && actor.getInterpolation() instanceof RemotePlayerInterpolationHandler interpolation
                    && interpolation.receive(movement)) {
                actor.setOnGround(packet.isOnGround());
                return;
            }
        }
        original.call(packet);
    }

}
