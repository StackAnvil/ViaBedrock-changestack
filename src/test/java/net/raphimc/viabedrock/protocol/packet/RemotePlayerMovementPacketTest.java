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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.RemotePlayerMovement;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RemotePlayerMovementPacketTest {

    @Test
    void malformedPlayerMovesPreserveHeadRotationAndPosition() throws Exception {
        final var fixture = new Fixture();
        try (var packets = mockStatic(PacketWrapper.class);
             var helpers = mockStatic(PacketFactory.class)) {
            fixture.capture(packets);
            final var input = Unpooled.buffer();
            try {
                fixture.playerMove(input, 3, 0);
                fixture.translate(ClientboundBedrockPackets.MOVE_PLAYER, input);
                final var rotation = fixture.player.rotation();
                final var position = fixture.player.position();
                fixture.receipts.clear();
                for (int attempt = 0; attempt < 4; attempt++) {
                    input.clear();
                    fixture.playerMove(input, attempt == 0 ? 255 : 0, 0);
                    switch (attempt) {
                        case 1 -> input.writerIndex(input.writerIndex() - 1); // unfinished tick
                        case 2 -> input.writeByte(0); // trailing data
                        case 3 -> input.setBoolean(input.writerIndex() - 3, true); // teleport details on a normal move
                    }
                    assertTrue(fixture.translate(ClientboundBedrockPackets.MOVE_PLAYER, input).isCancelled());
                    assertEquals(rotation, fixture.player.rotation());
                    assertEquals(position, fixture.player.position());
                    assertTrue(fixture.receipts.isEmpty());
                }
            } finally {
                input.release();
            }
        }
    }

    @Test
    void rejectsNonFiniteActorUpdatesBeforeTheyPolluteTheNextSparseMove() throws Exception {
        final var fixture = new Fixture();
        final var invalid = new Position3f(2F, Float.NaN, 3F);
        final var received = fixture.player.lastReceivedPosition();
        final var input = Unpooled.buffer();
        try {
            for (final var type : List.of(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, ClientboundBedrockPackets.MOVE_ENTITY_DELTA,
                    ClientboundBedrockPackets.MOVE_PLAYER, ClientboundBedrockPackets.SET_ENTITY_MOTION)) {
                input.clear();
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, fixture.player.runtimeId());
                switch (type) {
                    case MOVE_ENTITY_ABSOLUTE -> {
                        input.writeByte(0);
                        BedrockTypes.POSITION_3F.write(input, invalid);
                        input.writeZero(3);
                    }
                    case MOVE_ENTITY_DELTA -> {
                        input.writeBoolean(false).writeBoolean(true).writeFloatLE(Float.NEGATIVE_INFINITY);
                        input.writeZero(8);
                        BedrockTypes.UNSIGNED_VAR_LONG.write(input, 3L);
                    }
                    case MOVE_PLAYER -> {
                        BedrockTypes.POSITION_3F.write(input, new Position3f(1, 2, 3));
                        BedrockTypes.POSITION_3F.write(input, invalid);
                        input.writeZero(4);
                        BedrockTypes.UNSIGNED_VAR_LONG.write(input, 4L);
                    }
                    case SET_ENTITY_MOTION -> {
                        BedrockTypes.POSITION_3F.write(input, invalid);
                        BedrockTypes.UNSIGNED_VAR_LONG.write(input, 0L);
                    }
                }
                assertTrue(fixture.translate(type, input).isCancelled(), type.name());
                assertFalse(input.isReadable());
                assertEquals(received, fixture.player.lastReceivedPosition());
                assertEquals(Position3f.ZERO, fixture.player.position());
            }
        } finally {
            input.release();
        }
    }

    @Test
    void registeredMovementHandlersDeliverModesAndExactJavaTargets() throws Exception {
        final var fixture = new Fixture();
        try (var packets = mockStatic(PacketWrapper.class);
             var helpers = mockStatic(PacketFactory.class)) {
            fixture.capture(packets);
            for (int mode = 0; mode <= 3; mode++) {
                fixture.receipts.clear();
                final var input = Unpooled.buffer();
                try {
                    fixture.playerMove(input, mode, mode == 1 ? 102 : 0);
                    final var packet = fixture.translate(ClientboundBedrockPackets.MOVE_PLAYER, input);
                    assertFalse(input.isReadable());
                    final var receipt = fixture.receipts.getFirst();
                    assertEquals(1, fixture.receipts.size());
                    assertEquals(mode, receipt.mode());
                    assertEquals(mode == 1, receipt.riding());
                    assertEquals(fixture.player.nativeActorSnapshot().lifetime(), receipt.lifetime());
                    assertEquals(fixture.player.javaUuid(), receipt.uuid());
                    assertEquals(receipt.javaTarget(), target(packet));
                    assertEquals(Position3f.ZERO, fixture.player.lastReceivedPosition());
                    if (mode == 3) {
                        assertEquals(new Position3f(22.75F, 135, -135), receipt.rotation());
                        assertEquals(90F, receipt.javaTarget().yaw());
                        assertEquals(22.5F, receipt.javaTarget().pitch());
                        assertEquals(new Position3f(37, 123, 19), receipt.position());
                        assertEquals(new Position3f(1.5F, 73.24002F, 4.5F), fixture.player.position());
                    }
                } finally {
                    input.release();
                }
            }
            for (boolean delta : new boolean[]{false, true}) {
                fixture.receipts.clear();
                final var input = Unpooled.buffer();
                try {
                    BedrockTypes.UNSIGNED_VAR_LONG.write(input, fixture.player.runtimeId());
                    if (delta) {
                        input.writeBoolean(true);
                        BedrockTypes.FLOAT_LE.write(input, 2.5F);
                        input.writeBoolean(false).writeBoolean(false);
                        input.writeBoolean(false).writeBoolean(false).writeBoolean(false);
                        input.writeBoolean(true).writeBoolean(false).writeBoolean(false).writeBoolean(true);
                        BedrockTypes.UNSIGNED_VAR_LONG.write(input, -1L);
                    } else {
                        input.writeByte(1);
                        BedrockTypes.POSITION_3F.write(input, new Position3f(1.5F, 73.24002F, 4.5F));
                        input.writeByte(16).writeByte(64).writeByte(32);
                    }
                    final var packet = fixture.translate(delta ? ClientboundBedrockPackets.MOVE_ENTITY_DELTA : ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, input);
                    final var receipt = fixture.receipts.getFirst();
                    assertEquals(1, fixture.receipts.size());
                    assertEquals(RemotePlayerMovement.ACTOR, receipt.mode());
                    assertEquals(delta ? -1L : 0L, receipt.duration());
                    assertEquals(delta ? 249 : 1, receipt.flags());
                    assertEquals(receipt.javaTarget(), target(packet));
                    assertFalse(input.isReadable());
                } finally {
                    input.release();
                }
            }
        }
    }

    @Test
    void unnegotiatedOrUnpublishedActorsKeepLegacyPackets() throws Exception {
        for (int state = 0; state < 4; state++) {
            final var fixture = new Fixture();
            if (state == 0) {
                fixture.channels.removeChannels(Set.of(RemotePlayerMovement.CHANNEL));
            }
            if (state == 1) {
                when(fixture.tracker.nativeActorsJoined()).thenReturn(false);
            }
            if (state == 2) {
                when(fixture.tracker.getEntityByUid(fixture.player.uniqueId())).thenReturn(null);
            }
            if (state == 3) {
                final var local = new ClientPlayerEntity(fixture.user, 101, new UUID(5, 6), new PlayerAbilities(23, (byte) 0, (byte) 0));
                when(fixture.tracker.getEntityByRid(101)).thenReturn(local);
            }
            try (var packets = mockStatic(PacketWrapper.class);
                 var helpers = mockStatic(PacketFactory.class)) {
                fixture.capture(packets);
                final var input = Unpooled.buffer();
                try {
                    fixture.playerMove(input, 0, 0);
                    assertEquals(ClientboundPackets26_4.ENTITY_POSITION_SYNC, fixture.translate(ClientboundBedrockPackets.MOVE_PLAYER, input).getPacketType());
                    assertTrue(fixture.receipts.isEmpty());
                } finally {
                    input.release();
                }
                fixture.boat.sendRemotePlayerMovement(0, false, (short) 0, 3);
                assertTrue(fixture.receipts.isEmpty());
            }
        }
    }

    private static RemotePlayerMovement.JavaTarget target(final PacketWrapper packet) throws Exception {
        final var bytes = Unpooled.buffer();
        try {
            packet.writeToBuffer(bytes);
            final int type = Types.VAR_INT.readPrimitive(bytes);
            assertEquals(7, Types.VAR_INT.readPrimitive(bytes));
            if (type == ClientboundPackets26_4.MOVE_ENTITY_ROT.getId()) {
                final boolean ground = bytes.readBoolean();
                final var target = new RemotePlayerMovement.JavaTarget(false, 0, 0, 0,
                        MathUtil.byte2Float(bytes.readByte()), MathUtil.byte2Float(bytes.readByte()), ground);
                assertFalse(bytes.isReadable());
                return target;
            }
            assertEquals(ClientboundPackets26_4.ENTITY_POSITION_SYNC.getId(), type);
            assertEquals(1, Types.VAR_INT.readPrimitive(bytes));
            assertEquals(1, Types.VAR_INT.readPrimitive(bytes));
            final double x = bytes.readDouble();
            final double y = bytes.readDouble();
            final double z = bytes.readDouble();
            assertEquals(3, Types.VAR_INT.readPrimitive(bytes));
            assertFalse(bytes.readBoolean());
            final float yaw = bytes.readFloat();
            final float pitch = bytes.readFloat();
            bytes.readFloat(); // head yaw
            final var target = new RemotePlayerMovement.JavaTarget(true, x, y, z, yaw, pitch, bytes.readBoolean());
            assertFalse(bytes.isReadable());
            return target;
        } finally {
            bytes.release();
        }
    }

    private static final class Fixture {
        private final UserConnection user = mock(UserConnection.class);
        private final EntityTracker tracker = spy(new EntityTracker(this.user));
        private final ChannelStorage channels = new ChannelStorage();
        private final PlayerEntity player;
        private final Entity boat;
        private final List<RemotePlayerMovement> receipts = new ArrayList<>();

        private Fixture() {
            final var info = mock(ProtocolInfo.class);
            when(info.protocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
            when(info.serverProtocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
            when(this.user.get(any())).thenAnswer(call -> mock((Class<?>) call.getArgument(0)));
            when(this.user.getProtocolInfo()).thenReturn(info);
            when(info.getServerState()).thenReturn(State.PLAY);
            when(this.user.get(EntityTracker.class)).thenReturn(this.tracker);
            when(this.user.get(ChannelStorage.class)).thenReturn(this.channels);
            when(this.tracker.nativeActorsJoined()).thenReturn(false);
            this.channels.addChannels(Set.of(NativeActorMessage.CURRENT_CHANNEL, RemotePlayerMovement.CHANNEL));
            this.player = new PlayerEntity(this.user, 101, 7, new UUID(1, 2), new PlayerAbilities(21, (byte) 0, (byte) 0));
            this.tracker.addEntity(this.player, false);
            when(this.tracker.getEntityByUid(this.player.uniqueId())).thenReturn(this.player);
            this.boat = new Entity(this.user, 22, 102, "minecraft:boat", 8, new UUID(3, 4), EntityTypes26_4.OAK_BOAT);
            this.tracker.addEntity(this.boat, false);
            this.player.setPosition(Position3f.ZERO);
            this.player.setRotation(Position3f.ZERO);
            when(this.tracker.nativeActorsJoined()).thenReturn(true);
        }

        private void capture(final MockedStatic<PacketWrapper> packets) {
            packets.when(() -> PacketWrapper.create(any(PacketType.class), eq(this.user))).thenAnswer(call -> {
                final var packet = spy(new PacketWrapperImpl(call.getArgument(0), null, this.user));
                doAnswer(_ -> {
                    final var bytes = Unpooled.buffer();
                    try {
                        packet.writeToBuffer(bytes);
                        assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(bytes));
                        if (Types.STRING.read(bytes).equals(RemotePlayerMovement.CHANNEL)) {
                            this.receipts.add(RemotePlayerMovement.TYPE.read(bytes));
                        }
                    } finally {
                        bytes.release();
                    }
                    return null;
                }).when(packet).send(eq(BedrockProtocol.class), eq(true));
                return packet;
            });
        }

        private void playerMove(final ByteBuf input, final int mode, final long riding) {
            BedrockTypes.UNSIGNED_VAR_LONG.write(input, this.player.runtimeId());
            BedrockTypes.POSITION_3F.write(input, mode == 3 ? new Position3f(37, 123, 19) : new Position3f(1.5F, 73.24002F, 4.5F));
            BedrockTypes.POSITION_3F.write(input, mode == 3 ? new Position3f(22.75F, 135, -135) : new Position3f(22.5F, 90, 45));
            input.writeByte(mode).writeBoolean(true);
            BedrockTypes.UNSIGNED_VAR_LONG.write(input, riding);
            input.writeBoolean(false);
            BedrockTypes.UNSIGNED_VAR_LONG.write(input, 200L);
        }

        private PacketWrapper translate(final ClientboundBedrockPackets type, final ByteBuf input) throws Exception {
            final var packet = new PacketWrapperImpl(type, input, this.user);
            new TestProtocol().translate(packet);
            return packet;
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            OtherPlayerPackets.register(this);
            EntityPackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}
