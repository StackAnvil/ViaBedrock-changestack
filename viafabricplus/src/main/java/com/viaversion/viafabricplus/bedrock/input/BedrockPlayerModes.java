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

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.FlightMovementContext;
import net.raphimc.viabedrock.api.model.PlayerModeMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.SerializedAbilitiesData_SerializedAbilitiesLayer;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;

import java.util.Objects;
import java.util.function.Consumer;

/** Live native owners stay separate from the historical copies used during physical replay. */
public final class BedrockPlayerModes {

    private static PlayerModeMessage latest;

    private BedrockPlayerModes() {
    }

    public static boolean isImmobile(final LocalPlayer player) {
        final var actor = BedrockActorState.state(player.getUUID());
        return actor != null && actor.flags().contains(ActorFlags.NOAI);
    }

    /** Native keeps input and the last collision flags, but discards momentum even in midair. */
    public static boolean holdIfImmobile(final LocalPlayer player) {
        if (!isImmobile(player)) {
            return false;
        }
        player.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(PlayerModePayload.TYPE, PlayerModePayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) -> {
            clear();
            ClientPlayNetworking.registerReceiver(PlayerModePayload.TYPE, (payload, context) -> {
                final var message = payload.message();
                final LocalPlayer player = context.player();
                if (context.client().getConnection() == listener && BedrockInputPermissions.isBedrockConnection()) {
                    receive(player, message);
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> {
            if (client.getConnection() == null || client.getConnection() == listener) {
                clear();
            }
        });
    }

    static void clear() {
        latest = null;
    }

    static void receive(final LocalPlayer player, final PlayerModeMessage message) {
        if (!matches(player, message) || latest != null && message.sequence() <= latest.sequence()) {
            return;
        }
        latest = message;
        applyAbilities(player, message.state());
        applyUpdateEffects(player, message);
        if (message.change()) {
            BedrockPhysicalReplay.mode(message);
        } else {
            BedrockPhysicalReplay.modeSnapshot(message);
        }
    }

    public static boolean matches(final LocalPlayer player, final PlayerModeMessage message) {
        return player != null && !player.isRemoved() && player.getId() == message.entityId()
                && player.getUUID().equals(message.uuid())
                && Objects.equals(BedrockActorState.liveLifetime(player.getUUID()), message.lifetime());
    }

    public static PlayerModeMessage.State current(final Player player) {
        if (latest == null) {
            return null;
        }
        final Minecraft client = Minecraft.getInstance();
        final LocalPlayer local = client == null ? null : client.player;
        if (player != local || !matches(local, latest)) {
            return null;
        }
        return PhysicalReplayContext.playerMode(latest.state());
    }

    public static void capture(final LocalPlayer player, final PhysicalState.Builder builder) {
        PlayerModeMessage.State state = current(player);
        if (state != null) {
            // Native flight toggles write Base. Preserve the captured toggle without flattening policy layers.
            final var abilities = state.abilities();
            final boolean policy = state.layers().stream().anyMatch(layer -> layer.id() > 1 && (layer.declared() & 1 << AbilitiesIndex.Flying.getValue()) != 0);
            if (!policy) {
                abilities.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base).setAbility(AbilitiesIndex.Flying, player.getAbilities().flying);
                state = PlayerModeMessage.State.capture(state.gameType(), state.levelGameType(), state.portalDuration(), abilities);
            }
        }
        builder.snapshot(Field.NATIVE_MODE, state, PhysicalReplayContext::restorePlayerMode);
    }

    public static <T> void captureAbility(final Player player, final PhysicalState.Builder state, final Enum<?> key, final T value, final Consumer<T> setter) {
        if (current(player) == null) {
            state.capture(key, value, setter);
        } else {
            state.snapshot(key, value, setter);
        }
    }

    public static void restoreSnapshot(final LocalPlayer player, final PlayerModeMessage.State state) {
        PhysicalReplayContext.restorePlayerMode(state);
        PhysicalReplayContext.restoreGameMode(javaMode(state));
        applyAbilities(player, state);
    }

    public static void restoreUpdate(final LocalPlayer player, final PlayerModeMessage message) {
        restoreSnapshot(player, message.state());
        applyUpdateEffects(player, message);
    }

    private static void applyUpdateEffects(final LocalPlayer player, final PlayerModeMessage message) {
        if (message.change()) {
            applyModeEffects(player, message.state().eventMode());
        } else if (player.getAbilities().flying && player.getAbilities().mayfly && player.onGround() && javaMode(message.state()).isCreative()) {
            // A server grant starts a hover. Java would treat the previous floor contact as a landing.
            player.setOnGround(false);
            clearVerticalContact(player);
        }
    }

    public static void applyEvent(final LocalPlayer player, final PlayerModeMessage message) {
        final PlayerModeMessage.State previous = current(player);
        if (previous == null) {
            return;
        }
        final int mode = message.state().eventMode();
        restoreSnapshot(player, transition(previous, mode));
        applyModeEffects(player, mode);
    }

    static PlayerModeMessage.State transition(final PlayerModeMessage.State previous, final int mode) {
        final var abilities = previous.abilities();
        final var gameType = net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType.getByValue(mode,
                net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType.Undefined);
        abilities.applyGameType(gameType, gameType);
        return PlayerModeMessage.State.capture(mode, mode,
                PlayerModeMessage.State.portalDuration(mode, previous.portalDuration()), abilities);
    }

    public static boolean noClip(final Player player, final boolean fallback) {
        final var state = current(player);
        return state == null ? fallback : state.abilities().getBooleanValue(AbilitiesIndex.NoClip);
    }

    /**
     * The native client asks its destroy permission check before it starts breaking. Without the Mine ability only a
     * held item that may break the block passes, as in Java adventure mode. A refused start records no target or
     * progress, so no crack overlay appears and no start action reaches the server.
     */
    public static boolean miningRestricted(final Player player, final boolean heldItemMayBreak) {
        return miningRestricted(current(player), heldItemMayBreak);
    }

    static boolean miningRestricted(final PlayerModeMessage.State state, final boolean heldItemMayBreak) {
        return state != null && !state.abilities().getBooleanValue(AbilitiesIndex.Mine) && !heldItemMayBreak;
    }

    public static int portalDuration(final Player player, final int fallback) {
        final var state = current(player);
        return state == null ? fallback : state.portalDuration();
    }

    public static FlightMovementContext flightContext(final FlightMovementContext live) {
        final var player = Minecraft.getInstance().player;
        final var state = current(player);
        return live == null || state == null || live.entityId() != player.getId() ? live
                : new FlightMovementContext(live.entityId(), state.gameType(), state.levelGameType(),
                    state.abilities().getFloatValue(AbilitiesIndex.VerticalFlySpeed), live.legacyFriction(), live.frictionModifier(), live.dragModifier());
    }

    private static GameType javaMode(final PlayerModeMessage.State state) {
        final var raw = net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType.getByValue(state.gameType());
        final var world = net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType.getByValue(state.levelGameType());
        return GameType.byId(GameTypeRewriter.getEffectiveGameMode(raw, world).ordinal());
    }

    private static void applyAbilities(final LocalPlayer player, final PlayerModeMessage.State state) {
        final PlayerAbilities nativeAbilities = state.abilities();
        final var abilities = player.getAbilities();
        abilities.flying = nativeAbilities.getBooleanValue(AbilitiesIndex.Flying);
        abilities.mayfly = nativeAbilities.getBooleanValue(AbilitiesIndex.MayFly);
        abilities.invulnerable = nativeAbilities.getBooleanValue(AbilitiesIndex.Invulnerable);
        abilities.instabuild = nativeAbilities.getBooleanValue(AbilitiesIndex.Instabuild);
        // Adventure checks CanDestroy and CanPlaceOn only when Java mayBuild is false.
        abilities.mayBuild = javaMode(state) != GameType.ADVENTURE && nativeAbilities.getBooleanValue(AbilitiesIndex.Build);
        abilities.setFlyingSpeed(nativeAbilities.getFloatValue(AbilitiesIndex.FlySpeed));
        abilities.setWalkingSpeed(nativeAbilities.getFloatValue(AbilitiesIndex.WalkSpeed));
        player.noPhysics = nativeAbilities.getBooleanValue(AbilitiesIndex.NoClip);
    }

    static void applyModeEffects(final LocalPlayer player, final int mode) {
        if (mode != 6) {
            return;
        }
        player.setOnGround(false);
        player.horizontalCollision = false;
        player.minorHorizontalCollision = false;
        clearVerticalContact(player);
    }

    private static void clearVerticalContact(final LocalPlayer player) {
        player.verticalCollision = false;
        player.verticalCollisionBelow = false;
        final Vec3 motion = player.getDeltaMovement();
        if (motion.y < 0 && motion.y > -.0801F) {
            player.setDeltaMovement(motion.x, 0, motion.z);
        }
    }

    private enum Field {

        NATIVE_MODE

    }

}
