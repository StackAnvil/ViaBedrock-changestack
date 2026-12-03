/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import java.util.Objects;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.PlayerAttributeTiming;
import net.raphimc.viabedrock.api.model.PlayerModeMessage;
import net.raphimc.viabedrock.api.model.PlayerModeTiming;
import net.raphimc.viabedrock.protocol.BedrockProtocol;

/** Connection-owned native ability snapshots and monotonically ordered local mode events. */
public final class PlayerModeStorage implements StorableObject {

    private long sequence;
    private UUID lifetime;
    private PlayerModeMessage.State previous;
    private int portalDuration = 80;
    private long effectTick = -1;

    public void send(final UserConnection user, final boolean change, final long tick) {
        final EntityTracker tracker = user.get(EntityTracker.class);
        final ChannelStorage channels = user.get(ChannelStorage.class);
        if (tracker == null || tracker.getClientPlayer() == null) {
            return;
        }
        final var player = tracker.getClientPlayer();
        final UUID lifetime = player.nativeActorSnapshot().lifetime();
        if (!lifetime.equals(this.lifetime)) {
            this.lifetime = lifetime;
            this.previous = null;
            this.portalDuration = 80;
        }
        final int gameType = player.gameType().getValue();
        final int levelGameType = user.get(GameSessionStorage.class).getLevelGameType().getValue();
        this.portalDuration = PlayerModeMessage.State.portalDuration(gameType == 5 ? levelGameType : gameType, this.portalDuration);
        final var state = PlayerModeMessage.State.capture(gameType, levelGameType, this.portalDuration, player.abilities());
        if (user.getProtocolInfo().getServerState() != State.PLAY || !tracker.nativeActorsJoined()
                || channels == null || !channels.hasChannel(PlayerModeMessage.CHANNEL)) {
            return;
        }
        if (!change && Objects.equals(this.previous, state)) {
            return;
        }
        final PlayerPredictionStorage predictions = user.get(PlayerPredictionStorage.class);
        final PlayerModeTiming timing = change && predictions != null ? predictions.timing(tick) : null;
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, PlayerModeMessage.CHANNEL);
        packet.write(PlayerModeMessage.TYPE, new PlayerModeMessage(player.javaId(), player.javaUuid(), lifetime, this.sequence++, state, change, timing));
        packet.send(BedrockProtocol.class);
        this.previous = state;
    }

    /** Remembers the server tick of the local player's latest MobEffect, which native replays from that tick. */
    public static void effectChanged(final UserConnection user, final long runtimeId, final long tick) {
        final EntityTracker tracker = user.get(EntityTracker.class);
        final PlayerModeStorage modes = user.get(PlayerModeStorage.class);
        if (modes != null && tracker != null && tracker.getClientPlayer() != null && tracker.getClientPlayer().runtimeId() == runtimeId) {
            modes.effectTick = tick;
        }
    }

    /**
     * Native clients store a MobEffect at its server tick in retained history and replay later frames, so the
     * movement values of an UpdateAttributes for that tick first move the input after it. Send the binding before the
     * Java update so that the client can place that update in its history. An UpdateAttributes without an effect
     * change, such as the powder snow freeze modifier, moves only the inputs simulated after it arrives.
     */
    public static void sendAttributeTiming(final UserConnection user, final long runtimeId, final long tick) {
        final EntityTracker tracker = user.get(EntityTracker.class);
        final ChannelStorage channels = user.get(ChannelStorage.class);
        final PlayerPredictionStorage predictions = user.get(PlayerPredictionStorage.class);
        final PlayerModeStorage modes = user.get(PlayerModeStorage.class);
        if (tracker == null || tracker.getClientPlayer() == null || tracker.getClientPlayer().runtimeId() != runtimeId
                || predictions == null || channels == null || !channels.hasChannel(PlayerAttributeTiming.CHANNEL)
                || modes == null || modes.effectTick != tick
                || user.getProtocolInfo().getServerState() != State.PLAY || !tracker.nativeActorsJoined()) {
            return;
        }
        // Native stores the update in the packet tick's frame and replays from the next input, as for a correction.
        final PlayerModeTiming timing = predictions.timing(tick);
        if (timing == null) {
            return;
        }
        final var player = tracker.getClientPlayer();
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, PlayerAttributeTiming.CHANNEL);
        packet.write(PlayerAttributeTiming.TYPE, new PlayerAttributeTiming(player.javaId(), player.javaUuid(), player.nativeActorSnapshot().lifetime(), timing));
        packet.send(BedrockProtocol.class);
    }

}
