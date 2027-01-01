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
package com.viaversion.viafabricplus.bedrock.input;

import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.raphimc.viabedrock.api.model.VehiclePrediction;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import org.jetbrains.annotations.Nullable;

public final class BedrockVehiclePredictions {

    private static final VehiclePredictionSession SESSION = new VehiclePredictionSession();

    private BedrockVehiclePredictions() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(VehiclePredictionPayload.TYPE, VehiclePredictionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(VehiclePredictionContextPayload.TYPE, VehiclePredictionContextPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) -> {
            SESSION.begin(listener);
            ClientPlayNetworking.registerReceiver(VehiclePredictionContextPayload.TYPE, (payload, context) -> {
                if (context.client().getConnection() == listener) {
                    if (SESSION.accept(listener, payload.context())) {
                        BedrockPhysicalReplay.controlChanged();
                    }
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> SESSION.end(listener));
    }

    @Nullable
    static VehiclePredictionContext context(final LocalPlayer player) {
        return SESSION.context(player.connection);
    }

    @Nullable
    public static VehiclePrediction capture(final LocalPlayer player, final long frame) {
        if (!BedrockInputPermissions.isBedrockConnection() || !player.connection.hasClientLoaded()
                || !player.connection.getConnection().isConnected() || !ClientPlayNetworking.canSend(VehiclePredictionPayload.TYPE)
                || !BedrockActorState.supportsUniqueIds() || player.getVehicle() == null) {
            return null;
        }
        return SESSION.sample(player.connection, player, BedrockActorState.state(player.getVehicle().getUUID()), frame);
    }

    /** Whether the local player controls this entity as its client-predicted Bedrock vehicle. */
    public static boolean predicts(final Entity vehicle) {
        final LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() == vehicle && BedrockInputPermissions.isBedrockConnection()
                && BedrockActorState.supportsUniqueIds()
                && SESSION.predicts(player.connection, player, BedrockActorState.state(vehicle.getUUID()), vehicle);
    }

}
