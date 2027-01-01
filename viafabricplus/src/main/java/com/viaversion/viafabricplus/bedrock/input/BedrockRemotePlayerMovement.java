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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.world.entity.Entity;
import net.raphimc.viabedrock.api.model.RemotePlayerMovement;
import net.raphimc.viabedrock.api.model.RemotePlayerMovementTracker;

public final class BedrockRemotePlayerMovement {

    private static final RemotePlayerMovementTracker TRACKER = new RemotePlayerMovementTracker();
    private static ClientPacketListener connection;
    private static ClientLevel level;

    private BedrockRemotePlayerMovement() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(RemotePlayerMovementPayload.TYPE, RemotePlayerMovementPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) -> {
            TRACKER.clear();
            connection = listener;
            level = null;
            ClientPlayNetworking.registerReceiver(RemotePlayerMovementPayload.TYPE, (payload, context) -> {
                if (connection == listener && context.client().getConnection() == listener && BedrockInputPermissions.isBedrockConnection()) {
                    bindWorld(context.client());
                    if (level != null) {
                        TRACKER.accept(payload.movement());
                    }
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> {
            if (connection == listener) {
                TRACKER.clear();
                connection = null;
                level = null;
            }
        });
    }

    private static void bindWorld(final Minecraft client) {
        if (level != client.level) {
            TRACKER.clear();
            level = client.level;
        }
    }

    public static RemotePlayerMovement consume(final ClientboundEntityPositionSyncPacket packet, final Entity actor) {
        final Minecraft client = Minecraft.getInstance();
        if (!BedrockInputPermissions.isBedrockConnection() || client.getConnection() != connection) {
            TRACKER.clear();
            return null;
        }
        bindWorld(client);
        final var end = packet.position().endPosition();
        return TRACKER.consume(packet.id(), new RemotePlayerMovement.JavaTarget(true, end.x, end.y, end.z,
                        packet.yRot(), packet.xRot(), packet.onGround()),
                actor == null ? null : actor.getUUID(), actor == null ? null : BedrockActorState.liveLifetime(actor.getUUID()));
    }

    public static RemotePlayerMovement consume(final ClientboundMoveEntityPacket packet, final Entity actor) {
        final Minecraft client = Minecraft.getInstance();
        if (!BedrockInputPermissions.isBedrockConnection() || client.getConnection() != connection) {
            TRACKER.clear();
            return null;
        }
        bindWorld(client);
        return TRACKER.consume(actor == null ? -1 : actor.getId(), new RemotePlayerMovement.JavaTarget(false, 0, 0, 0,
                        packet.getYRot(), packet.getXRot(), packet.isOnGround()),
                actor == null ? null : actor.getUUID(), actor == null ? null : BedrockActorState.liveLifetime(actor.getUUID()));
    }

}
