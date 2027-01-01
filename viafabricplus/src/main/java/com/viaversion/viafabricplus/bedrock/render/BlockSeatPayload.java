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
package com.viaversion.viafabricplus.bedrock.render;

import com.google.common.collect.MapMaker;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;

/** Finish the preceding position sync without interpolating the actor into its block seat. */
public record BlockSeatPayload(UUID uuid) implements CustomPacketPayload {

    private static final Type<BlockSeatPayload> TYPE = new Type<>(Identifier.parse("viabedrock:block_seat"));
    static final StreamCodec<RegistryFriendlyByteBuf, BlockSeatPayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> buffer.writeUUID(payload.uuid),
            buffer -> new BlockSeatPayload(buffer.readUUID()));
    // Bind the pose to this spawn. A returning player can reuse the same UUID.
    private static final Map<Avatar, Boolean> SEATS = new MapMaker().weakKeys().makeMap();

    public static void mounted(final Entity actor) {
        if (actor instanceof Avatar player) {
            SEATS.remove(player);
        }
    }

    public static boolean seated(final Avatar player) {
        if (player.isPassenger() || player.isRemoved()) {
            SEATS.remove(player);
        }
        return SEATS.containsKey(player);
    }

    public static boolean riding(final Avatar player) {
        return seated(player) && Boolean.TRUE.equals(SEATS.get(player));
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(SeatState.TYPE, SeatState.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
                ClientPlayNetworking.registerReceiver(SeatState.TYPE, (payload, _) -> {
                    if (client.getConnection() == listener && client.level != null && BedrockInputPermissions.isBedrockConnection()) {
                        payload.apply(client.level.getEntity(payload.uuid));
                    }
                }));
        PayloadTypeRegistry.clientboundPlay().register(Posture.TYPE, Posture.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
                ClientPlayNetworking.registerReceiver(Posture.TYPE, (payload, _) -> {
                    if (client.getConnection() == listener && client.level != null && BedrockInputPermissions.isBedrockConnection()) {
                        payload.apply(client.level.getEntity(payload.uuid));
                    }
                }));
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
                ClientPlayNetworking.registerReceiver(TYPE, (payload, _) -> {
                    if (client.getConnection() == listener && client.level != null && BedrockInputPermissions.isBedrockConnection()) {
                        payload.apply(client.level.getEntity(payload.uuid));
                    }
                }));
    }

    void apply(final Entity actor) {
        if (actor == null || !this.uuid.equals(actor.getUUID()) || actor.isRemoved() || actor.isPassenger()) {
            return;
        }
        final var interpolation = actor.getInterpolation();
        final var target = interpolation.target();
        final float yaw = target == null ? actor.getYRot() : target.yRot();
        interpolation.cancel();
        if (target == null) {
            actor.setOldPosAndRot();
        } else {
            actor.snapTo(target.position(), yaw, target.xRot());
        }
        actor.resetFallDistance();
        actor.lerpHeadTo(yaw);
        actor.setYHeadRot(yaw);
        if (actor instanceof LivingEntity living) {
            living.yHeadRotO = yaw;
            living.yBodyRot = yaw;
            living.yBodyRotO = yaw;
            if (living instanceof SpawnBodyYawPayload.BodyControl control) {
                control.viaFabricPlusBedrock$initializeBodyYaw();
            }
        } else if (actor instanceof Interaction proxy) {
            SpawnBodyYawPayload.clear(proxy);
        }
    }

    @Override
    public Type<BlockSeatPayload> type() {
        return TYPE;
    }

    record SeatState(UUID uuid, byte emote) implements CustomPacketPayload {
        private static final Type<SeatState> TYPE = new Type<>(Identifier.parse("viabedrock:block_seat_state"));
        static final StreamCodec<RegistryFriendlyByteBuf, SeatState> CODEC = CustomPacketPayload.codec(
                (payload, buffer) -> buffer.writeUUID(payload.uuid).writeByte(payload.emote),
                buffer -> new SeatState(buffer.readUUID(), buffer.readByte()));

        void apply(final Entity actor) {
            if (!(actor instanceof Avatar player) || !this.uuid.equals(player.getUUID()) || player.isRemoved()) {
                return;
            }
            switch (this.emote) {
                case -1 -> SEATS.remove(player);
                case 0, 2 -> SEATS.put(player, false);
                case 1 -> SEATS.put(player, true);
            }
        }

        @Override
        public Type<SeatState> type() {
            return TYPE;
        }
    }

    record Posture(UUID uuid, boolean riding) implements CustomPacketPayload {
        private static final Type<Posture> TYPE = new Type<>(Identifier.parse("viabedrock:block_seat_pose"));
        static final StreamCodec<RegistryFriendlyByteBuf, Posture> CODEC = CustomPacketPayload.codec(
                (payload, buffer) -> buffer.writeUUID(payload.uuid).writeBoolean(payload.riding),
                buffer -> new Posture(buffer.readUUID(), buffer.readBoolean()));

        void apply(final Entity actor) {
            new SeatState(this.uuid, (byte) (this.riding ? 1 : -1)).apply(actor);
        }

        @Override
        public Type<Posture> type() {
            return TYPE;
        }
    }

}
