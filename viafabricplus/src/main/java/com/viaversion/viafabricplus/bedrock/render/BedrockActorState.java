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

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEntityResources;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.raphimc.viabedrock.api.model.NativeAgentAnimation;
import net.raphimc.viabedrock.api.model.NativeKineticHit;
import net.minecraft.network.Connection;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.ActorSpatialCommand;
import net.raphimc.viabedrock.api.model.NativeMovementSources;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.minecraft.client.multiplayer.ClientLevel;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.raphimc.viabedrock.api.model.NativeActorStates;
import net.raphimc.viabedrock.api.model.NativeAnimationControllers;
import net.raphimc.viabedrock.api.model.NativeAnimationMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Native actor inputs received on the current Minecraft connection's client thread. */
public final class BedrockActorState {

    private static final NativeActorStates ACTORS = new NativeActorStates();
    private static final Map<Player, KineticHit> KINETIC_HITS = new WeakHashMap<>();
    private static final Map<UUID, AgentCue> AGENT_CUES = new HashMap<>();
    private static volatile long generation;
    private static boolean uniqueIdsAvailable;

    private BedrockActorState() {
    }

    public static void accept(final Connection connection, final NativeActorMessage message) {
        accept(connection, localPlayer -> {
            // Start resolving the client entity definition when the server adds the actor, so a short-lived
            // projectile does not spend its whole life hidden while its definition loads on first sight.
            if (message instanceof NativeActorMessage.Snapshot snapshot) {
                BedrockEntityResources.get(BedrockActorResources.get(), snapshot.identifier());
            }
            apply(message, localPlayer);
        });
    }

    public static void accept(final Connection connection, final NativeActorBoundsMessage message) {
        accept(connection, localPlayer -> apply(message, localPlayer));
    }

    public static void accept(final Connection connection, final ActorSpatialCommand message) {
        accept(connection, localPlayer -> apply(message, localPlayer));
    }

    static void apply(final ActorSpatialCommand message, final UUID localPlayer) {
        ACTORS.apply(message, localPlayer);
    }

    static void apply(final NativeActorBoundsMessage message, final UUID localPlayer) {
        ACTORS.apply(message, localPlayer);
    }

    public static NativeMovementSources movement(final UUID uuid) {
        return ACTORS.movement(uuid);
    }

    public static void beforePhysics(final ClientLevel level) {
        if (PhysicalReplayContext.replaying()) {
            return;
        }
        ACTORS.forEachMovement((uuid, sources) -> {
            final var actor = level.getEntity(sources.command().entityId());
            if (actor != null && !actor.isRemoved() && actor.getUUID().equals(uuid)) {
                sources.beforePhysics(new Position3f((float) actor.getX(), (float) actor.getY() + sources.command().originOffset(), (float) actor.getZ()));
            }
        });
    }

    public static NativeActorBoundsMessage bounds(final UUID uuid) {
        return ACTORS.bounds(uuid);
    }

    public static void accept(final Connection connection, final NativeAgentAnimation message) {
        accept(connection, _ -> applyAgentCue(message));
    }

    static void applyAgentCue(final NativeAgentAnimation message) {
        final var actor = ACTORS.getByRuntimeId(message.runtimeId());
        if (actor == null || !actor.lifetime().equals(message.lifetime()) || !"minecraft:agent".equals(actor.identifier())) {
            return;
        }
        if (message.duration() == 0) {
            AGENT_CUES.remove(actor.lifetime());
        } else {
            AGENT_CUES.put(actor.lifetime(), new AgentCue(message));
        }
    }

    static Map<String, Float> agentVariables(final NativeActorMessage.Snapshot actor) {
        if (actor == null || !"minecraft:agent".equals(actor.identifier())) {
            return Map.of();
        }
        final AgentCue cue = AGENT_CUES.get(actor.lifetime());
        return Map.of("agent.anim_state", cue == null ? 1F : cue.message.shrug() ? 3F : 2F,
                "agent.swinganimationtick", cue == null ? 0F : (float) cue.remaining,
                "agent.swinganimationduration", cue == null ? 6F : (float) cue.message.swingTicks());
    }

    public static void accept(final Connection connection, final NativeKineticHit message) {
        accept(connection, localPlayer -> {
            final var actor = ACTORS.getByRuntimeId(message.runtimeId());
            final var level = Minecraft.getInstance().level;
            if (actor == null || level == null) {
                return;
            }
            final var player = level.getPlayerByUUID(actor.localPlayer() ? localPlayer : actor.uuid());
            if (player != null) {
                recordHit(player, message);
            }
        });
    }

    static void recordHit(final Player player, final NativeKineticHit message) {
        final var actor = ACTORS.get(player.getUUID());
        if (actor == null || actor.runtimeId() != message.runtimeId() || !actor.lifetime().equals(message.lifetime())
                || !player.isUsingItem() || BedrockItemMetadata.get(player.getUseItem().get(DataComponents.CUSTOM_DATA))
                .animation().kineticWeapon() == null) {
            return;
        }
        // The controller needs the newest hit across all targets in this use of the weapon.
        KINETIC_HITS.put(player, new KineticHit(message.lifetime(), player.tickCount, player.getTicksUsingItem()));
    }

    public static float kineticHitAge(final Player player) {
        final var hit = KINETIC_HITS.get(player);
        if (hit == null) {
            return -1F;
        }
        final int age = player.tickCount - hit.tick();
        if (!hit.lifetime().equals(liveLifetime(player.getUUID())) || !player.isUsingItem()
                || player.getTicksUsingItem() - hit.useTicks() != age) {
            KINETIC_HITS.remove(player);
            return -1F;
        }
        return age;
    }

    public static void accept(final Connection connection, final NativeAnimationMessage message) {
        accept(connection, localPlayer -> ACTORS.apply(message, localPlayer));
    }

    private static void accept(final Connection connection, final Consumer<UUID> update) {
        final long receivedGeneration = generation;
        Minecraft.getInstance().execute(() -> {
            final var listener = Minecraft.getInstance().getConnection();
            if (generation == receivedGeneration && connection.isConnected()
                    && listener != null && listener.getConnection() == connection) {
                update.accept(listener.getLocalGameProfile().id());
            }
        });
    }

    static void apply(final NativeActorMessage message, final UUID localPlayer) {
        if (message instanceof NativeActorMessage.Snapshot snapshot) {
            uniqueIdsAvailable = snapshot.uniqueId() != null;
        }
        ACTORS.apply(message, localPlayer);
    }

    public static int minecartFuse(final UUID uuid) {
        return ACTORS.minecartFuse(uuid);
    }

    public static NativeActorMessage.Snapshot state(final UUID uuid) {
        return PhysicalReplayContext.actor(uuid, () -> ACTORS.get(uuid));
    }

    public static NativeActorMessage.Snapshot stateByRuntimeId(final long runtimeId) {
        return ACTORS.getByRuntimeId(runtimeId);
    }

    public static boolean supportsUniqueIds() {
        return uniqueIdsAvailable;
    }

    public static UUID uuidByUniqueId(final long uniqueId) {
        return ACTORS.uuidByUniqueId(uniqueId);
    }

    public static UUID lifetime(final UUID uuid) {
        final var state = state(uuid);
        return state == null ? null : state.lifetime();
    }

    /** Ownership checks use the current registry even while physics reads restored metadata. */
    public static UUID liveLifetime(final UUID uuid) {
        final var state = ACTORS.get(uuid);
        return state == null ? null : state.lifetime();
    }

    public static NativeAnimationControllers animations(final UUID uuid) {
        return ACTORS.animations(uuid);
    }

    public static boolean isCharging(final UUID uuid) {
        final var state = state(uuid);
        return state != null && state.flags().contains(ActorFlags.CHARGING);
    }

    public static boolean isBlocking(final UUID uuid, final boolean javaBlocking) {
        final var state = state(uuid);
        return state == null ? javaBlocking : state.flags().contains(ActorFlags.BLOCKING);
    }

    public static void tick() {
        ACTORS.tick();
        AGENT_CUES.values().removeIf(AgentCue::expired);
    }

    public static float shieldBlockingBob(final UUID uuid, final float frameAlpha) {
        return ACTORS.shieldBlockingBob(uuid, frameAlpha);
    }

    public static MolangColor spellColor(final UUID uuid, final UUID lifetime) {
        final var state = state(uuid);
        return state != null && state.lifetime().equals(lifetime) && state.spellColor() != null
                ? MolangColor.fromArgb(state.spellColor()) : MolangColor.ZERO;
    }

    public static void clear() {
        generation++;
        ACTORS.clear();
        BlockActorSyncPayload.clear();
        KINETIC_HITS.clear();
        AGENT_CUES.clear();
        uniqueIdsAvailable = false;
    }

    private static final class AgentCue {
        private final NativeAgentAnimation message;
        private int remaining;

        private AgentCue(final NativeAgentAnimation message) {
            this.message = message;
            this.remaining = message.duration();
        }

        private boolean expired() {
            final var actor = ACTORS.getByRuntimeId(this.message.runtimeId());
            return actor == null || !actor.lifetime().equals(this.message.lifetime()) || --this.remaining <= 0;
        }
    }

    private record KineticHit(UUID lifetime, int tick, int useTicks) {
    }

}
