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

import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PassengerOfBlockArguments_EmoteType;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.model.PassengerOfBlocks;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/**
 * Seats actors on blocks like the native client. Starting a seat moves the actor to the block position plus the seat
 * offset, turns its yaw, head and body to the seat rotation, and stops its motion and interpolation. Leaving the seat
 * only forgets it, so the actor stays where the seat put it until the server moves it.
 */
public final class PassengerOfBlockPackets {

    private static final String BLOCK_SEAT_STATE = "viabedrock:block_seat_state";
    private static final String BLOCK_SEAT_POSE = "viabedrock:block_seat_pose";
    private static final String BLOCK_SEAT = "viabedrock:block_seat";
    private static final int INTERPOLATION_STEP_TICKS = 3;

    private PassengerOfBlockPackets() {
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.SET_PASSENGER_OF_BLOCK, ClientboundPackets26_4.ENTITY_POSITION_SYNC, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final long passengerUniqueId;
            final PassengerOfBlocks seat;
            try {
                passengerUniqueId = wrapper.read(BedrockTypes.VAR_LONG);
                seat = readSeat(wrapper);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.clearInputBuffer();
                wrapper.cancel();
                return;
            }

            final Entity entity = entityTracker.getEntityByUid(passengerUniqueId);
            if (entity == null) {
                wrapper.cancel();
                return;
            }
            if (seat == null) {
                if (entity instanceof PlayerEntity player) {
                    leaveBlockSeat(player);
                }
                wrapper.cancel();
                return;
            }
            sendPlayerPose(entity, seat);
            final boolean local = entity == entityTracker.getClientPlayer();
            final boolean turn = local && entityTracker.getClientPlayer().replaceBlockSeatView(seat);
            seat(entityTracker, entity, seat);
            InteractionPackets.sendPassengerUpdates(wrapper, entityTracker);

            if (local) {
                final PlayerPredictionStorage predictions = wrapper.user().get(PlayerPredictionStorage.class);
                if (predictions != null) {
                    predictions.clearHistory();
                }
                wrapper.setPacketType(ClientboundPackets26_4.PLAYER_POSITION);
                entityTracker.getClientPlayer().writePlayerPositionPacketToClient(wrapper, turn ? Relative.NONE : Relative.ROTATION, true);
                return;
            }

            writePassengerSnap(wrapper, entity);
        });
    }

    public static void leaveBlockSeat(final PlayerEntity player) {
        player.trackBlockSeat(null);
        if (player instanceof ClientPlayerEntity local) {
            local.replaceBlockSeatView(null);
        }
        sendPlayerPose(player, null);
    }

    static void writePassengerSnap(final PacketWrapper wrapper, final Entity entity) {
        entity.clearSpatialInterpolation();
        final Position3f position = entity.javaPosition();
        wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
        wrapper.write(Types.VAR_INT, 1); // Stepped
        wrapper.write(Types.VAR_INT, 1); // 1 step
        wrapper.write(Types.DOUBLE, (double) position.x()); // x
        wrapper.write(Types.DOUBLE, (double) position.y()); // y
        wrapper.write(Types.DOUBLE, (double) position.z()); // z
        wrapper.write(Types.VAR_INT, INTERPOLATION_STEP_TICKS);
        wrapper.write(Types.BOOLEAN, false); // start immediately
        wrapper.write(Types.FLOAT, entity.javaRotation().y()); // yaw
        wrapper.write(Types.FLOAT, entity.javaRotation().x()); // pitch
        wrapper.write(Types.FLOAT, entity.javaRotation().z()); // head yaw
        wrapper.write(Types.BOOLEAN, entity.isOnGround()); // on ground
        PacketFactory.sendJavaRotateHead(wrapper.user(), entity);
        PacketFactory.sendJavaEntityMotion(wrapper.user(), entity, Position3f.ZERO);

        // Java interpolates even a single position step. Let the add-on finish this exact move before the next tick.
        final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
        if (channels != null && channels.hasChannel(BLOCK_SEAT)) {
            wrapper.send(BedrockProtocol.class);
            wrapper.clearPacket();
            wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
            wrapper.write(Types.STRING, BLOCK_SEAT);
            wrapper.write(Types.UUID, entity.javaUuid());
        }
    }

    static void sendPlayerPose(final Entity entity, final PassengerOfBlocks seat) {
        if (!(entity instanceof PlayerEntity)) {
            return;
        }
        final ChannelStorage channels = entity.user().get(ChannelStorage.class);
        final boolean fullState = channels != null && channels.hasChannel(BLOCK_SEAT_STATE);
        if (!fullState && (channels == null || !channels.hasChannel(BLOCK_SEAT_POSE))) {
            return;
        }
        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, entity.user());
        payload.write(Types.STRING, fullState ? BLOCK_SEAT_STATE : BLOCK_SEAT_POSE);
        payload.write(Types.UUID, entity.javaUuid());
        if (fullState) {
            payload.write(Types.BYTE, (byte) (seat == null ? -1 : seat.emote().getValue()));
        } else {
            payload.write(Types.BOOLEAN, seat != null && seat.emote() == PassengerOfBlockArguments_EmoteType.Riding);
        }
        payload.send(BedrockProtocol.class);
    }

    static PassengerOfBlocks readSeat(final PacketWrapper wrapper) {
        return wrapper.read(BedrockTypes.OPTIONAL_PASSENGER_OF_BLOCKS);
    }

    /** Applies the actor state that the native client sets when the actor starts riding the block. */
    public static void seat(final EntityTracker entityTracker, final Entity entity, final PassengerOfBlocks seat) {
        entityTracker.detachForBlockSeat(entity);
        if (entity instanceof PlayerEntity player) {
            player.trackBlockSeat(seat);
        }
        if (entity != entityTracker.getClientPlayer()) {
            entity.setRotation(rotation(entity.rotation(), seat));
        }
        entity.setPosition(position(seat));
    }

    /** The native client adds the offset to the block's minimum corner. It does not center the position on the block. */
    public static Position3f position(final PassengerOfBlocks seat) {
        return new Position3f(seat.position().x() + seat.offset().x(), seat.position().y() + seat.offset().y(), seat.position().z() + seat.offset().z());
    }

    /** Pitch stays unchanged. Yaw, head yaw and body yaw all take the seat rotation in degrees. */
    public static Position3f rotation(final Position3f current, final PassengerOfBlocks seat) {
        return new Position3f(current == null ? 0F : current.x(), seat.rotation(), seat.rotation());
    }

}
