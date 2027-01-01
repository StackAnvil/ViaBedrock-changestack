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
import com.viaversion.viafabricplus.bedrock.input.BedrockPhysicalReplay;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Arrays;
import java.util.Objects;

@Mixin(ClientPacketListener.class)
public abstract class MixinPassengerPhysicsReplay {

    @WrapMethod(method = "handleSetEntityPassengersPacket")
    private void recordPhysicalSeatCommands(final ClientboundSetPassengersPacket packet, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(packet);
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        PacketUtils.ensureRunningOnSameThread(packet, (ClientPacketListener) (Object) this, client.packetProcessor());
        if (client.getConnection() != (Object) this) {
            original.call(packet);
            return;
        }
        final var level = client.level;
        final var vehicle = level == null ? null : level.getEntity(packet.getVehicle());
        if (vehicle == null) {
            original.call(packet);
            return;
        }
        final var passengers = Arrays.stream(packet.getPassengers()).mapToObj(level::getEntity).filter(Objects::nonNull).toList();
        BedrockPhysicalReplay.passengers(level, vehicle, passengers, () -> original.call(packet));
    }

}
