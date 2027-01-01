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
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.pistonmaster.stackanvil.blocks.CustomBlockOffset;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.LivingEntity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.PlayerActionPacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorLinkType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PassengerOfBlockArguments_EmoteType;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.model.EntityLink;
import net.raphimc.viabedrock.protocol.model.PassengerOfBlocks;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

final class PassengerOfBlockPacketsTest {

    private static final long UNIQUE_ID = -7;
    private static final PassengerOfBlocks SEAT = new PassengerOfBlocks(new BlockPosition(10, 64, -3),
            new Position3f(0.5F, 0.25F, 0.5F), 270F, 45F, PassengerOfBlockArguments_EmoteType.Riding);

    @Test
    void spawnPreservesDistinctBodyYawUntilOverriddenByTheSeat() {
        final var context = new Context();
        final var channels = new ChannelStorage();
        when(context.user.get(ChannelStorage.class)).thenReturn(channels);
        final var actor = mock(LivingEntity.class);
        final var uuid = UUID.randomUUID();
        when(actor.user()).thenReturn(context.user);
        when(actor.javaUuid()).thenReturn(uuid);
        final PacketWrapper payload = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, context.user)).thenReturn(payload);
            EntityPackets.sendSpawnBodyYaw(actor, 12.8375F, null);
            channels.addChannels(List.of("viabedrock:spawn_body_yaw"));
            EntityPackets.sendSpawnBodyYaw(actor, Float.NaN, null);
            packets.verifyNoInteractions();
            EntityPackets.sendSpawnBodyYaw(actor, 12.8375F, null);
            EntityPackets.sendSpawnBodyYaw(actor, 12.8375F, SEAT);
            verify(payload, times(2)).write(Types.UUID, uuid);
            verify(payload).write(Types.FLOAT, 12.8375F);
            verify(payload).write(Types.FLOAT, 270F);
            verify(payload, times(2)).send(BedrockProtocol.class);
        }
    }

    @Test
    void seatedActorMovesToTheBlockCornerPlusOffsetAndFacesTheSeat() throws Exception {
        final var context = new Context();
        final Entity actor = new Entity(context.user, UNIQUE_ID, 3, "minecraft:pig", 41, UUID.randomUUID(), EntityTypes26_4.PIG);
        actor.setPosition(new Position3f(1, 2, 3));
        actor.setRotation(new Position3f(-20F, 10F, 30F));
        when(context.tracker.getEntityByUid(UNIQUE_ID)).thenReturn(actor);

        try (var packets = mockStatic(PacketFactory.class)) {
            final ByteBuf output = context.translate(SEAT);
            try {
                assertEquals(ClientboundPackets26_4.ENTITY_POSITION_SYNC.getId(), Types.VAR_INT.read(output));
                assertEquals(41, Types.VAR_INT.read(output));
                assertEquals(1, Types.VAR_INT.read(output));
                assertEquals(1, Types.VAR_INT.read(output));
                assertEquals(10.5D, Types.DOUBLE.read(output));
                assertEquals(64.25D, Types.DOUBLE.read(output));
                assertEquals(-2.5D, Types.DOUBLE.read(output));
                assertEquals(3, Types.VAR_INT.read(output));
                assertFalse(output.readBoolean());
                assertEquals(270F, Types.FLOAT.read(output));
                assertEquals(-20F, Types.FLOAT.read(output));
                assertEquals(270F, Types.FLOAT.read(output));
                assertFalse(output.readBoolean());
                assertFalse(output.isReadable());
            } finally {
                output.release();
            }
            assertEquals(new Position3f(-20F, 270F, 270F), actor.rotation());
            packets.verify(() -> PacketFactory.sendJavaRotateHead(context.user, actor));
            packets.verify(() -> PacketFactory.sendJavaEntityMotion(context.user, actor, Position3f.ZERO));
        }
    }

    @Test
    void invalidSeatCoordinatesCannotDetachOrMoveTheRider() throws Exception {
        final var context = new Context();
        final Entity actor = new Entity(context.user, UNIQUE_ID, 3, "minecraft:pig", 41, UUID.randomUUID(), EntityTypes26_4.PIG);
        actor.setPosition(new Position3f(1, 2, 3));
        when(context.tracker.getEntityByUid(UNIQUE_ID)).thenReturn(actor);

        try (var packets = mockStatic(PacketFactory.class)) {
            assertNull(context.translate(new PassengerOfBlocks(SEAT.position(), new Position3f(Float.NaN, 0, 0),
                    SEAT.rotation(), SEAT.rotationLimit(), SEAT.emote())));
            assertNull(context.translate(new PassengerOfBlocks(SEAT.position(), SEAT.offset(),
                    Float.POSITIVE_INFINITY, SEAT.rotationLimit(), SEAT.emote())));
            verify(context.tracker, never()).detachForBlockSeat(actor);
            assertEquals(new Position3f(1, 2, 3), actor.position());
            packets.verifyNoInteractions();
        }
    }

    @Test
    void changedStairOrientationReleasesOnlyTheCurrentSeatAfterItsSectionLoads() {
        final var context = new Context();
        final var channels = new ChannelStorage();
        channels.addChannels(List.of("viabedrock:block_seat_state"));
        when(context.user.get(ChannelStorage.class)).thenReturn(channels);
        final var chunks = mock(ChunkTracker.class);
        final var blocks = mock(BlockStateRewriter.class);
        when(context.user.get(ChunkTracker.class)).thenReturn(chunks);
        when(context.user.get(BlockStateRewriter.class)).thenReturn(blocks);
        final var section = mock(BedrockChunkSection.class);
        when(chunks.getChunkSection(SEAT.position())).thenReturn(null, section);
        when(section.hasPendingBlockUpdates()).thenReturn(true, false);
        when(chunks.getBlockState(SEAT.position())).thenReturn(1, 2, 3);
        when(blocks.blockState(1)).thenReturn(stairs(1));
        when(blocks.blockState(2)).thenReturn(stairs(1));
        when(blocks.blockState(3)).thenReturn(stairs(0));
        final var actor = mock(ClientPlayerEntity.class);
        when(actor.user()).thenReturn(context.user);
        doCallRealMethod().when(actor).trackBlockSeat(any());
        doCallRealMethod().when(actor).checkBlockSeat();
        final PacketWrapper payload = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, context.user)).thenReturn(payload);
            actor.trackBlockSeat(stairSeat(0x3BD246CFE0CEF8FBL));
            actor.trackBlockSeat(stairSeat(0x06264B46B7D695DDL));
            for (int tick = 0; tick < 4; tick++) {
                actor.checkBlockSeat();
            }
            verifyNoInteractions(payload);
            actor.checkBlockSeat();
            actor.checkBlockSeat();
            verify(payload).write(Types.BYTE, (byte) -1);
            verify(payload).send(BedrockProtocol.class);
            verify(actor).replaceBlockSeatView(null);
            verify(actor, never()).setPosition(any());
        }
    }

    private static PassengerOfBlocks stairSeat(final long identity) {
        return new PassengerOfBlocks(SEAT.position(), SEAT.offset(), SEAT.rotation(), SEAT.rotationLimit(), SEAT.emote(), identity, new UUID(0, 0));
    }

    private static BedrockBlockState stairs(final int direction) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("name", "minecraft:oak_stairs");
        tag.putInt("version", 18168865);
        final CompoundTag states = new CompoundTag();
        states.putInt("weirdo_direction", direction);
        states.putByte("upside_down_bit", (byte) 0);
        states.putString("minecraft:corner", "none");
        tag.put("states", states);
        return BedrockBlockState.fromNbt(tag);
    }

    @Test
    void uprightBlockSeatIsDistinctFromLeavingTheSeatOnCapableClients() {
        final var context = new Context();
        final var channels = new ChannelStorage();
        when(context.user.get(ChannelStorage.class)).thenReturn(channels);
        final var actor = mock(PlayerEntity.class);
        when(actor.user()).thenReturn(context.user);
        final UUID uuid = UUID.randomUUID();
        when(actor.javaUuid()).thenReturn(uuid);
        final var upright = new PassengerOfBlocks(SEAT.position(), SEAT.offset(), SEAT.rotation(), SEAT.rotationLimit(),
                PassengerOfBlockArguments_EmoteType.Standing);
        final PacketWrapper payload = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, context.user)).thenReturn(payload);
            channels.addChannels(List.of("viabedrock:block_seat_pose"));
            PassengerOfBlockPackets.sendPlayerPose(actor, upright);
            verify(payload).write(Types.BOOLEAN, false);
            channels.addChannels(List.of("viabedrock:block_seat_state"));
            PassengerOfBlockPackets.sendPlayerPose(actor, upright);
            PassengerOfBlockPackets.sendPlayerPose(actor, SEAT);
            PassengerOfBlockPackets.sendPlayerPose(actor, null);
            verify(payload, times(3)).write(Types.STRING, "viabedrock:block_seat_state");
            verify(payload).write(Types.BYTE, (byte) 0);
            verify(payload).write(Types.BYTE, (byte) 1);
            verify(payload).write(Types.BYTE, (byte) -1);
            verify(payload, times(4)).send(BedrockProtocol.class);
        }
    }

    @Test
    void leavingTheSeatKeepsTheActorInPlace() throws Exception {
        final var context = new Context();
        final Entity actor = new Entity(context.user, UNIQUE_ID, 3, "minecraft:pig", 41, UUID.randomUUID(), EntityTypes26_4.PIG);
        actor.setPosition(new Position3f(10.5F, 64.25F, -2.5F));
        when(context.tracker.getEntityByUid(UNIQUE_ID)).thenReturn(actor);

        assertNull(context.translate(null));
        assertEquals(new Position3f(10.5F, 64.25F, -2.5F), actor.position());
    }

    @Test
    void localSeatKeepsFreeLookAndAppliesThePriorLimitOnlyOnReplacement() throws Exception {
        final var context = new Context();
        final var player = mock(ClientPlayerEntity.class, CALLS_REAL_METHODS);
        doReturn(context.user).when(player).user();
        player.setRotation(new Position3f(15F, 0F, 0F));
        doNothing().when(player).setPosition(any());
        doNothing().when(player).writePlayerPositionPacketToClient(any(), any(), anyBoolean());
        when(context.tracker.getEntityByUid(UNIQUE_ID)).thenReturn(player);
        when(context.tracker.getClientPlayer()).thenReturn(player);
        final var predictions = new PlayerPredictionStorage();
        predictions.configureHistory(10);
        predictions.remember(27, null);
        when(context.user.get(PlayerPredictionStorage.class)).thenReturn(predictions);
        assertTrue(predictions.acceptsCorrectionTick(27));

        final ByteBuf output = context.translate(SEAT);
        try {
            assertEquals(ClientboundPackets26_4.PLAYER_POSITION.getId(), Types.VAR_INT.read(output));
        } finally {
            output.release();
        }
        assertFalse(predictions.acceptsCorrectionTick(27));
        verify(player).setPosition(new Position3f(10.5F, 64.25F, -2.5F));
        assertEquals(new Position3f(15F, 0F, 0F), player.rotation());
        verify(player).writePlayerPositionPacketToClient(any(), same(Relative.ROTATION), eq(true));

        final var opposite = new PassengerOfBlocks(SEAT.position(), SEAT.offset(), 90F, 45F, SEAT.emote());
        context.translate(opposite).release();
        assertEquals(new Position3f(15F, -22.5F, -22.5F), player.rotation());
        verify(player).writePlayerPositionPacketToClient(any(), same(Relative.NONE), eq(true));

        assertNull(context.translate(null));
        context.translate(SEAT).release();
        assertEquals(new Position3f(15F, -22.5F, -22.5F), player.rotation());
    }

    @Test
    void blockSeatSupersedesCurrentAndPendingRides() throws Exception {
        final var context = new Context();
        final var tracker = new EntityTracker(context.user);
        when(context.user.get(EntityTracker.class)).thenReturn(tracker);
        final var vehicle = tracker.addEntity(11, 101, "minecraft:pig", EntityTypes26_4.PIG);
        final var passenger = tracker.addEntity(UNIQUE_ID, 102, "minecraft:pig", EntityTypes26_4.PIG);
        final var other = tracker.addEntity(13, 103, "minecraft:pig", EntityTypes26_4.PIG);
        tracker.applyEntityLink(new EntityLink(11, UNIQUE_ID, ActorLinkType.Riding, false, false, 0F));
        tracker.applyEntityLink(new EntityLink(11, 13, ActorLinkType.Passenger, false, false, 0F));
        tracker.drainPassengerUpdates();
        tracker.applyEntityLink(new EntityLink(12, UNIQUE_ID, ActorLinkType.Riding, false, false, 0F));

        try (var packets = mockStatic(PacketFactory.class);
             var actions = mockStatic(PlayerActionPacketFactory.class)) {
            context.translate(SEAT).release();
            assertEquals(-1, passenger.mountEntityRuntimeId());
            assertEquals(1, vehicle.passengers().size());
            assertEquals(other.uniqueId(), vehicle.passengers().getFirst());
            actions.verify(() -> PlayerActionPacketFactory.sendJavaSetPassengers(context.user, vehicle));
        }
        final var late = tracker.addEntity(12, 104, "minecraft:pig", EntityTypes26_4.PIG);
        assertTrue(late.passengers().isEmpty());
        assertEquals(-1, passenger.mountEntityRuntimeId());
        assertEquals(101, other.mountEntityRuntimeId());
    }

    @Test
    void immediateRemoteUnlinkPlacesTheRiderAtTheVehicleFeetEvenBeforeTheFirstRideTick() throws Exception {
        final var context = new Context();
        final var tracker = new EntityTracker(context.user);
        when(context.user.get(EntityTracker.class)).thenReturn(tracker);
        final var vehicle = tracker.addEntity(11, 101, "minecraft:pig", EntityTypes26_4.PIG);
        vehicle.setJavaPosition(new Position3f(1.75F, 110F, 6.5F));
        final var player = tracker.addEntity(new PlayerEntity(context.user, 102, tracker.getNextJavaEntityId(), UUID.randomUUID(),
                new PlayerAbilities(UNIQUE_ID, (byte) 0, (byte) 0)), false);
        player.setJavaPosition(new Position3f(0.5F, 110F, 4.5F));
        player.setRotation(new Position3f(0F, 90F, 90F));
        try (var packets = mockStatic(PacketFactory.class);
             var actions = mockStatic(PlayerActionPacketFactory.class)) {
            assertNull(context.link(11, ActorLinkType.Riding));
            assertNull(context.link(12, ActorLinkType.None));
            assertEquals(101, player.mountEntityRuntimeId());
            final ByteBuf output = context.link(11, ActorLinkType.None);
            assertNotNull(output);
            try {
                assertEquals(ClientboundPackets26_4.ENTITY_POSITION_SYNC.getId(), Types.VAR_INT.read(output));
                assertEquals(player.javaId(), Types.VAR_INT.read(output));
                Types.VAR_INT.read(output);
                Types.VAR_INT.read(output);
                assertEquals(1.75, output.readDouble());
                assertEquals(110, output.readDouble());
                assertEquals(6.5, output.readDouble());
            } finally {
                output.release();
            }
            assertEquals(vehicle.javaPosition(), player.javaPosition());
            assertEquals(-1, player.mountEntityRuntimeId());
            assertNull(context.link(11, ActorLinkType.None));
        }
    }

    @Test
    void riderInitiatedExitUsesTheOppositeSideWhenTheFirstExitIsBlocked() throws Exception {
        assertRiderExit(pos -> pos.z() == 5, false, new Position3f(1.75F, 110F, 7.5F));
    }

    @Test
    void riderCanExitDiagonallyPastTheEndOfTwoWalls() throws Exception {
        assertRiderExit(pos -> (pos.z() == 5 || pos.z() == 7) && (pos.x() == 1 || pos.x() == 2),
                true, new Position3f(0.75F, 110F, 5.5F));
    }

    @Test
    void eastboundRiderExitsSouthButTeleportsAndOldMotionDoNotSteerTheExit() throws Exception {
        final Position3f north = new Position3f(1.75F, 110F, 5.5F);
        assertRiderExit(pos -> false, false, new Position3f(1.75F, 110F, 7.5F), vehicle -> moveEast(vehicle, false));
        assertRiderExit(pos -> false, false, north, vehicle -> moveEast(vehicle, true));
        assertRiderExit(pos -> false, false, north, vehicle -> {
            moveEast(vehicle, false);
            vehicle.tick();
            vehicle.tick();
        });
    }

    private static void moveEast(final Entity vehicle, final boolean teleport) {
        final Position3f destination = vehicle.position();
        vehicle.setPosition(destination.subtract(0.25F, 0F, 0F));
        vehicle.admitSpatialUpdate(destination, (short) (teleport ? 2 : 0), 0);
        vehicle.setPosition(destination);
    }

    private static void assertRiderExit(final Predicate<BlockPosition> wall, final boolean immediate, final Position3f expected) throws Exception {
        assertRiderExit(wall, immediate, expected, vehicle -> { });
    }

    private static void assertRiderExit(final Predicate<BlockPosition> wall, final boolean immediate, final Position3f expected,
                                        final Consumer<Entity> movement) throws Exception {
        final var context = new Context();
        final var tracker = new EntityTracker(context.user);
        when(context.user.get(EntityTracker.class)).thenReturn(tracker);
        final var vehicle = tracker.addEntity(11, 101, "minecraft:pig", EntityTypes26_4.PIG);
        vehicle.setJavaPosition(new Position3f(1.75F, 110F, 6.5F));
        final var player = tracker.addEntity(new PlayerEntity(context.user, 102, tracker.getNextJavaEntityId(), UUID.randomUUID(),
                new PlayerAbilities(UNIQUE_ID, (byte) 0, (byte) 0)), false);
        player.setJavaPosition(new Position3f(0.5F, 110F, 4.5F));
        player.setRotation(new Position3f(0F, 90F, 90F));
        vehicle.setRotation(Position3f.ZERO);
        final var chunks = mock(ChunkTracker.class);
        final var blocks = mock(BlockStateRewriter.class);
        when(context.user.get(ChunkTracker.class)).thenReturn(chunks);
        when(context.user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(chunks.getBlockState(any(BlockPosition.class))).thenAnswer(invocation -> {
            final BlockPosition pos = invocation.getArgument(0);
            return pos.y() < 110 || wall.test(pos) ? 1 : 0;
        });
        when(blocks.blockGeometry(0)).thenReturn(new NativeBlockGeometry(List.of(), CustomBlockOffset.NONE));
        when(blocks.blockGeometry(1)).thenReturn(new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(0, 0, 0, 1, 1, 1)), CustomBlockOffset.NONE));
        try (var packets = mockStatic(PacketFactory.class);
             var actions = mockStatic(PlayerActionPacketFactory.class)) {
            assertNull(context.link(11, ActorLinkType.Riding));
            movement.accept(vehicle);
            final ByteBuf input = Unpooled.buffer();
            BedrockTypes.ENTITY_LINK.write(input, new EntityLink(11, UNIQUE_ID, ActorLinkType.None, immediate, true, 0F));
            final ByteBuf output = context.translate(ClientboundBedrockPackets.SET_ENTITY_LINK, input);
            assertNotNull(output);
            output.release();
            assertEquals(expected, player.javaPosition());
            assertEquals(-1, player.mountEntityRuntimeId());
        }
    }

    @Test
    void incompleteOrExtendedSeatDoesNotDetachTheRider() throws Exception {
        final var context = new Context();
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_LONG.write(input, UNIQUE_ID);
            BedrockTypes.OPTIONAL_PASSENGER_OF_BLOCKS.write(input, SEAT);
            final int size = input.readableBytes();
            input.writeByte(0);
            for (final int length : new int[]{size - 24, size - 1, size + 1}) {
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.SET_PASSENGER_OF_BLOCK, input.slice(0, length), context.user);
                context.protocol.translate(packet);
                assertTrue(packet.isCancelled());
            }
            verifyNoInteractions(context.tracker);
        } finally {
            input.release();
        }
    }

    @Test
    void negotiatedSeatSnapFollowsThePositionOfTheSameActor() throws Exception {
        final var context = new Context();
        final var actor = new Entity(context.user, UNIQUE_ID, 3, "minecraft:pig", 41, UUID.randomUUID(), EntityTypes26_4.PIG);
        actor.setPosition(new Position3f(1, 2, 3));
        actor.setRotation(new Position3f(-20F, 10F, 30F));
        when(context.tracker.getEntityByUid(UNIQUE_ID)).thenReturn(actor);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of("viabedrock:block_seat"));
        when(context.user.get(ChannelStorage.class)).thenReturn(channels);
        final var packet = spy(new PacketWrapperImpl(ClientboundBedrockPackets.SET_PASSENGER_OF_BLOCK, null, context.user));
        packet.write(BedrockTypes.VAR_LONG, UNIQUE_ID);
        packet.write(BedrockTypes.OPTIONAL_PASSENGER_OF_BLOCKS, SEAT);
        packet.write(Types.REMAINING_BYTES, new byte[0]);
        packet.resetReader();
        doAnswer(call -> {
            assertEquals(ClientboundPackets26_4.ENTITY_POSITION_SYNC, packet.getPacketType());
            assertEquals(41, packet.get(Types.VAR_INT, 0));
            assertEquals(10.5D, packet.get(Types.DOUBLE, 0));
            return null;
        }).when(packet).send(BedrockProtocol.class);
        try (var packets = mockStatic(PacketFactory.class)) {
            context.protocol.translate(packet);
        }
        verify(packet).send(BedrockProtocol.class);
        assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
        assertEquals("viabedrock:block_seat", packet.get(Types.STRING, 0));
        assertEquals(actor.javaUuid(), packet.get(Types.UUID, 0));
    }

    private static final class Context {
        private final UserConnection user = mock(UserConnection.class);
        private final EntityTracker tracker = mock(EntityTracker.class);
        private final TestProtocol protocol = new TestProtocol();

        private Context() {
            final var info = mock(ProtocolInfo.class);
            when(info.protocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
            when(info.serverProtocolVersion()).thenReturn(ProtocolVersion.v26_4_1);
            when(this.user.getProtocolInfo()).thenReturn(info);
            when(this.user.get(EntityTracker.class)).thenReturn(this.tracker);
        }

        private ByteBuf link(final long vehicle, final ActorLinkType type) throws Exception {
            final ByteBuf input = Unpooled.buffer();
            BedrockTypes.ENTITY_LINK.write(input, new EntityLink(vehicle, UNIQUE_ID, type, true, false, 0F));
            return this.translate(ClientboundBedrockPackets.SET_ENTITY_LINK, input);
        }

        private ByteBuf translate(final PassengerOfBlocks seat) throws Exception {
            final ByteBuf input = Unpooled.buffer();
            BedrockTypes.VAR_LONG.write(input, UNIQUE_ID);
            BedrockTypes.OPTIONAL_PASSENGER_OF_BLOCKS.write(input, seat);
            return this.translate(ClientboundBedrockPackets.SET_PASSENGER_OF_BLOCK, input);
        }

        /** Returns the Java packet bytes, or null when the packet is cancelled. */
        private ByteBuf translate(final ClientboundBedrockPackets type, final ByteBuf input) throws Exception {
            final ByteBuf output = Unpooled.buffer();
            try {
                final var packet = new PacketWrapperImpl(type, input, this.user);
                this.protocol.translate(packet);
                assertEquals(0, input.readableBytes());
                if (packet.isCancelled()) {
                    return null;
                }
                packet.writeToBuffer(output);
                return Unpooled.wrappedBuffer(ByteBufUtil.getBytes(output));
            } finally {
                input.release();
                output.release();
            }
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            PassengerOfBlockPackets.register(this);
            InteractionPackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}
