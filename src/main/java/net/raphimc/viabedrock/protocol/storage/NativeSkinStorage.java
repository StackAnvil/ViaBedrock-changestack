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
package net.raphimc.viabedrock.protocol.storage;

import net.pistonmaster.stackanvil.skins.SkinUpdates;

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.NativeSkinFragment;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TrustedSkinFlag;
import net.raphimc.viabedrock.protocol.model.SkinData;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Keeps ordered wire snapshots until the Java play listener advertises native skin support. */
public final class NativeSkinStorage extends StoredObject {

    private final SkinUpdates<Update> pending = new SkinUpdates<>(update -> update.data().length);
    private final Deque<DeferredPacket> beforeJoin = new ArrayDeque<>();
    private long beforeJoinBytes;
    private boolean joined;

    public NativeSkinStorage(final UserConnection user) {
        super(user);
    }

    public void setRestrictions(final boolean personasDisabled, final boolean customSkinsDisabled) {
        this.pending.setRestrictions(personasDisabled, customSkinsDisabled);
    }

    boolean restricted(final SkinData skin) {
        return this.pending.restricted(skin.persona(), !skin.persona() && TrustedSkinFlag.getByName(skin.trustedSkinFlag()) == TrustedSkinFlag.True);
    }

    /** Player-list and skin packets can arrive before StartGame initializes their Java state. */
    public void deferBeforeJoin(final ClientboundBedrockPackets type, final ByteBuf input) {
        if (type != ClientboundBedrockPackets.PLAYER_LIST && type != ClientboundBedrockPackets.PLAYER_SKIN) {
            throw new IllegalArgumentException("Not a skin or player-list packet");
        }
        if (this.joined || input.readableBytes() == 0 || this.beforeJoin.size() >= SkinUpdates.MAX_PENDING_RECORDS
                || this.beforeJoinBytes + input.readableBytes() > SkinUpdates.MAX_PENDING_BYTES) {
            throw new IllegalArgumentException("Invalid pre-join skin packet queue");
        }
        final byte[] payload = new byte[input.readableBytes()];
        input.getBytes(input.readerIndex(), payload);
        this.beforeJoin.addLast(new DeferredPacket(type, payload));
        this.beforeJoinBytes += payload.length;
    }

    void drainBeforeJoin(final BiConsumer<ClientboundBedrockPackets, byte[]> dispatch) {
        while (!this.beforeJoin.isEmpty()) {
            final DeferredPacket packet = this.beforeJoin.getFirst();
            dispatch.accept(packet.type(), packet.payload());
            this.beforeJoinBytes -= packet.payload().length;
            this.beforeJoin.removeFirst();
        }
    }

    public void update(final UUID player, final boolean localPlayer, final SkinData skin) {
        final byte[] encoded = NativeSkinFragment.encode(skin);
        this.pending.add(new Update(player, localPlayer, encoded), oldest ->
                ViaBedrock.getPlatform().getLogger().warning("Native skin negotiation cache is full; discarded pending skin for " + oldest.player()));
        this.flush();
    }

    public void markJoined() {
        this.joined = true;
        this.drainBeforeJoin((type, payload) -> {
            final ByteBuf buffer = Unpooled.wrappedBuffer(payload);
            try {
                PacketFactory.replayClientbound(PacketWrapper.create(type, buffer, this.user()));
            } finally {
                buffer.release();
            }
        });
        this.flush();
    }

    public void flush() {
        this.flush(update -> NativeSkinFragment.split(update.player(), update.localPlayer(), update.data(), fragment -> {
            final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user());
            packet.write(Types.STRING, NativeSkinFragment.CHANNEL);
            packet.write(NativeSkinFragment.TYPE, fragment);
            packet.send(BedrockProtocol.class);
        }));
    }

    void flush(final Consumer<Update> send) {
        if (!this.joined || this.user().getProtocolInfo().getServerState() != State.PLAY
                || !this.user().get(ChannelStorage.class).hasChannel(NativeSkinFragment.CHANNEL)) {
            return;
        }
        this.pending.flush(send);
    }

    private record DeferredPacket(ClientboundBedrockPackets type, byte[] payload) {
    }

    record Update(UUID player, boolean localPlayer, byte[] data) {
    }

}
