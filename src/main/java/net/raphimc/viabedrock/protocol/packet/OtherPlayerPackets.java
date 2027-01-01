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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.minecraft.GameProfile;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.ViaBedrock;
import net.pistonmaster.stackanvil.movement.MovementCorrectionTiming;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.BitSets;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PositionMode;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerLocationPacketType;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.EquipmentSlot;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.PlayerInfoUpdateAction;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.EmoteData;
import net.raphimc.viabedrock.protocol.model.EntityLink;
import net.raphimc.viabedrock.protocol.model.EntityProperties;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.PassengerOfBlocks;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.provider.SkinProvider;
import net.raphimc.viabedrock.protocol.provider.EmoteProvider;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerListStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerWaypointTracker;
import net.raphimc.viabedrock.protocol.storage.SkinChangeStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.UUID;
import java.util.logging.Level;

public final class OtherPlayerPackets {

    public static final String SHOW_PROFILE_CHANNEL = "viabedrock:show_profile";

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.LOCATOR_BAR, null, wrapper -> {
            wrapper.cancel();
            wrapper.user().get(PlayerWaypointTracker.class).applyLocatorUpdates(wrapper.read(BedrockTypes.LOCATOR_BAR));
        });
        protocol.registerClientbound(ClientboundBedrockPackets.PLAYER_LOCATION, null, wrapper -> {
            wrapper.cancel();
            final PlayerLocation location = readPlayerLocation(wrapper);
            if (location == null) {
                return;
            }
            wrapper.user().get(PlayerWaypointTracker.class).update(location.uniqueId(), location.position());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.ADD_PLAYER, ClientboundPackets26_4.ADD_ENTITY, wrapper -> {
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);

            final UUID uuid;
            final String username;
            final long entityRuntimeId;
            final String platformOnlineId;
            final Position3f position;
            final Position3f motion;
            final Position3f rotation;
            final BedrockItem item;
            final GameType gameType;
            final EntityData[] entityData;
            final EntityProperties entityProperties;
            final PlayerAbilities abilities;
            final EntityLink[] links;
            final PassengerOfBlocks seat;
            final String deviceId;
            final int buildPlatform;
            try {
                uuid = wrapper.read(BedrockTypes.UUID);
                username = wrapper.read(BedrockTypes.STRING);
                entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                platformOnlineId = wrapper.read(BedrockTypes.STRING);
                position = wrapper.read(BedrockTypes.POSITION_3F);
                motion = wrapper.read(BedrockTypes.POSITION_3F);
                rotation = wrapper.read(BedrockTypes.POSITION_3F);
                item = wrapper.read(itemRewriter.newItemType());
                gameType = GameType.getByValue(wrapper.read(BedrockTypes.VAR_INT), GameType.Undefined);
                entityData = wrapper.read(BedrockTypes.ENTITY_DATA_ARRAY);
                entityProperties = wrapper.read(BedrockTypes.ENTITY_PROPERTIES);
                abilities = wrapper.read(BedrockTypes.PLAYER_ABILITIES);
                if (entityTracker.conflictsWithClientPlayer(abilities.entityUniqueId(), entityRuntimeId, uuid)) {
                    wrapper.cancel();
                    return;
                }
                links = wrapper.read(BedrockTypes.ENTITY_LINK_ARRAY);
                seat = PassengerOfBlockPackets.readSeat(wrapper);
                deviceId = wrapper.read(BedrockTypes.STRING);
                buildPlatform = wrapper.read(BedrockTypes.INT_LE);
                if (!position.isFinite() || !motion.isFinite() || !rotation.isFinite() || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final PlayerEntity entity = entityTracker.addEntity(new PlayerEntity(wrapper.user(), entityRuntimeId, entityTracker.getNextJavaEntityId(), uuid, abilities));
            entity.updateRemoteHotbar(0, item, 0);
            // AddPlayer supplies feet rather than MovePlayer's eye origin.
            entity.setJavaPosition(position);
            entity.setRotation(rotation);
            // AddPlayer does not seed the separate absolute/delta actor movement cache.
            entity.retainSpatialUpdate(Position3f.ZERO, Position3f.ZERO,
                    entity.lastReceivedMovementFlags(), entity.lastReceivedInterpolationTicks());
            final Position3f javaPosition;
            final Position3f velocity;
            if (seat != null) {
                // The native client seats the player right after creating it, which also stops its motion.
                PassengerOfBlockPackets.seat(entityTracker, entity, seat);
                javaPosition = entity.javaPosition();
                velocity = Position3f.ZERO;
            } else {
                javaPosition = position;
                velocity = motion;
            }
            entity.updateName(username);
            wrapper.user().get(PlayerListStorage.class).setGameType(uuid, abilities.entityUniqueId(), gameType);

            final PacketWrapper playerInfoUpdate = PacketWrapper.create(ClientboundPackets26_4.PLAYER_INFO_UPDATE, wrapper.user());
            playerInfoUpdate.write(Types.PROFILE_ACTIONS_ENUM1_21_4, BitSets.create(8, PlayerInfoUpdateAction.ADD_PLAYER, PlayerInfoUpdateAction.UPDATE_GAME_MODE)); // actions
            playerInfoUpdate.write(Types.VAR_INT, 1); // length
            playerInfoUpdate.write(Types.UUID, uuid); // uuid
            playerInfoUpdate.write(Types.STRING, StringUtil.encodeUuid(uuid)); // username
            playerInfoUpdate.write(Types.PROFILE_PROPERTY_ARRAY, new GameProfile.Property[]{
                new GameProfile.Property("platform_online_id", platformOnlineId),
                new GameProfile.Property("device_id", deviceId),
                new GameProfile.Property("device_os", Integer.toString(buildPlatform))
            }); // properties
            playerInfoUpdate.write(Types.VAR_INT, GameTypeRewriter.getEffectiveGameMode(gameType, gameSession.getLevelGameType()).ordinal()); // game mode
            playerInfoUpdate.send(BedrockProtocol.class);

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.UUID, uuid); // uuid
            wrapper.write(Types.VAR_INT, EntityTypes26_4.PLAYER.getId()); // type id
            wrapper.write(Types.DOUBLE, (double) javaPosition.x()); // x
            wrapper.write(Types.DOUBLE, (double) javaPosition.y()); // y
            wrapper.write(Types.DOUBLE, (double) javaPosition.z()); // z
            wrapper.write(Types.LOW_PRECISION_VECTOR, new Vector3d(velocity.x(), velocity.y(), velocity.z())); // velocity
            wrapper.write(Types.BYTE, MathUtil.float2Byte(entity.rotation().x())); // pitch
            wrapper.write(Types.BYTE, MathUtil.float2Byte(entity.rotation().y())); // yaw
            wrapper.write(Types.BYTE, MathUtil.float2Byte(entity.rotation().z())); // head yaw
            wrapper.write(Types.VAR_INT, 0); // data
            PacketFactory.sendJavaSpawn(wrapper, () -> {
                if (seat != null) {
                    PassengerOfBlockPackets.sendPlayerPose(entity, seat);
                    EntityPackets.sendSpawnBodyYaw(entity, seat.rotation(), seat);
                }
                entityTracker.entitySpawned(entity);

                final PacketWrapper setEquipment = PacketWrapper.create(ClientboundPackets26_4.SET_EQUIPMENT, wrapper.user());
                setEquipment.write(Types.VAR_INT, entity.javaId()); // entity id
                setEquipment.write(Types.BYTE, (byte) EquipmentSlot.MAINHAND.ordinal()); // slot
                setEquipment.write(VersionedTypes.V26_4.item, itemRewriter.javaItem(item)); // item
                setEquipment.send(BedrockProtocol.class);

                entity.sendInitialEntityData();
                entity.updateEntityData(entityData, entityProperties);
            });
            for (EntityLink link : links) {
                entityTracker.applyEntityLink(link);
            }
            InteractionPackets.sendPassengerUpdates(wrapper, entityTracker);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.MOVE_PLAYER, ClientboundPackets26_4.ENTITY_POSITION_SYNC, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);

            final long entityRuntimeId;
            final Position3f position;
            final Position3f rotation;
            final PositionMode mode;
            final boolean onGround;
            final long ridingEntityRuntimeId;
            final long tick;
            try {
                entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                position = wrapper.read(BedrockTypes.POSITION_3F);
                rotation = wrapper.read(BedrockTypes.POSITION_3F);
                mode = PositionMode.getByValue(wrapper.read(Types.UNSIGNED_BYTE));
                onGround = wrapper.read(Types.BOOLEAN);
                ridingEntityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (wrapper.read(Types.BOOLEAN)) {
                    if (mode != PositionMode.Teleport) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.read(BedrockTypes.INT_LE); // teleportation cause
                    wrapper.read(BedrockTypes.INT_LE); // entity type
                }
                tick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (mode == null || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final Entity entity = entityTracker.getEntityByRid(entityRuntimeId);
            if (entity == null || !rotation.isFinite() || mode != PositionMode.OnlyHeadRot && !position.isFinite()) {
                wrapper.cancel();
                return;
            }
            if (!entity.javaType().isOrHasParent(EntityTypes26_4.PLAYER)) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received move player packet for non-player entity: " + entity.javaType());
                wrapper.cancel();
                return;
            }
            if (mode == PositionMode.Teleport && entity instanceof ClientPlayerEntity) {
                wrapper.user().get(CameraEffectsStorage.class).refreshAimAssist();
            }
            if (mode == PositionMode.OnlyHeadRot) {
                entity.setRotation(new Position3f(rotation.x(), entity.rotation().y(), entity.rotation().z()));
                entity.sendRemotePlayerMovement(mode.getValue(), ridingEntityRuntimeId != 0
                        && entityTracker.getEntityByRid(ridingEntityRuntimeId) != null, (short) (onGround ? 1 : 0), 0, position, rotation);
                wrapper.setPacketType(ClientboundPackets26_4.MOVE_ENTITY_ROT);
                wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
                wrapper.write(Types.BOOLEAN, entity.isOnGround()); // on ground
                wrapper.write(Types.BYTE, MathUtil.float2Byte(entity.rotation().y())); // yaw
                wrapper.write(Types.BYTE, MathUtil.float2Byte(rotation.x())); // pitch
                return;
            }

            if (mode == PositionMode.Teleport && ridingEntityRuntimeId == 0 && entity instanceof ClientPlayerEntity clientPlayer
                    && replaysNearTeleport(wrapper, clientPlayer, position, tick)) {
                clientPlayer.setRotation(rotation);
                final PlayerPredictionStorage predictions = wrapper.user().get(PlayerPredictionStorage.class);
                final MovementCorrectionTiming timing = new MovementCorrectionTiming(tick, predictions.inputTick(),
                        predictions.inputFrame(), predictions.oldestInputTick(), predictions.clientFrame(tick + 1));
                wrapper.setPacketType(ClientboundPackets26_4.PLAYER_POSITION);
                clientPlayer.writePlayerPositionPacketToClient(wrapper, Relative.NONE, false, Position3f.ZERO, position);
                final PacketWrapper state = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                state.write(Types.STRING, PlayerCorrection.CHANNEL);
                state.write(PlayerCorrection.TYPE, PlayerCorrection.teleport(clientPlayer.javaId(), clientPlayer.javaUuid(),
                        clientPlayer.nativeActorSnapshot().lifetime(), wrapper.get(Types.VAR_INT, 0), timing, position, clientPlayer.movementEyeOffset(),
                        onGround));
                state.send(BedrockProtocol.class);
                clientPlayer.resetFallForReplay(position);
                predictions.discardPending();
                return;
            }

            if (mode == PositionMode.Normal && entity instanceof PlayerEntity && !(entity instanceof ClientPlayerEntity)
                    && (ridingEntityRuntimeId == 0 || entityTracker.getEntityByRid(ridingEntityRuntimeId) == null)) {
                entity.interpolatePlayerEvents(position);
            }
            entity.trackFall(position, onGround || mode != PositionMode.Normal || ridingEntityRuntimeId != 0);
            entity.setPosition(position);
            entity.setRotation(rotation);
            entity.setOnGround(onGround);
            if (entity instanceof PlayerEntity && !(entity instanceof ClientPlayerEntity) && (mode == PositionMode.Teleport || mode == PositionMode.Respawn)
                    && (ridingEntityRuntimeId == 0 || entityTracker.getEntityByRid(ridingEntityRuntimeId) == null)) {
                entity.clearSpatialInterpolation();
            }

            if ((mode == PositionMode.Teleport || mode == PositionMode.Respawn) && entity instanceof ClientPlayerEntity clientPlayer) {
                wrapper.setPacketType(ClientboundPackets26_4.PLAYER_POSITION);
                final PlayerPredictionStorage predictions = wrapper.user().get(PlayerPredictionStorage.class);
                if (predictions != null) {
                    predictions.clearHistory();
                }
                clientPlayer.writePlayerPositionPacketToClient(wrapper, Relative.NONE, mode == PositionMode.Respawn);
                return;
            }

            entity.sendRemotePlayerMovement(mode.getValue(), ridingEntityRuntimeId != 0
                    && entityTracker.getEntityByRid(ridingEntityRuntimeId) != null, (short) (onGround ? 1 : 0), 3);
            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.VAR_INT, 1); // Stepped
            wrapper.write(Types.VAR_INT, 1); // 1 step
            wrapper.write(Types.DOUBLE, (double) position.x()); // x
            wrapper.write(Types.DOUBLE, (double) position.y() - entity.eyeOffset()); // y
            wrapper.write(Types.DOUBLE, (double) position.z()); // z
            wrapper.write(Types.VAR_INT, 3); // INTERPOLATION_STEP_TICKS
            wrapper.write(Types.BOOLEAN, false); // Start immediately
            wrapper.write(Types.FLOAT, rotation.y()); // yaw
            wrapper.write(Types.FLOAT, rotation.x()); // pitch
            wrapper.write(Types.FLOAT, entity.rotation().z()); // head yaw
            wrapper.write(Types.BOOLEAN, entity.isOnGround()); // on ground

            PacketFactory.sendJavaRotateHead(wrapper.user(), entity);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SHOW_PROFILE, ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper -> {
            final String id = wrapper.read(BedrockTypes.STRING);
            if (!wrapper.user().get(ChannelStorage.class).hasChannel(SHOW_PROFILE_CHANNEL)
                    || id.isEmpty() || id.length() > 20 || !id.chars().allMatch(c -> c >= '0' && c <= '9')) {
                wrapper.cancel();
                return;
            }
            final long xuid;
            try {
                xuid = Long.parseUnsignedLong(id);
            } catch (final NumberFormatException overflow) {
                wrapper.cancel();
                return;
            }
            if (xuid == 0) {
                wrapper.cancel();
                return;
            }
            wrapper.write(Types.STRING, SHOW_PROFILE_CHANNEL);
            wrapper.write(Types.LONG, xuid);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.PLAYER_SKIN, null, wrapper -> {
            wrapper.cancel();
            final UUID uuid;
            final SkinData skin;
            try {
                uuid = wrapper.read(BedrockTypes.UUID);
                skin = wrapper.read(BedrockTypes.SKIN);
                wrapper.read(BedrockTypes.STRING); // localized new skin name
                wrapper.read(BedrockTypes.STRING); // localized old skin name
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException malformed) {
                return;
            }

            Via.getManager().getProviders().get(SkinProvider.class).setSkin(wrapper.user(), uuid, skin);
            if (skin.skinData() == null && skin.skinId().isEmpty()) {
                final SkinChangeStorage changes = wrapper.user().get(SkinChangeStorage.class);
                if (changes != null) {
                    changes.receivedDefault(uuid);
                }
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.EMOTE, null, wrapper -> {
            wrapper.cancel();
            final EmoteData emote;
            try {
                emote = wrapper.read(BedrockTypes.EMOTE);
            } catch (final InformativeException malformed) {
                // Empty or malformed piece IDs cannot start an animation.
                return;
            }
            final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByRid(emote.runtimeId());
            if (!(entity instanceof PlayerEntity) || Long.compareUnsigned(emote.lengthTicks(), 12000) > 0) {
                return;
            }
            Via.getManager().getProviders().get(EmoteProvider.class).play(wrapper.user(), entity.javaUuid(), emote.emoteId(), emote.lengthTicks(), emote.flags());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.EMOTE_LIST, null, wrapper -> {
            wrapper.cancel();
            final long runtimeId;
            final UUID[] emotes;
            try {
                runtimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                if (count < 0 || count > 256) {
                    return;
                }
                emotes = new UUID[count];
                for (int i = 0; i < count; i++) {
                    emotes[i] = wrapper.read(BedrockTypes.UUID);
                }
            } catch (final InformativeException malformed) {
                // Do not publish a partial list.
                return;
            }
            Via.getManager().getProviders().get(EmoteProvider.class).preload(wrapper.user(), runtimeId, emotes);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_ABILITIES, ClientboundPackets26_4.PLAYER_ABILITIES, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final PlayerAbilities abilities;
            try {
                abilities = wrapper.read(BedrockTypes.PLAYER_ABILITIES);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0
                        || !Float.isFinite(abilities.getFloatValue(AbilitiesIndex.FlySpeed))
                        || !Float.isFinite(abilities.getFloatValue(AbilitiesIndex.VerticalFlySpeed))
                        || !Float.isFinite(abilities.getFloatValue(AbilitiesIndex.WalkSpeed))) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }
            final Entity entity = entityTracker.getEntityByUid(abilities.entityUniqueId());
            if (entity instanceof ClientPlayerEntity clientPlayer) {
                clientPlayer.setAbilities(abilities, wrapper);
            } else if (entity instanceof PlayerEntity player) {
                player.setAbilities(abilities);
                wrapper.cancel();
            } else {
                wrapper.cancel();
            }
        });
    }

    /**
     * Native receiver 0x1410ca380 queues a mode-2 MovePlayer below 16 blocks into retained history.
     * Exactly 16 or more, mode 1 and missing history reset or bypass it instead.
     */
    static boolean replaysNearTeleport(final PacketWrapper wrapper, final ClientPlayerEntity player, final Position3f target, final long tick) {
        final PlayerPredictionStorage predictions = wrapper.user().get(PlayerPredictionStorage.class);
        if (predictions == null || predictions.inputFrame() < 0 || !predictions.acceptsCorrectionTick(tick)
                || !wrapper.user().get(ChannelStorage.class).hasChannel(PlayerCorrection.CHANNEL)) {
            return false;
        }
        return nearTeleport(player.position(), target);
    }

    static boolean nearTeleport(final Position3f current, final Position3f target) {
        final float x = target.x() - current.x();
        final float y = target.y() - current.y();
        final float z = target.z() - current.z();
        return (float) Math.sqrt((x * x + y * y) + z * z) < 16F;
    }

    static PlayerLocation readPlayerLocation(final PacketWrapper wrapper) {
        final long uniqueId = wrapper.read(BedrockTypes.VAR_LONG); // target actor unique id
        final int variant = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
        final PlayerLocationPacketType type = PlayerLocationPacketType.getByValue(wrapper.read(BedrockTypes.VAR_INT));
        if (type == null || variant != type.getValue()) {
            return null;
        }
        return new PlayerLocation(uniqueId, type == PlayerLocationPacketType.PLAYER_LOCATION_COORDINATES
            ? wrapper.read(BedrockTypes.POSITION_3F) : null);
    }

    private OtherPlayerPackets() {
    }

    record PlayerLocation(long uniqueId, Position3f position) {
    }

}
