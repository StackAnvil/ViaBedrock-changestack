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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** The Java spawn has no independent body angle. Apply it once after the matching spawn. */
public record SpawnBodyYawPayload(UUID uuid, float yaw) implements CustomPacketPayload {

    private static final Type<SpawnBodyYawPayload> TYPE = new Type<>(Identifier.parse("viabedrock:spawn_body_yaw"));
    static final StreamCodec<RegistryFriendlyByteBuf, SpawnBodyYawPayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> buffer.writeUUID(payload.uuid).writeFloat(payload.yaw),
            buffer -> new SpawnBodyYawPayload(buffer.readUUID(), buffer.readFloat()));

    // Custom models use Interaction proxies, which have no body fields. Hand control back to
    // normal movement on the first turn, even when the actor is outside the camera frustum.
    private static final Map<Interaction, InitialYaw> CUSTOM = new WeakHashMap<>();

    public static void constrainIdleBody(final Mob mob) {
        if (mob.isPassenger() || mob.isVehicle() || mob.getMaxHeadYRot() != 75) {
            return;
        }
        final double dx = mob.getX() - mob.xo;
        final double dy = mob.getY() - mob.yo;
        final double dz = mob.getZ() - mob.zo;
        if (dx * dx + dy * dy + dz * dz > 2.500000277905201E-7D) {
            return;
        }
        // Bedrock wraps body minus head. An exact half turn therefore resolves to -75, not +75.
        final float offset = Mth.wrapDegrees(mob.yBodyRot - mob.yHeadRot);
        if (Math.abs(offset) > 75F) {
            mob.yBodyRot = mob.yHeadRot + Math.clamp(offset, -75F, 75F);
        }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
                ClientPlayNetworking.registerReceiver(TYPE, (payload, _) -> {
                    if (client.getConnection() == listener && client.level != null && BedrockInputPermissions.isBedrockConnection()) {
                        payload.apply(client.level.getEntity(payload.uuid));
                    }
                }));
        ClientTickEvents.END_CLIENT_TICK.register(_ -> discardTurnedActors());
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> CUSTOM.clear());
    }

    void apply(final Entity entity) {
        if (entity == null || !this.uuid.equals(entity.getUUID()) || !Float.isFinite(this.yaw)) {
            return;
        }
        if (entity instanceof LivingEntity living) {
            living.yBodyRot = this.yaw;
            living.yBodyRotO = this.yaw;
            if (living instanceof BodyControl control) {
                control.viaFabricPlusBedrock$initializeBodyYaw();
            }
        } else if (entity instanceof Interaction proxy && proxy.getYRot() != this.yaw) {
            CUSTOM.put(proxy, new InitialYaw(proxy.getYRot(), this.yaw));
        }
    }

    static void clear(final Interaction proxy) {
        CUSTOM.remove(proxy);
    }

    static void discardTurnedActors() {
        CUSTOM.entrySet().removeIf(entry -> entry.getKey().isRemoved() || entry.getKey().getYRot() != entry.getValue().facing);
    }

    static float customYaw(final Interaction proxy) {
        final InitialYaw initial = CUSTOM.get(proxy);
        return initial != null && initial.facing == proxy.getYRot() ? initial.body : proxy.getYRot();
    }

    @Override
    public Type<SpawnBodyYawPayload> type() {
        return TYPE;
    }

    private record InitialYaw(float facing, float body) {
    }

    public interface BodyControl {
        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        void viaFabricPlusBedrock$initializeBodyYaw();

        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        boolean viaFabricPlusBedrock$hasSpawnBodyYaw();
    }

}
