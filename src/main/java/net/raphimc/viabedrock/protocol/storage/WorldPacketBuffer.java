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

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.function.BiConsumer;

/** Buffers ordered world packets while Java loads resources or initializes its play listener. */
public final class WorldPacketBuffer implements StorableObject {

    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final int MAX_PACKETS = 10000;
    private static final int TELEPORT_FLAG = 2;
    private static final int FORCE_MOVE_FLAG = 4;
    private static final Set<ClientboundBedrockPackets> MOVE_BARRIERS = EnumSet.of(ClientboundBedrockPackets.ADD_PLAYER,
            ClientboundBedrockPackets.ADD_ENTITY, ClientboundBedrockPackets.ADD_ITEM_ENTITY, ClientboundBedrockPackets.ADD_PAINTING,
            ClientboundBedrockPackets.REMOVE_ENTITY, ClientboundBedrockPackets.SET_ENTITY_LINK, ClientboundBedrockPackets.CHANGE_DIMENSION);
    private final Queue<Packet> packets = new ArrayDeque<>();
    private int bytes;
    private boolean holdsAll;

    /** Holds every clientbound packet, including pre-play packets, until {@link #release(UserConnection)}. */
    public static WorldPacketBuffer holdingAll() {
        final WorldPacketBuffer buffer = new WorldPacketBuffer();
        buffer.holdsAll = true;
        return buffer;
    }

    public boolean holdsAll() {
        return this.holdsAll;
    }

    /**
     * Stops holding pre-play packets and replays the held packets in their original order.
     * Packets that this buffer still holds as world packets return to its queue in the same order.
     */
    public void release(final UserConnection user) {
        this.release((type, payload) -> replay(user, type, payload));
    }

    void release(final BiConsumer<ClientboundBedrockPackets, byte[]> receiver) {
        this.holdsAll = false;
        // Replayed world packets can return to this queue, so replay a detached snapshot.
        final WorldPacketBuffer held = new WorldPacketBuffer();
        this.drain(held::queue);
        held.drain(receiver);
    }

    public void awaitClient(final UserConnection user) {
        user.put(this);
        // Java handles this ping on the login packet thread, after Fabric registers its play channels.
        user.get(PacketSyncStorage.class).syncWithClient(() -> {
            if (!user.getChannel().isActive() || user.get(WorldPacketBuffer.class) != this) {
                return;
            }
            user.remove(WorldPacketBuffer.class);
            this.drain(user);
        });
    }

    public void queue(final ClientboundBedrockPackets type, final byte[] payload) {
        if (this.packets.size() == MAX_PACKETS || payload.length > MAX_BYTES - this.bytes) {
            throw new IllegalStateException("World packets exceeded the Java initialization buffer");
        }
        this.packets.add(new Packet(Objects.requireNonNull(type), payload.clone()));
        this.bytes += payload.length;
    }

    public void drain(final UserConnection user) {
        this.drain((type, payload) -> replay(user, type, payload));
    }

    public void drain(final BiConsumer<ClientboundBedrockPackets, byte[]> receiver) {
        final Set<Packet> superseded = supersededMoves(this.packets);
        Packet packet;
        while ((packet = this.packets.poll()) != null) {
            this.bytes -= packet.payload.length;
            if (!superseded.contains(packet)) {
                receiver.accept(packet.type, packet.payload);
            }
        }
    }

    /**
     * Finds held absolute moves that a later absolute move of the same actor replaces before Java can show either.
     * A long Java reload holds hundreds of these, and translating each one delays the first terrain.
     * Teleports and forced moves stay, because they change how the later position is applied.
     * Spawning, removing or linking any actor ends the search, so no move crosses those packets.
     */
    private static Set<Packet> supersededMoves(final Collection<Packet> packets) {
        final Set<Packet> superseded = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<Long> movedLater = new HashSet<>();
        final Packet[] ordered = packets.toArray(Packet[]::new);
        for (int i = ordered.length - 1; i >= 0; i--) {
            final Packet packet = ordered[i];
            if (MOVE_BARRIERS.contains(packet.type)) {
                movedLater.clear();
            } else if (packet.type == ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE) {
                final ByteBuf input = Unpooled.wrappedBuffer(packet.payload);
                final long runtimeId;
                final short flags;
                try {
                    runtimeId = BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(input);
                    flags = input.readUnsignedByte();
                } catch (final RuntimeException malformed) {
                    // Let the translator report the malformed packet in its original place.
                    continue;
                }
                if (!movedLater.add(runtimeId) && (flags & (TELEPORT_FLAG | FORCE_MOVE_FLAG)) == 0) {
                    superseded.add(packet);
                }
            }
        }
        return superseded;
    }

    private static void replay(final UserConnection user, final ClientboundBedrockPackets type, final byte[] payload) {
        final ByteBuf input = Unpooled.wrappedBuffer(payload);
        try {
            PacketFactory.replayClientbound(PacketWrapper.create(type, input, user));
        } finally {
            input.release();
        }
    }

    public int packetCount() {
        return this.packets.size();
    }

    private record Packet(ClientboundBedrockPackets type, byte[] payload) {
    }

}
