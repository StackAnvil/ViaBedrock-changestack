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

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import java.lang.ref.WeakReference;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.raphimc.viabedrock.api.model.MovementEffectTimeline;
import com.viaversion.viafabricplus.bedrock.movement.BedrockTeleportTravel;
import com.viaversion.viafabricplus.bedrock.movement.ChunkColumnPayload;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import net.pistonmaster.stackanvil.movement.FlightMovementContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;

public final class BedrockMovementEffects {

    private static final MovementEffectTimeline TIMELINE = new MovementEffectTimeline();
    private static WeakReference<Connection> clockOwner = new WeakReference<>(null);
    private static ClientPacketListener listenerOwner;
    private static final Map<Integer, Float> UNDERWATER_SPEEDS = new HashMap<>();
    private static final Map<Integer, FlightMovementContext> FLIGHT_CONTEXTS = new HashMap<>();

    private BedrockMovementEffects() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(MovementEffectPayload.TYPE, MovementEffectPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(UnderwaterMovementPayload.TYPE, UnderwaterMovementPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FlightMovementPayload.TYPE, FlightMovementPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ActorMetadataPayload.TYPE, ActorMetadataPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PlayerUpdateTimingPayload.TYPE, PlayerUpdateTimingPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ChunkColumnPayload.TYPE, ChunkColumnPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) -> {
            if (clockOwner.get() == listener.getConnection()) {
                TIMELINE.resetHistory();
            } else {
                TIMELINE.clear();
            }
            clockOwner = new WeakReference<>(listener.getConnection());
            listenerOwner = listener;
            BedrockPhysicalReplay.clear();
            BedrockTeleportTravel.clearColumns();
            UNDERWATER_SPEEDS.clear();
            FLIGHT_CONTEXTS.clear();
        });
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (client.player != null && client.player.connection.hasClientLoaded()
                    && BedrockInputPermissions.isBedrockConnection()) {
                TIMELINE.beginFrame();
                BedrockPhysicalReplay.begin(client.player, TIMELINE.frameId());
            }
        });
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(MovementEffectPayload.TYPE,
                (payload, context) -> {
                    if (context.client().getConnection() == listener) {
                        TIMELINE.accept(payload.effect());
                    }
                }));
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(UnderwaterMovementPayload.TYPE,
                (payload, context) -> {
                    if (context.client().getConnection() == listener) {
                        UNDERWATER_SPEEDS.put(payload.attribute().entityId(), payload.attribute().speed());
                    }
                }));
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(ActorMetadataPayload.TYPE,
                (payload, context) -> {
                    if (context.client().getConnection() == listener) {
                        BedrockPhysicalReplay.metadata(payload.command());
                    }
                }));
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(PlayerUpdateTimingPayload.TYPE,
                (payload, context) -> {
                    if (context.client().getConnection() == listener) {
                        BedrockPhysicalReplay.updateTiming(payload.timing());
                    }
                }));
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(ChunkColumnPayload.TYPE,
                (payload, context) -> {
                    if (context.client().getConnection() == listener && context.client().level != null) {
                        BedrockTeleportTravel.acceptColumn(context.client().level, payload.state());
                    }
                }));
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(FlightMovementPayload.TYPE,
                (payload, context) -> {
                    if (context.client().getConnection() == listener) {
                        FLIGHT_CONTEXTS.put(payload.context().entityId(), payload.context());
                    }
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> {
            if (listenerOwner != listener) {
                return;
            }
            listenerOwner = null;
            BedrockPhysicalReplay.clear();
            BedrockTeleportTravel.clearColumns();
            TIMELINE.resetHistory();
            UNDERWATER_SPEEDS.clear();
            FLIGHT_CONTEXTS.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null) {
                // The local player temporarily leaves the entity index during death and respawn.
                final IntPredicate present = id -> (client.player != null && client.player.getId() == id)
                        || client.level.getEntity(id) != null;
                TIMELINE.retainEntities(present);
                UNDERWATER_SPEEDS.keySet().removeIf(id -> !present.test(id));
                FLIGHT_CONTEXTS.keySet().removeIf(id -> !present.test(id));
            }
        });
    }

    public static long frameId() {
        return TIMELINE.frameId();
    }

    public static long pendingPhysicalFrame(final IntPredicate predictedActor) {
        return TIMELINE.pendingPhysicalFrame(predictedActor);
    }

    public static void applyPhysicalCommands(final long frame, final IntPredicate predictedActor) {
        TIMELINE.applyPhysicalCommands(frame, predictedActor);
    }

    public static void finishPhysicalReplay(final IntPredicate predictedActor) {
        TIMELINE.finishPhysicalReplay(predictedActor);
    }

    public static void capturePhysicalValues(final int entityId, final PhysicalState.Builder state) {
        state.snapshot(PhysicalField.EFFECTS, TIMELINE.captureValues(entityId), value -> TIMELINE.restoreValues(entityId, value));
        state.capture(PhysicalField.UNDERWATER_SPEED, UNDERWATER_SPEEDS.get(entityId), value -> {
            if (value == null) {
                UNDERWATER_SPEEDS.remove(entityId);
            } else {
                UNDERWATER_SPEEDS.put(entityId, value);
            }
        });
        state.capture(PhysicalField.FLIGHT, FLIGHT_CONTEXTS.get(entityId), value -> {
            if (value == null) {
                FLIGHT_CONTEXTS.remove(entityId);
            } else {
                FLIGHT_CONTEXTS.put(entityId, value);
            }
        });
    }

    public static long completeFrame() {
        BedrockPhysicalReplay.complete(TIMELINE.frameId());
        return TIMELINE.completeFrame();
    }

    static void replayValuesWithoutRetainedPhysics() {
        TIMELINE.replayCorrections();
    }

    public static void replayCorrections() {
        if (!PhysicalReplayContext.replaying() && !BedrockPhysicalReplay.active()) {
            TIMELINE.replayCorrections();
        }
    }

    public static boolean hasGlideBoost(final int entityId) {
        return TIMELINE.hasGlideBoost(entityId, PhysicalReplayContext.completedFrame(TIMELINE.frameId() - 1));
    }

    public static float swimSpeedMultiplier(final int entityId, final boolean swimming) {
        return TIMELINE.swimSpeedMultiplier(entityId, swimming,
                PhysicalReplayContext.completedFrame(TIMELINE.frameId() - 1));
    }

    public static boolean hasGeyserBoost(final int entityId) {
        return TIMELINE.hasGeyserBoost(entityId, PhysicalReplayContext.completedFrame(TIMELINE.frameId() - 1));
    }

    public static void predictGeyserBoost(final int entityId) {
        TIMELINE.predictGeyserBoost(entityId, PhysicalReplayContext.completedFrame(TIMELINE.frameId() - 1) + 1);
    }

    public static void predictGlideBoost(final int entityId) {
        TIMELINE.predictGlideBoost(entityId, PhysicalReplayContext.completedFrame(TIMELINE.frameId() - 1) + 1);
    }

    @Nullable
    public static Float underwaterSpeed(final int entityId) {
        return UNDERWATER_SPEEDS.get(entityId);
    }

    @Nullable
    public static FlightMovementContext flightContext(final int entityId) {
        return BedrockPlayerModes.flightContext(FLIGHT_CONTEXTS.get(entityId));
    }

    private enum PhysicalField {

        EFFECTS, UNDERWATER_SPEED, FLIGHT

    }

}
