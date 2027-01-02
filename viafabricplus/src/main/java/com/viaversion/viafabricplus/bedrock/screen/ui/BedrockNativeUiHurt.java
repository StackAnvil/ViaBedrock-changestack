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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import java.util.Objects;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.Connection;
import net.minecraft.world.entity.LivingEntity;
import net.raphimc.viabedrock.api.model.NativeUiHurtEvent;
import net.raphimc.viabedrock.api.model.NativeUiHurtState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorEvent;

/** The native pending check belongs to the current player, including while no screen can close. */
public final class BedrockNativeUiHurt {

    private static final NativeUiHurtState STATE = new NativeUiHurtState();
    private static Connection owner;
    private static UUID lifetime;
    private static int cameraHurtTick = -1;
    private static UUID mountLifetime;
    private static int mountTick;
    private static boolean mountCuePending;

    private BedrockNativeUiHurt() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(NativeUiHurtPayload.TYPE, NativeUiHurtPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
            ClientPlayNetworking.registerReceiver(NativeUiHurtPayload.TYPE, (payload, _) ->
                client.execute(() -> apply(listener.getConnection(), payload.event(), client))));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> {
            if (listener.getConnection() == owner) {
                STATE.clear();
                mountLifetime = null;
                cameraHurtTick = -1;
                owner = null;
                lifetime = null;
            }
        });
        ClientTickEvents.START_CLIENT_TICK.register(BedrockNativeUiHurt::tick);
    }

    private static void synchronize(final Minecraft client) {
        final var listener = client.getConnection();
        final Connection current = listener == null || client.level == null || client.player == null
            || !listener.getConnection().isConnected() ? null : listener.getConnection();
        final UUID currentLifetime = current == null ? null : BedrockActorState.lifetime(client.player.getUUID());
        if (current != owner || !Objects.equals(currentLifetime, lifetime)) {
            STATE.clear();
            mountLifetime = null;
            cameraHurtTick = -1;
            owner = current;
            lifetime = currentLifetime;
        }
    }

    static void apply(final Connection expected, final NativeUiHurtEvent event, final Minecraft client) {
        synchronize(client);
        if (owner == null || expected != owner) {
            return;
        }
        if (event.lifetime().equals(lifetime)) {
            STATE.accept(event);
            cameraHurtTick = event.event() == ActorEvent.HURT_WITHOUT_RECEIVING_DAMAGE.getValue() ? client.player.tickCount : -1;
        } else if (event.event() == ActorEvent.HURT_WITHOUT_RECEIVING_DAMAGE.getValue()
                && client.player.getVehicle() instanceof LivingEntity mount
                && event.lifetime().equals(BedrockActorState.lifetime(mount.getUUID()))) {
            // Keep the cue local to the health row. The mount itself must not flash red.
            mountLifetime = event.lifetime();
            mountTick = mount.tickCount;
            mountCuePending = true;
        }
    }

    /** Tilt the local camera without setting the model flash or playing a second damage sound. */
    public static void applyCameraHurt(final Minecraft client, final CameraRenderState camera) {
        if (cameraHurtTick == -1) {
            return;
        }
        synchronize(client);
        if (cameraHurtTick == -1 || client.player == null || client.getCameraEntity() != client.player) {
            return;
        }
        final int elapsed = client.player.tickCount - cameraHurtTick;
        if (elapsed < 0 || elapsed >= 10) {
            cameraHurtTick = -1;
            return;
        }
        final var view = camera.entityRenderState;
        final float remaining = 10 - elapsed - camera.cameraEntityPartialTicks;
        if (view.isLiving && !view.isDeadOrDying && remaining > view.hurtTime) {
            view.hurtDuration = 10;
            view.hurtTime = remaining;
            view.hurtDir = 0F;
        }
    }

    static int mountHurtTime(final LivingEntity mount) {
        if (mountLifetime != null && mountLifetime.equals(BedrockActorState.lifetime(mount.getUUID()))) {
            // A packet handled just before the entity tick can otherwise expire before the first HUD frame.
            if (mountCuePending && mount.tickCount == mountTick + 1) {
                mountTick = mount.tickCount;
            }
            mountCuePending = false;
            if (mountTick == mount.tickCount) {
                return 10;
            }
            mountLifetime = null;
        }
        return mount.hurtTime;
    }

    static void tick(final Minecraft client) {
        synchronize(client);
        if (owner == null || lifetime == null) {
            return;
        }
        final var screen = client.gui.screen();
        final boolean policy = screen instanceof NativeUiScreen nativeScreen && nativeScreen.closeOnPlayerHurt();
        if (STATE.tick(policy) && client.gui.screen() == screen) {
            screen.onClose();
        }
    }

}
