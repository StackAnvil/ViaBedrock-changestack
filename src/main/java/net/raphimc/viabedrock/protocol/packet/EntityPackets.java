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

import com.google.common.collect.Lists;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.PaintingVariant;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.data.SwingAnimation;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityData;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.ActorMetadataCommand;
import net.raphimc.viabedrock.api.model.ActorMotionCommand;
import net.raphimc.viabedrock.api.model.ItemUsePrediction;
import net.pistonmaster.stackanvil.movement.MovementCorrectionTiming;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeAgentAnimation;
import net.raphimc.viabedrock.api.model.NativeAnimationMessage;
import net.raphimc.viabedrock.api.model.NativeFishingEvent;
import net.raphimc.viabedrock.api.model.NativeKineticHit;
import net.raphimc.viabedrock.api.model.NativeSquidInk;
import net.raphimc.viabedrock.api.model.NativeUiHurtEvent;
import net.raphimc.viabedrock.api.model.PlayerUpdateTiming;
import net.raphimc.viabedrock.api.model.RemotePlayerMovement;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import net.raphimc.viabedrock.api.model.container.entity.MerchantContainer;
import net.raphimc.viabedrock.api.model.entity.ArmadilloEntity;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.CustomEntity;
import net.raphimc.viabedrock.api.model.entity.DroppedItemEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.LivingEntity;
import net.raphimc.viabedrock.api.model.entity.MinecartEntity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.RegistryUtil;
import net.raphimc.viabedrock.protocol.ActorSwingPacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.PlayerActionPacketFactory;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.AnimateAction;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.enums.java.GameEventType;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.EquipmentSlot;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import net.raphimc.viabedrock.protocol.model.*;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.EntityMetadataRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityPropertyTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerModeStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.storage.VehiclePredictionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleSupplier;
import java.util.function.IntUnaryOperator;
import java.util.logging.Level;

public final class EntityPackets {

    private static final String ARROW_SHAKE = "viabedrock:arrow_shake";
    private static final String SPAWN_BODY_YAW = "viabedrock:spawn_body_yaw";

    private static final int INTERPOLATION_STEP_TICKS = 3;
    private static final float PAINTING_POS_OFFSET = -0.46875F;
    // Vanilla Bedrock squid collision box, used when the server omits the box metadata.
    private static final float SQUID_SIZE = 0.95F;
    private static final BaseGameVersion PLAYER_HURT_SOUNDS = BaseGameVersion.parse("1.17.0");
    private static final int BALLOON_GAS_PARTICLES = 10;
    private static final int DRAGON_BREATH_RINGS = 8;
    private static final int DRAGON_BREATH_RING_PARTICLES = 6;
    private static final float DIAGONAL = 0.70710677F;
    // The native helper turns the breath direction by about 11.25 degrees per ring with these factors.
    private static final float BREATH_RING_COS = 0.98078525F;
    private static final float BREATH_RING_SIN = 0.19509032F;
    private static final SwingAnimation DEFAULT_SWING_ANIMATION = ItemRewriter.javaSwingAnimation(6);
    private static final PacketHandler SYNC_ENTITY_PROPERTY_HANDLER = wrapper -> {
        wrapper.cancel();
        if (!wrapper.user().get(EntityPropertyTracker.class).addFromTag(wrapper.read(BedrockTypes.NETWORK_TAG), null)) {
            ViaBedrock.getPlatform().getLogger().warning("Received invalid entity property definitions");
        }
    };

    static Position3f mergePosition(final Position3f current, final boolean hasX, final float x,
                                    final boolean hasY, final float y, final boolean hasZ, final float z) {
        return new Position3f(hasX ? x : current.x(), hasY ? y : current.y(), hasZ ? z : current.z());
    }

    private static void sendServerVehiclePosition(final PacketWrapper wrapper, final EntityTracker entityTracker, final Entity vehicle) {
        final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
        // The add-on stops simulating server-moved mounts and applies their entity moves, so it needs no correction.
        if (channels != null && channels.hasChannel(VehiclePredictionContext.CHANNEL)
                || !ClientPlayerPackets.isServerMovedVehicle(entityTracker, entityTracker.getClientPlayer(), vehicle)) {
            return;
        }
        final PacketWrapper moveVehicle = PacketWrapper.create(ClientboundPackets26_4.MOVE_VEHICLE, wrapper.user());
        moveVehicle.write(Types.DOUBLE, (double) vehicle.position().x()); // x
        moveVehicle.write(Types.DOUBLE, (double) vehicle.javaPosition().y()); // y
        moveVehicle.write(Types.DOUBLE, (double) vehicle.position().z()); // z
        moveVehicle.write(Types.FLOAT, vehicle.javaRotation().y()); // yaw
        moveVehicle.write(Types.FLOAT, vehicle.javaRotation().x()); // pitch
        moveVehicle.send(BedrockProtocol.class);
    }

    static void sendSpawnBodyYaw(final Entity entity, final float bodyYaw, final PassengerOfBlocks seat) {
        if (!(entity instanceof LivingEntity || entity instanceof CustomEntity)) {
            return;
        }
        // AddActor initializes the body separately. Riding a block then replaces all yaw samples.
        final float yaw = seat == null ? bodyYaw : seat.rotation();
        final ChannelStorage channels = entity.user().get(ChannelStorage.class);
        if (!Float.isFinite(yaw) || channels == null || !channels.hasChannel(SPAWN_BODY_YAW)) {
            return;
        }
        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, entity.user());
        payload.write(Types.STRING, SPAWN_BODY_YAW);
        payload.write(Types.UUID, entity.javaUuid());
        payload.write(Types.FLOAT, yaw);
        payload.send(BedrockProtocol.class);
    }

    private static void sendAnimation(final UserConnection user,
                                      final AnimateEntity animation, final List<NativeAnimationMessage.Target> targets) {
        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        payload.write(Types.STRING, NativeAnimationMessage.CHANNEL);
        payload.write(NativeAnimationMessage.TYPE, new NativeAnimationMessage(animation.command(), targets));
        payload.send(BedrockProtocol.class);
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.AGENT_ANIMATION, ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper -> {
            final int animation;
            final long runtimeId;
            try {
                animation = wrapper.read(Types.UNSIGNED_BYTE);
                runtimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0 || animation > 1) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }
            final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
            final EntityTracker tracker = wrapper.user().get(EntityTracker.class);
            if (!channels.hasChannel(NativeAgentAnimation.CHANNEL) || !NativeActorMessage.hasStateChannel(channels::hasChannel)
                    || !tracker.nativeActorsJoined() || !(tracker.getEntityByRid(runtimeId) instanceof CustomEntity agent)
                    || !"minecraft:agent".equals(agent.type())) {
                wrapper.cancel();
                return;
            }
            wrapper.write(Types.STRING, NativeAgentAnimation.CHANNEL);
            wrapper.write(NativeAgentAnimation.TYPE, new NativeAgentAnimation(runtimeId, agent.nativeLifetime(), animation == 1, agent.agentSwingTicks()));
        });
        protocol.registerClientbound(ClientboundBedrockPackets.ANIMATE_ENTITY, null, wrapper -> {
            wrapper.cancel();
            final AnimateEntity animation;
            try {
                animation = wrapper.read(AnimateEntity.TYPE);
            } catch (final InformativeException malformed) {
                // A truncated target list cannot be applied atomically.
                return;
            }
            final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
            final EntityTracker entities = wrapper.user().get(EntityTracker.class);
            if (!channels.hasChannel(NativeAnimationMessage.CHANNEL) || !NativeActorMessage.hasStateChannel(channels::hasChannel)
                    || !entities.nativeActorsJoined()) {
                return;
            }
            final List<NativeAnimationMessage.Target> targets = new ArrayList<>();
            for (final long id : animation.runtimeIds()) {
                final Entity entity = entities.getEntityByRid(id);
                if (entity == null) {
                    continue;
                }
                entity.sendNativeActorSnapshot();
                final var snapshot = entity.nativeActorSnapshot();
                targets.add(new NativeAnimationMessage.Target(snapshot.uuid(), snapshot.lifetime(), snapshot.localPlayer()));
                if (targets.size() == NativeAnimationMessage.MAX_TARGETS) {
                    sendAnimation(wrapper.user(), animation, targets);
                    targets.clear();
                }
            }
            if (!targets.isEmpty()) {
                sendAnimation(wrapper.user(), animation, targets);
            }
        });

        protocol.registerClientbound(ClientboundBedrockPackets.ADD_ENTITY, ClientboundPackets26_4.ADD_ENTITY, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);

            final long entityUniqueId;
            final long entityRuntimeId;
            final String type;
            final Position3f position;
            final Position3f motion;
            final Position3f rotation;
            final float bodyYaw;
            final EntityAttribute[] attributes;
            final EntityData[] entityData;
            final EntityProperties entityProperties;
            final EntityLink[] links;
            final PassengerOfBlocks seat;
            try {
                entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG);
                entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (entityTracker.conflictsWithClientPlayer(entityUniqueId, entityRuntimeId)) {
                    wrapper.cancel();
                    return;
                }
                type = Key.namespaced(wrapper.read(BedrockTypes.STRING));
                position = wrapper.read(BedrockTypes.POSITION_3F);
                motion = wrapper.read(BedrockTypes.POSITION_3F);
                rotation = wrapper.read(BedrockTypes.POSITION_3F);
                bodyYaw = wrapper.read(BedrockTypes.FLOAT_LE);
                final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                if (count < 0) {
                    wrapper.cancel();
                    return;
                }
                // Grow only as complete attributes arrive, never from an unchecked wire count.
                final List<EntityAttribute> decoded = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    final String name = wrapper.read(BedrockTypes.STRING);
                    final float minValue = wrapper.read(BedrockTypes.FLOAT_LE);
                    final float currentValue = wrapper.read(BedrockTypes.FLOAT_LE);
                    final float maxValue = wrapper.read(BedrockTypes.FLOAT_LE);
                    decoded.add(new EntityAttribute(name, currentValue, minValue, maxValue));
                }
                attributes = decoded.toArray(EntityAttribute[]::new);
                entityData = wrapper.read(BedrockTypes.ENTITY_DATA_ARRAY);
                entityProperties = wrapper.read(BedrockTypes.ENTITY_PROPERTIES);
                links = wrapper.read(BedrockTypes.ENTITY_LINK_ARRAY);
                seat = PassengerOfBlockPackets.readSeat(wrapper);
                if (!position.isFinite() || !motion.isFinite() || !rotation.isFinite() || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final Entity entity;
            final EntityTypes26_4 javaEntityType = BedrockProtocol.MAPPINGS.getBedrockToJavaEntities().get(type);
            if (javaEntityType != null) {
                entity = entityTracker.addEntity(entityUniqueId, entityRuntimeId, type, javaEntityType);
            } else if (gameSession.getAvailableEntityIdentifiers().contains(type)) {
                final ResourcePackStorage resourcePackStorage = wrapper.user().get(ResourcePackStorage.class);
                final BedrockEntityData entityDefinition = resourcePackStorage.resources().entities().get(type);
                final EntityTypes26_4 baseType = gameSession.getEntityBaseType(type);
                if (entityDefinition != null && resourcePackStorage.isLoadedOnJavaClient()) {
                    entity = new CustomEntity(wrapper.user(), entityUniqueId, entityRuntimeId, type, entityTracker.getNextJavaEntityId(), entityDefinition);
                    entityTracker.addEntity(entity);
                } else if (baseType != null) {
                    // Keep the advertised identifier for actor state, properties and animations.
                    entity = entityTracker.addEntity(entityUniqueId, entityRuntimeId, type, baseType);
                } else if (entityDefinition != null) {
                    entity = entityTracker.addEntity(entityUniqueId, entityRuntimeId, type, EntityTypes26_4.PIG);
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing bedrock entity type: " + type);
                    wrapper.cancel();
                    return;
                }
            } else {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown bedrock entity type: " + type);
                wrapper.cancel();
                return;
            }
            entity.setPosition(position);
            entity.setRotation(rotation);
            final Position3f velocity;
            if (seat != null) {
                // The native client seats the actor right after creating it, which also stops its motion.
                PassengerOfBlockPackets.seat(entityTracker, entity, seat);
                velocity = Position3f.ZERO;
            } else {
                velocity = motion;
            }

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.UUID, entity.javaUuid()); // uuid
            wrapper.write(Types.VAR_INT, entity.javaType().getId()); // type id
            wrapper.write(Types.DOUBLE, (double) entity.javaPosition().x()); // x
            wrapper.write(Types.DOUBLE, (double) entity.javaPosition().y()); // y
            wrapper.write(Types.DOUBLE, (double) entity.javaPosition().z()); // z
            wrapper.write(Types.LOW_PRECISION_VECTOR, new Vector3d(velocity.x(), velocity.y(), velocity.z())); // velocity
            wrapper.write(Types.BYTE, MathUtil.float2Byte(entity.javaRotation().x())); // pitch
            wrapper.write(Types.BYTE, MathUtil.float2Byte(entity.javaRotation().y())); // yaw
            wrapper.write(Types.BYTE, MathUtil.float2Byte(entity.javaRotation().z())); // head yaw
            wrapper.write(Types.VAR_INT, entity.javaType() == EntityTypes26_4.FALLING_BLOCK
                    ? fallingBlockState(entityData, wrapper.user().get(BlockStateRewriter.class)::javaId)
                    : entityTracker.references().projectileSpawnData(entity, entityData)); // data
            PacketFactory.sendJavaSpawn(wrapper, () -> {
                sendSpawnBodyYaw(entity, bodyYaw, seat);
                entityTracker.entitySpawned(entity);

                if (entity instanceof LivingEntity livingEntity) {
                    livingEntity.updateAttributes(attributes);
                } else if (entity instanceof CustomEntity customEntity) {
                    customEntity.updateAgentMovement(attributes);
                }
                entity.updateEntityData(entityData, entityProperties);
            });
            for (EntityLink link : links) {
                entityTracker.applyEntityLink(link);
            }
            InteractionPackets.sendPassengerUpdates(wrapper, entityTracker);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.ADD_ITEM_ENTITY, ClientboundPackets26_4.ADD_ENTITY, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);

            final long entityUniqueId;
            final long entityRuntimeId;
            final BedrockItem item;
            final Position3f position;
            final Position3f motion;
            final EntityData[] entityData;
            try {
                entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG);
                entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (entityTracker.conflictsWithClientPlayer(entityUniqueId, entityRuntimeId)) {
                    wrapper.cancel();
                    return;
                }
                item = wrapper.read(itemRewriter.newItemType());
                position = wrapper.read(BedrockTypes.POSITION_3F);
                motion = wrapper.read(BedrockTypes.POSITION_3F);
                entityData = wrapper.read(BedrockTypes.ENTITY_DATA_ARRAY);
                wrapper.read(Types.BOOLEAN); // from fishing
                if (!position.isFinite() || !motion.isFinite() || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final var stack = itemRewriter.javaItem(item);
            final Entity entity = entityTracker.addEntity(new DroppedItemEntity(wrapper.user(), entityUniqueId, entityRuntimeId,
                    entityTracker.getNextJavaEntityId(), stack, itemRewriter.maxStackSize(item)));
            entity.setPosition(position);

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.UUID, entity.javaUuid()); // uuid
            wrapper.write(Types.VAR_INT, entity.javaType().getId()); // type id
            wrapper.write(Types.DOUBLE, (double) position.x()); // x
            wrapper.write(Types.DOUBLE, (double) position.y()); // y
            wrapper.write(Types.DOUBLE, (double) position.z()); // z
            wrapper.write(Types.LOW_PRECISION_VECTOR, new Vector3d(motion.x(), motion.y(), motion.z())); // velocity
            wrapper.write(Types.BYTE, (byte) 0); // pitch
            wrapper.write(Types.BYTE, (byte) 0); // yaw
            wrapper.write(Types.BYTE, (byte) 0); // head yaw
            wrapper.write(Types.VAR_INT, 0); // data
            PacketFactory.sendJavaSpawn(wrapper, () -> {
                entityTracker.entitySpawned(entity);

                final List<EntityData> javaEntityData = new ArrayList<>();
                entity.updateEntityData(entityData, javaEntityData);
                javaEntityData.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.ITEM), VersionedTypes.V26_4.entityDataTypes.itemType, stack));
                final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, wrapper.user());
                setEntityData.write(Types.VAR_INT, entity.javaId()); // entity id
                setEntityData.write(VersionedTypes.V26_4.entityDataList, javaEntityData); // entity data
                setEntityData.send(BedrockProtocol.class);
            });
        });
        protocol.registerClientbound(ClientboundBedrockPackets.MOVE_ENTITY_ABSOLUTE, ClientboundPackets26_4.ENTITY_POSITION_SYNC, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);

            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final short flags = wrapper.read(Types.UNSIGNED_BYTE); // flags
            final Position3f position = wrapper.read(BedrockTypes.POSITION_3F); // position
            final float pitch = MathUtil.byte2Float(wrapper.read(Types.BYTE)); // pitch
            final float yaw = MathUtil.byte2Float(wrapper.read(Types.BYTE)); // yaw
            final float headYaw = MathUtil.byte2Float(wrapper.read(Types.BYTE)); // head yaw
            final boolean onGround = (flags & 1) != 0;
            final boolean teleported = (flags & 2) != 0; // If the position shouldn't be interpolated
            final boolean forceMoveLocalEntity = (flags & 4) != 0;

            final Entity entity = entityTracker.getEntityByRid(entityRuntimeId);
            if (entity == null || !position.isFinite()) {
                wrapper.cancel();
                return;
            }

            entity.retainSpatialUpdate(position, new Position3f(pitch, yaw, headYaw), flags, 0);

            if (!teleported && !forceMoveLocalEntity
                    && (entity == entityTracker.getClientPlayer() || entityTracker.isLocallyControlledVehicle(entity))) {
                wrapper.cancel();
                return;
            }
            if (entity == entityTracker.getClientPlayer()) {
                entity.admitSpatialUpdate(position, flags, 0);
                entity.setPosition(position);

                if (teleported) {
                    wrapper.setPacketType(ClientboundPackets26_4.PLAYER_POSITION);
                    entityTracker.getClientPlayer().writePlayerPositionPacketToClient(wrapper, Relative.union(Relative.ROTATION, Relative.VELOCITY), true);
                } else { // force move local entity
                    wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
                    wrapper.write(Types.VAR_INT, 1); // Stepped
                    wrapper.write(Types.VAR_INT, 1); // 1 step
                    wrapper.write(Types.DOUBLE, (double) entity.position().x()); // x
                    wrapper.write(Types.DOUBLE, (double) entity.javaPosition().y()); // y
                    wrapper.write(Types.DOUBLE, (double) entity.position().z()); // z
                    wrapper.write(Types.VAR_INT, INTERPOLATION_STEP_TICKS);
                    wrapper.write(Types.BOOLEAN, false); // Start immediately
                    wrapper.write(Types.FLOAT, entity.javaRotation().y()); // yaw
                    wrapper.write(Types.FLOAT, entity.javaRotation().x()); // pitch
                    wrapper.write(Types.FLOAT, entity.javaRotation().z()); // head yaw
                    wrapper.write(Types.BOOLEAN, entity.isOnGround()); // on ground
                }
                return;
            }

            entity.admitSpatialUpdate(position, flags, 0);
            entity.setPosition(position);
            entity.setRotation(new Position3f(pitch, yaw, headYaw));
            entity.setOnGround(onGround);
            entity.sendRemotePlayerMovement(RemotePlayerMovement.ACTOR, false, flags, 0);

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.VAR_INT, 1); // Stepped
            wrapper.write(Types.VAR_INT, 1); // 1 step
            wrapper.write(Types.DOUBLE, (double) position.x()); // x
            wrapper.write(Types.DOUBLE, (double) entity.javaPosition().y()); // y
            wrapper.write(Types.DOUBLE, (double) position.z()); // z
            wrapper.write(Types.VAR_INT, INTERPOLATION_STEP_TICKS);
            wrapper.write(Types.BOOLEAN, teleported); // Discard pending steps on teleport
            wrapper.write(Types.FLOAT, entity.javaRotation().y()); // yaw
            wrapper.write(Types.FLOAT, pitch); // pitch
            wrapper.write(Types.FLOAT, entity.javaRotation().z()); // head yaw
            wrapper.write(Types.BOOLEAN, entity.isOnGround()); // on ground

            PacketFactory.sendJavaRotateHead(wrapper.user(), entity);
            sendServerVehiclePosition(wrapper, entityTracker, entity);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.MOVE_ENTITY_DELTA, ClientboundPackets26_4.ENTITY_POSITION_SYNC, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);

            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final boolean hasX = wrapper.read(Types.BOOLEAN);
            final float x = hasX ? wrapper.read(BedrockTypes.FLOAT_LE) : 0;
            final boolean hasY = wrapper.read(Types.BOOLEAN);
            final float y = hasY ? wrapper.read(BedrockTypes.FLOAT_LE) : 0;
            final boolean hasZ = wrapper.read(Types.BOOLEAN);
            final float z = hasZ ? wrapper.read(BedrockTypes.FLOAT_LE) : 0;
            final boolean hasPitch = wrapper.read(Types.BOOLEAN);
            final byte pitch = hasPitch ? wrapper.read(Types.BYTE) : 0;
            final boolean hasYaw = wrapper.read(Types.BOOLEAN);
            final byte yaw = hasYaw ? wrapper.read(Types.BYTE) : 0;
            final boolean hasHeadYaw = wrapper.read(Types.BOOLEAN);
            final byte headYaw = hasHeadYaw ? wrapper.read(Types.BYTE) : 0;
            final boolean onGround = wrapper.read(Types.BOOLEAN);
            final boolean teleported = wrapper.read(Types.BOOLEAN); // If the position shouldn't be interpolated
            final boolean forceMoveLocalEntity = wrapper.read(Types.BOOLEAN);
            final boolean forceCompletion = wrapper.read(Types.BOOLEAN);
            final long interpolationTicks = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);

            final Entity entity = entityTracker.getEntityByRid(entityRuntimeId);
            if (entity == null || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                wrapper.cancel();
                return;
            }

            final Position3f position = mergePosition(entity.lastReceivedPosition(), hasX, x, hasY, y, hasZ, z);
            final Position3f previousRotation = entity.lastReceivedRotation();
            final Position3f rotation = new Position3f(
                    hasPitch ? MathUtil.byte2Float(pitch) : previousRotation.x(),
                    hasYaw ? MathUtil.byte2Float(yaw) : previousRotation.y(),
                    hasHeadYaw ? MathUtil.byte2Float(headYaw) : previousRotation.z());
            // The native delta handler builds an absolute payload with its reserved flag bits set.
            final short flags = (short) (0xF0 | (onGround ? 1 : 0) | (teleported ? 2 : 0)
                    | (forceMoveLocalEntity ? 4 : 0) | (forceCompletion ? 8 : 0));
            entity.retainSpatialUpdate(position, rotation, flags, interpolationTicks);

            if (!teleported && !forceMoveLocalEntity
                    && (entity == entityTracker.getClientPlayer() || entityTracker.isLocallyControlledVehicle(entity))) {
                wrapper.cancel();
                return;
            }
            if (entity == entityTracker.getClientPlayer()) {
                entity.admitSpatialUpdate(position, flags, interpolationTicks);
                entity.setPosition(position);
                if (teleported) {
                    wrapper.setPacketType(ClientboundPackets26_4.PLAYER_POSITION);
                    entityTracker.getClientPlayer().writePlayerPositionPacketToClient(wrapper, Relative.union(Relative.ROTATION, Relative.VELOCITY), true);
                } else { // force move local entity
                    wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
                    wrapper.write(Types.VAR_INT, 1); // Stepped
                    wrapper.write(Types.VAR_INT, 1); // 1 step
                    wrapper.write(Types.DOUBLE, (double) entity.position().x()); // x
                    wrapper.write(Types.DOUBLE, (double) entity.javaPosition().y()); // y
                    wrapper.write(Types.DOUBLE, (double) entity.position().z()); // z
                    wrapper.write(Types.VAR_INT, INTERPOLATION_STEP_TICKS);
                    wrapper.write(Types.BOOLEAN, false); // Start immediately
                    wrapper.write(Types.FLOAT, entity.javaRotation().y()); // yaw
                    wrapper.write(Types.FLOAT, entity.javaRotation().x()); // pitch
                    wrapper.write(Types.FLOAT, entity.javaRotation().z()); // head yaw
                    wrapper.write(Types.BOOLEAN, entity.isOnGround()); // on ground
                }
                return;
            }

            entity.admitSpatialUpdate(position, flags, interpolationTicks);
            entity.setPosition(position);
            entity.setRotation(rotation);
            if (hasHeadYaw) {
                PacketFactory.sendJavaRotateHead(wrapper.user(), entity);
            }
            entity.setOnGround(onGround);
            entity.sendRemotePlayerMovement(RemotePlayerMovement.ACTOR, false, flags, interpolationTicks);

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.VAR_INT, 1); // Stepped
            wrapper.write(Types.VAR_INT, 1); // 1 step
            wrapper.write(Types.DOUBLE, (double) entity.position().x()); // x
            wrapper.write(Types.DOUBLE, (double) entity.javaPosition().y()); // y
            wrapper.write(Types.DOUBLE, (double) entity.position().z()); // z
            wrapper.write(Types.VAR_INT, INTERPOLATION_STEP_TICKS);
            wrapper.write(Types.BOOLEAN, teleported); // Discard pending steps on teleport
            wrapper.write(Types.FLOAT, entity.javaRotation().y()); // yaw
            wrapper.write(Types.FLOAT, entity.javaRotation().x()); // pitch
            wrapper.write(Types.FLOAT, entity.javaRotation().z()); // head yaw
            wrapper.write(Types.BOOLEAN, entity.isOnGround()); // on ground
            sendServerVehiclePosition(wrapper, entityTracker, entity);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_ENTITY_MOTION, ClientboundPackets26_4.SET_ENTITY_MOTION, wrapper -> {
            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final Position3f motion = wrapper.read(BedrockTypes.POSITION_3F); // motion
            final long tick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            if (!motion.isFinite()) {
                wrapper.cancel();
                return;
            }
            writeTickedEntityMotion(wrapper, entityRuntimeId, motion, tick);
        });
        // The Bedrock client only looks up the actor and marks this packet as handled. It ignores the motion and ground state.
        protocol.cancelClientbound(ClientboundBedrockPackets.MOTION_PREDICTION_HINTS);
        protocol.registerClientbound(ClientboundBedrockPackets.REMOVE_ENTITY, ClientboundPackets26_4.REMOVE_ENTITIES, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final long entityUniqueId;
            try {
                entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final Entity entity = entityTracker.getEntityByUid(entityUniqueId);
            if (entity == null) {
                entityTracker.discardPendingLinks(entityUniqueId);
                wrapper.cancel();
                return;
            }
            final ClientPlayerEntity clientPlayer = entityTracker.getClientPlayer();
            if (entity == clientPlayer) {
                wrapper.cancel();
                return;
            }
            final boolean dismountingPlayer = clientPlayer != null && clientPlayer.mountEntityRuntimeId() == entity.runtimeId();
            if (entity instanceof LivingEntity livingEntity) {
                // The server can remove a dying actor before this client's animation ends; keep its cloud.
                livingEntity.flushDeathCloud();
            }
            entityTracker.removeEntity(entity);

            wrapper.write(Types.VAR_INT_ARRAY_PRIMITIVE, new int[]{entity.javaId()}); // entity ids
            if (dismountingPlayer) {
                clientPlayer.scheduleDismountPositionCorrection();
            }
            InteractionPackets.sendPassengerUpdates(wrapper, entityTracker);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.ADD_PAINTING, ClientboundPackets26_4.ADD_ENTITY, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final CompoundTag paintingRegistry = gameSession.getJavaRegistries().getCompoundTag(RegistryKeys.PAINTING_VARIANT);

            final long entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG); // entity unique id
            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            if (entityTracker.conflictsWithClientPlayer(entityUniqueId, entityRuntimeId)) {
                wrapper.cancel();
                return;
            }
            final Position3f position = wrapper.read(BedrockTypes.POSITION_3F); // position
            final Direction direction = Direction.getFromHorizontalId(wrapper.read(BedrockTypes.VAR_INT), Direction.NORTH); // direction
            final String motive = wrapper.read(BedrockTypes.STRING); // motive

            String javaIdentifier = BedrockProtocol.MAPPINGS.getBedrockToJavaPaintings().get(motive);
            if (javaIdentifier == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown bedrock painting motive: " + motive);
                javaIdentifier = "minecraft:kebab";
            }
            final CompoundTag paintingEntry = paintingRegistry.getCompoundTag(javaIdentifier);
            final Holder<PaintingVariant> paintingHolder = Holder.of(RegistryUtil.getRegistryIndex(paintingRegistry, paintingEntry));
            final int width = paintingEntry.getInt("width");
            final int height = paintingEntry.getInt("height");
            final float widthOffset = width % 2 == 0 ? 0.5F : 0;
            final float heightOffset = height % 2 == 0 ? 0.5F : 0;
            Position3f positionOffset = new Position3f(-0.5F, -0.5F, -0.5F);
            positionOffset = switch (direction) {
                case NORTH -> positionOffset.subtract(-widthOffset, heightOffset, -PAINTING_POS_OFFSET);
                case EAST -> positionOffset.subtract(PAINTING_POS_OFFSET, heightOffset, -widthOffset);
                case SOUTH -> positionOffset.subtract(widthOffset, heightOffset, PAINTING_POS_OFFSET);
                case WEST -> positionOffset.subtract(-PAINTING_POS_OFFSET, heightOffset, widthOffset);
                default -> positionOffset;
            };

            final Entity entity = entityTracker.addEntity(entityUniqueId, entityRuntimeId, "minecraft:painting", EntityTypes26_4.PAINTING);
            entity.setPosition(position);

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.UUID, entity.javaUuid()); // uuid
            wrapper.write(Types.VAR_INT, entity.javaType().getId()); // type id
            wrapper.write(Types.DOUBLE, (double) position.x() + positionOffset.x()); // x
            wrapper.write(Types.DOUBLE, (double) position.y() + positionOffset.y()); // y
            wrapper.write(Types.DOUBLE, (double) position.z() + positionOffset.z()); // z
            wrapper.write(Types.LOW_PRECISION_VECTOR, Vector3d.ZERO); // velocity
            wrapper.write(Types.BYTE, (byte) 0); // pitch
            wrapper.write(Types.BYTE, (byte) 0); // yaw
            wrapper.write(Types.BYTE, (byte) 0); // head yaw
            wrapper.write(Types.VAR_INT, direction.verticalId()); // data
            PacketFactory.sendJavaSpawn(wrapper, () -> {
                entityTracker.entitySpawned(entity);

                final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, wrapper.user());
                setEntityData.write(Types.VAR_INT, entity.javaId()); // entity id
                setEntityData.write(VersionedTypes.V26_4.entityDataList, Lists.newArrayList(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.PAINTING_VARIANT), VersionedTypes.V26_4.entityDataTypes.paintingVariantType, paintingHolder))); // entity data
                setEntityData.send(BedrockProtocol.class);
            });
        });
        protocol.registerClientbound(ClientboundBedrockPackets.ENTITY_EVENT, ClientboundPackets26_4.ENTITY_EVENT, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);

            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final short rawEvent = wrapper.read(Types.UNSIGNED_BYTE); // event
            final ActorEvent event = ActorEvent.getByValue(rawEvent);
            if (event == null) {
                wrapper.cancel();
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown ActorEvent: " + rawEvent);
                return;
            }
            final int data = wrapper.read(BedrockTypes.VAR_INT); // data
            final Position3f fireAt = wrapper.read(BedrockTypes.OPTIONAL_POSITION_3F);

            final Entity entity = entityTracker.getEntityByRid(entityRuntimeId);
            if (entity == null || entity instanceof DroppedItemEntity && !DroppedItemEntity.handlesEvent(event)) {
                wrapper.cancel();
                return;
            }
            if (fireAt != null) {
                entity.queueActorEvent(rawEvent, data, fireAt);
                wrapper.cancel();
                return;
            }
            final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
            final var rider = entityTracker.getClientPlayer();
            // The mount HUD also flashes on event 81, which has no Java damage packet.
            final boolean mountHurt = event == ActorEvent.HURT_WITHOUT_RECEIVING_DAMAGE && entity instanceof LivingEntity
                    && rider != null && rider.mountEntityRuntimeId() != -1 && rider.mountEntityRuntimeId() == entityRuntimeId;
            if ((entity == rider || mountHurt) && NativeUiHurtEvent.isHurt(rawEvent)
                    && channels.hasChannel(NativeUiHurtEvent.CHANNEL) && NativeActorMessage.hasStateChannel(channels::hasChannel)) {
                final PacketWrapper hurt = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                hurt.write(Types.STRING, NativeUiHurtEvent.CHANNEL);
                hurt.write(NativeUiHurtEvent.TYPE, new NativeUiHurtEvent(entity.nativeActorSnapshot().lifetime(), rawEvent, data));
                hurt.send(BedrockProtocol.class);
            }
            switch (event) {
                case NOTIFY_TRADE -> {
                    wrapper.cancel();
                    // The item stack net manager accounts for stock through request responses.
                    if (!gameSession.isInventoryServerAuthoritative()
                            && wrapper.user().get(InventoryTracker.class).getCurrentContainer() instanceof MerchantContainer merchant
                            && merchant.notifyTrade(entity.uniqueId(), data)) {
                        TradePackets.sendOffers(wrapper.user(), merchant);
                        PacketFactory.sendJavaContainerSetContent(wrapper.user(), merchant);
                    }
                }
                case FISHHOOK_FISHPOS, FISHHOOK_HOOKTIME, FISHHOOK_TEASE -> {
                    wrapper.cancel();
                    if (entity.javaType() == EntityTypes26_4.FISHING_BOBBER) {
                        final NativeFishingEvent feedback = NativeFishingEvent.fromMetadata(entity.javaId(), entity.javaUuid(),
                                NativeFishingEvent.Kind.fromId(rawEvent), entity.entityData());
                        final boolean nativeFeedback = wrapper.user().get(ChannelStorage.class).hasChannel(NativeFishingEvent.CHANNEL);
                        if (nativeFeedback) {
                            final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                            payload.write(Types.STRING, NativeFishingEvent.CHANNEL);
                            payload.write(NativeFishingEvent.TYPE, feedback);
                            payload.send(BedrockProtocol.class);
                        }
                        if (feedback.kind() == NativeFishingEvent.Kind.BITE) {
                            entity.playSound("splash");
                        }
                        if (!nativeFeedback) {
                            final Position3f position = entity.javaPosition();
                            final Position3f waterPosition = feedback.waterPosition(position, position.y());
                            final var block = wrapper.user().get(BlockStateRewriter.class).blockState(
                                    wrapper.user().get(ChunkTracker.class).getBlockState(new BlockPosition(
                                            (int) waterPosition.x(), (int) waterPosition.y(), (int) waterPosition.z())));
                            final boolean water = block != null && (block.namespacedIdentifier().equals("minecraft:water")
                                    || block.namespacedIdentifier().equals("minecraft:flowing_water"));
                            final float sample = feedback.kind() == NativeFishingEvent.Kind.APPROACH
                                    ? ThreadLocalRandom.current().nextFloat() : 0F;
                            for (final NativeFishingEvent.Emission emission : feedback.particles(position, position.y(), 0.15F, sample, water)) {
                                final var particle = BedrockProtocol.MAPPINGS.getBedrockToJavaParticles().get(emission.identifier());
                                if (particle != null) {
                                    final var direction = emission.direction();
                                    final var directed = new BedrockMappingData.JavaParticle(
                                            particle.particle(), direction.x(), direction.y(), direction.z(), 1F, 0);
                                    PacketFactory.sendJavaLevelParticles(wrapper.user(), emission.origin(), directed);
                                }
                            }
                        }
                    }
                }
                case SHAKE -> {
                    if (!entity.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_ARROW) || channels == null || !channels.hasChannel(ARROW_SHAKE)) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
                    wrapper.write(Types.STRING, ARROW_SHAKE);
                    wrapper.write(Types.UUID, entity.javaUuid());
                    wrapper.write(Types.VAR_INT, Math.max(0, data));
                }
                case HURT -> {
                    final CompoundTag damageTypeRegistry = gameSession.getJavaRegistries().getCompoundTag(RegistryKeys.DAMAGE_TYPE);
                    final SharedTypes_Legacy_ActorDamageCause damageCause = SharedTypes_Legacy_ActorDamageCause.getByValue(data, SharedTypes_Legacy_ActorDamageCause.Override);
                    // Java selects local hurt audio from the damage type. Remote players receive a separate sound.
                    final String damageType = entity == entityTracker.getClientPlayer() && isBerryContact(entity, damageCause)
                            ? "minecraft:sweet_berry_bush" : BedrockProtocol.MAPPINGS.getBedrockToJavaDamageCauses().get(damageCause);
                    final CompoundTag damageTypeEntry = damageTypeRegistry.getCompoundTag(damageType);

                    wrapper.setPacketType(ClientboundPackets26_4.DAMAGE_EVENT);
                    wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
                    wrapper.write(Types.VAR_INT, RegistryUtil.getRegistryIndex(damageTypeRegistry, damageTypeEntry)); // source type
                    wrapper.write(Types.OPTIONAL_VAR_INT, null); // source cause id
                    wrapper.write(Types.OPTIONAL_VAR_INT, null); // source direct id
                    wrapper.write(Types.BOOLEAN, false); // has source position
                    if (entity != entityTracker.getClientPlayer()) {
                        entity.playSound(hurtSound(entity, damageCause, gameSession));
                    }
                }
                case DEATH -> {
                    wrapper.cancel();
                    entity.playSound(mobSound(entity, "death"));
                    final boolean wasAlive = entity instanceof LivingEntity livingEntity && !livingEntity.isDead();
                    if (entity instanceof LivingEntity livingEntity) {
                        livingEntity.setHealth(0F);
                        livingEntity.sendAttribute("minecraft:health");
                        if (wasAlive) {
                            // Native spawns the death cloud when the 20-tick death animation ends, for the local player too.
                            livingEntity.startDeath();
                        }
                    } else {
                        PacketFactory.sendJavaEntityEvent(wrapper.user(), entity, EntityEvent.POOF);
                    }
                    if (entity == entityTracker.getClientPlayer()) {
                        PacketFactory.sendJavaLocalDeath(wrapper.user(), wasAlive);
                    }
                }
                case SQUID_FLEEING -> {
                    if (entity.javaType() == EntityTypes26_4.GLOW_SQUID) {
                        wrapper.setPacketType(ClientboundPackets26_4.SET_ENTITY_DATA);
                        wrapper.write(Types.VAR_INT, entity.javaId());
                        // Bedrock restarts the five-second glow fade on every ink burst.
                        wrapper.write(VersionedTypes.V26_4.entityDataList, List.of(new EntityData(
                                entity.getJavaEntityDataIndex(EntityDataFields.DARK_TICKS_REMAINING), VersionedTypes.V26_4.entityDataTypes().varIntType, 100)));
                    } else {
                        wrapper.cancel();
                    }
                    final SquidInk ink = squidInk(entity.javaType());
                    if (ink != null) {
                        entity.playSound(ink.soundEvent());
                        final Position3f position = entity.position().subtract(0F, entity.eyeOffset(), 0F);
                        final float width = actorBoxDimension(entity, ActorDataIds.RESERVED_053, SQUID_SIZE);
                        final float height = actorBoxDimension(entity, ActorDataIds.RESERVED_054, SQUID_SIZE);
                        final Position3f behind = viewVector(entity.rotation(), -0.25F);
                        final UserConnection user = wrapper.user();
                        if (!Float.isFinite(position.x()) || !Float.isFinite(position.y()) || !Float.isFinite(position.z())
                                || !Float.isFinite(behind.distanceTo(Position3f.ZERO))) {
                            return;
                        }
                        final NativeSquidInk burst = new NativeSquidInk(position, behind, width, height,
                                entity.javaType() == EntityTypes26_4.GLOW_SQUID, entity.entityFlags().contains(ActorFlags.BABY));
                        if (channels != null && channels.hasChannel(NativeSquidInk.CHANNEL)) {
                            final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
                            payload.write(Types.STRING, NativeSquidInk.CHANNEL);
                            payload.write(NativeSquidInk.TYPE, burst);
                            payload.send(BedrockProtocol.class);
                            return;
                        }
                        final Particle bubble = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:bubble"));
                        for (int i = 0; i < 5; i++) {
                            sendSquidParticle(user, bubble, burst, true);
                        }

                        // The ink emitter activates after 0.45 seconds at the original world position.
                        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get(ink.particle()));
                        user.getChannel().eventLoop().schedule(() -> {
                            if (!user.getChannel().isActive() || user.get(EntityTracker.class) != entityTracker) {
                                return;
                            }
                            for (int i = 0; i < burst.count(); i++) {
                                sendSquidParticle(user, particle, burst, false);
                            }
                        }, 450, TimeUnit.MILLISECONDS);
                    }
                }
                case FEED -> {
                    wrapper.cancel();
                    // Java predicts the current food use. Other server events still need local feedback.
                    if (entity instanceof ClientPlayerEntity player && player.foodUseFeed().suppressFeedback(data)) {
                        return;
                    }
                    final BedrockItem bedrockItem = new BedrockItem(data >> 16, (short) data, (byte) 1);
                    final ItemRewriter items = wrapper.user().get(ItemRewriter.class);
                    final String identifier = items.itemIdentifier(bedrockItem.identifier());
                    if (identifier == null || bedrockItem.isEmpty()) {
                        return;
                    }
                    final String sound = switch (identifier) {
                        case "minecraft:honey_bottle" -> "drink.honey";
                        case "minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion", "minecraft:milk_bucket",
                             "minecraft:ominous_bottle", "minecraft:medicine" -> "drink";
                        case "minecraft:sparkler" -> "sparkler.use";
                        case "minecraft:glow_stick" -> "glowstick.use";
                        default -> "drink".equals(items.foodProperties(bedrockItem).useAnimation()) ? "drink" : "eat";
                    };
                    final Position3f mouth = feedingPosition(entity);
                    entity.playSound(sound, mouth);
                    if (!"eat".equals(sound)) {
                        return;
                    }
                    final var item = items.javaItem(bedrockItem);
                    if (item.isEmpty()) {
                        return;
                    }
                    final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:item"));
                    particle.add(VersionedTypes.V26_4.itemTemplate, item); // item
                    PacketFactory.sendJavaLevelParticles(wrapper.user(), mouth,
                            new BedrockMappingData.JavaParticle(particle, 0.1F, 0.1F, 0.1F, 0.05F, 5));
                }
                case TAMING_FAILED, TAMING_SUCCEEDED, LOVE_HEARTS, VILLAGER_ANGRY, VILLAGER_HAPPY, BABY_AGE -> {
                    wrapper.cancel();
                    final boolean mood = event == ActorEvent.VILLAGER_ANGRY || event == ActorEvent.VILLAGER_HAPPY;
                    final boolean villager = entity.javaType() == EntityTypes26_4.VILLAGER && (mood || event == ActorEvent.LOVE_HEARTS);
                    if (mood && !villager) {
                        return;
                    }
                    final String particle = switch (event) {
                        case TAMING_FAILED -> "minecraft:smoke";
                        case VILLAGER_ANGRY -> "minecraft:angry_villager";
                        case VILLAGER_HAPPY, BABY_AGE -> "minecraft:happy_villager";
                        default -> "minecraft:heart";
                    };
                    final int count = villager ? 5 : event == ActorEvent.LOVE_HEARTS ? 3 : 7;
                    final float yOffset = villager ? 1F : 0.5F;
                    final Position3f position = entity.position().subtract(0F, entity.eyeOffset(), 0F);
                    final float width = actorBoxDimension(entity, ActorDataIds.RESERVED_053, 0F);
                    final float height = actorBoxDimension(entity, ActorDataIds.RESERVED_054, 0F);
                    final BedrockMappingData.JavaParticle effect = new BedrockMappingData.JavaParticle(
                            new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get(particle)), 0F, 0F, 0F, 0.02F, 1);
                    // Java randomizes packet offsets with a Gaussian. Bedrock samples a bounded box instead.
                    final ThreadLocalRandom random = ThreadLocalRandom.current();
                    for (int i = 0; i < count; i++) {
                        final Position3f point = new Position3f(position.x() + (2F * random.nextFloat() - 1F) * width,
                                position.y() + yOffset + random.nextFloat() * height, position.z() + (2F * random.nextFloat() - 1F) * width);
                        PacketFactory.sendJavaLevelParticles(wrapper.user(), point, effect);
                    }
                }
                case DRINK_MILK, DRINK_POTION -> {
                    wrapper.cancel();
                    if (entity instanceof LivingEntity || entity instanceof CustomEntity) {
                        entity.playSound(event == ActorEvent.DRINK_MILK ? "drink.milk" : "drink");
                    }
                }
                case HURT_WITHOUT_RECEIVING_DAMAGE -> {
                    wrapper.cancel();
                    // Java damage events flash red and play the local sound. Send only the sound for this event.
                    final var cause = SharedTypes_Legacy_ActorDamageCause.getByValue(data, SharedTypes_Legacy_ActorDamageCause.Override);
                    entity.playSound(hurtSound(entity, cause, gameSession));
                }
                case SPAWN_ALIVE -> {
                    wrapper.cancel();
                    // The native mob restores a dead actor's health to its maximum and clears its death state.
                    if (entity != entityTracker.getClientPlayer() && entity instanceof LivingEntity livingEntity && livingEntity.isDead()) {
                        livingEntity.setHealth(livingEntity.attributes().get("minecraft:health").maxValue());
                        livingEntity.sendAttribute("minecraft:health");
                    }
                }
                case GUARDIAN_MINING_FATIGUE -> {
                    if (entity != entityTracker.getClientPlayer()) {
                        wrapper.cancel();
                        return;
                    }
                    // Request only the apparition. Bedrock resolves the curse through the player's sound definitions.
                    wrapper.setPacketType(ClientboundPackets26_4.GAME_EVENT);
                    wrapper.write(Types.UNSIGNED_BYTE, (short) GameEventType.GUARDIAN_ELDER_EFFECT.ordinal());
                    wrapper.write(Types.FLOAT, 0F);
                    entity.playSound("elderguardian.curse");
                }
                case PUKE -> {
                    wrapper.cancel();
                    final BedrockMappingData.JavaParticle breath = BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEventParticles().get(ParticleType.DragonBreathFire);
                    if (breath != null) {
                        // The native dragon aims its breath at a fixed -45 degree pitch while it sits.
                        final Position3f rotation = entity.javaType().is(EntityTypes26_4.ENDER_DRAGON) && entity.entityFlags().contains(ActorFlags.SITTING)
                                ? new Position3f(-45F, entity.rotation().y(), 0F) : entity.rotation();
                        final Position3f head = headPosition(entity);
                        for (final DirectedParticle particle : dragonBreath(viewVector(rotation, 1F), head, ThreadLocalRandom.current()::nextGaussian)) {
                            WorldEffectPackets.sendDirectedParticle(wrapper.user(), ParticleType.DragonBreathFire, particle, breath);
                        }
                    }
                }
                case WITCH_HAT_MAGIC, SILVERFISH_MERGE_ANIM, INSTANT_DEATH -> {
                    if ((event == ActorEvent.WITCH_HAT_MAGIC && !entity.javaType().is(EntityTypes26_4.WITCH))
                            || (event == ActorEvent.SILVERFISH_MERGE_ANIM && !entity.javaType().is(EntityTypes26_4.SILVERFISH))) {
                        wrapper.cancel();
                        return;
                    }
                    if (event == ActorEvent.INSTANT_DEATH) {
                        entity.playSound("death", headPosition(entity));
                    }
                    final float height = actorBoxDimension(entity, ActorDataIds.RESERVED_054, 0F);
                    final float offset = event == ActorEvent.INSTANT_DEATH ? entity.eyeOffset() : 0F;
                    WorldEffectPackets.writeActorEmitter(wrapper, entity.position(), event, actorBoxDimension(entity, ActorDataIds.RESERVED_053, 0F),
                            Math.max(0F, height - offset));
                }
                case TREASURE_HUNT -> {
                    wrapper.cancel();
                    final BedrockMappingData.JavaParticle fireworks = BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEventParticles().get(ParticleType.Fireworks);
                    if (fireworks == null) {
                        return;
                    }
                    final Position3f origin = entity.position().subtract(0F, entity.eyeOffset(), 0F).add(viewVector(entity.rotation(), -1.5F));
                    final float width = actorBoxDimension(entity, ActorDataIds.RESERVED_053, 0F);
                    final float height = actorBoxDimension(entity, ActorDataIds.RESERVED_054, 0F);
                    final ThreadLocalRandom random = ThreadLocalRandom.current();
                    final BedrockMappingData.JavaParticle spark = new BedrockMappingData.JavaParticle(fireworks.particle(), 0F, 0F, 0F, 0.01F, 1);
                    for (int i = 0; i < 3; i++) {
                        final Position3f point = origin.add((random.nextFloat() - 0.5F) * width * 0.5F,
                                random.nextFloat() * height * 0.5F, (random.nextFloat() - 0.5F) * width * 0.5F);
                        PacketFactory.sendJavaLevelParticles(wrapper.user(), point, spark);
                    }
                }
                case BALLOON_POP -> {
                    final Position3f feet = entity.position().subtract(0F, entity.eyeOffset(), 0F);
                    final float width = actorBoxDimension(entity, ActorDataIds.RESERVED_053, 0F);
                    final float height = actorBoxDimension(entity, ActorDataIds.RESERVED_054, 0F);
                    final BedrockMappingData.JavaParticle gas = BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEventParticles().get(ParticleType.BalloonGas);
                    if (gas != null) {
                        final ThreadLocalRandom random = ThreadLocalRandom.current();
                        // Ten gas particles at random points of the actor's box, each with a velocity of up to 0.2 per axis.
                        for (int i = 0; i < BALLOON_GAS_PARTICLES; i++) {
                            final Position3f position = new Position3f(feet.x() + (random.nextFloat() - 0.5F) * width,
                                    feet.y() + random.nextFloat() * height, feet.z() + (random.nextFloat() - 0.5F) * width);
                            final Position3f velocity = new Position3f(random.nextFloat() * 0.4F - 0.2F,
                                    random.nextFloat() * 0.4F - 0.2F, random.nextFloat() * 0.4F - 0.2F);
                            WorldEffectPackets.sendDirectedParticle(wrapper.user(), ParticleType.BalloonGas, new DirectedParticle(position, velocity), gas);
                        }
                    }
                    final EntityData color = entity.entityData().get(ActorDataIds.COLOR_INDEX);
                    final int index = color != null && color.value() instanceof Number value ? value.intValue() & 15 : 0;
                    WorldEffectPackets.writeBalloonDebris(wrapper, feet, width, height, index);
                    entity.playSound("balloonpop");
                }
                case DRAGON_START_DEATH_ANIM -> {
                    wrapper.cancel();
                    // The native dragon sets its health to the minimum, which starts its death animation; Java plays it from zero health.
                    if (entity.javaType() == EntityTypes26_4.ENDER_DRAGON && entity instanceof LivingEntity livingEntity && !livingEntity.isDead()) {
                        livingEntity.setHealth(0F);
                        livingEntity.sendAttribute("minecraft:health");
                    }
                }
                case FINISHED_CHARGING_ITEM -> {
                    if (!(entity instanceof ClientPlayerEntity) || !channels.hasChannel(ItemUsePrediction.CHARGE_FINISHED_CHANNEL)) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
                    wrapper.write(Types.STRING, ItemUsePrediction.CHARGE_FINISHED_CHANNEL);
                    wrapper.write(Types.VAR_INT, entity.javaId());
                }
                case GROUND_DUST -> WorldEffectPackets.writeGroundDust(wrapper, entity);
                case KINETIC_DAMAGE_DEALT -> {
                    if (!(entity instanceof PlayerEntity) || !channels.hasChannel(NativeKineticHit.CHANNEL)
                            || !NativeActorMessage.hasStateChannel(channels::hasChannel)) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
                    wrapper.write(Types.STRING, NativeKineticHit.CHANNEL);
                    wrapper.write(NativeKineticHit.TYPE, new NativeKineticHit(entityRuntimeId, entity.nativeLifetime(), data));
                }
                case ZOMBIE_CONVERTING -> {
                    wrapper.cancel();
                    if (entity.javaType() == EntityTypes26_4.ZOMBIE_VILLAGER) {
                        entity.playSound("remedy", entity.position().add(0.5F, 0.5F, 0.5F));
                    }
                }
                case START_OFFER_FLOWER, STOP_OFFER_FLOWER -> {
                    if (!(entity instanceof LivingEntity living) || entity.javaType() != EntityTypes26_4.IRON_GOLEM) {
                        wrapper.cancel();
                        return;
                    }
                    final EntityEvent status = living.offerFlower(event == ActorEvent.START_OFFER_FLOWER ? data : 0);
                    wrapper.write(Types.INT, entity.javaId()); // entity id
                    wrapper.write(Types.BYTE, status.getValue()); // event
                }
                case ACTOR_GROW_UP -> {
                    final EntityData horns = entity.entityData().get(ActorDataIds.GOAT_HORN_COUNT);
                    // Bedrock initializes goats with both horns and restores them on growth.
                    if (entity.javaType() != EntityTypes26_4.GOAT || horns == null || Integer.valueOf(2).equals(horns.value())) {
                        wrapper.cancel();
                        return;
                    }
                    final List<EntityData> changes = new ArrayList<>();
                    entity.updateEntityData(new EntityData[]{new EntityData(horns.id(), EntityDataTypesBedrock.INT, 2)}, changes);
                    wrapper.setPacketType(ClientboundPackets26_4.SET_ENTITY_DATA);
                    wrapper.write(Types.VAR_INT, entity.javaId());
                    wrapper.write(VersionedTypes.V26_4.entityDataList, changes);
                }
                case PRIME_TNTCART -> {
                    wrapper.cancel();
                    if (entity instanceof MinecartEntity minecart) {
                        minecart.prime();
                    }
                }
                case UPDATE_STACK_SIZE -> {
                    final var stack = entity instanceof DroppedItemEntity dropped ? dropped.updateStackSize(data) : null;
                    if (stack == null) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.setPacketType(ClientboundPackets26_4.SET_ENTITY_DATA);
                    wrapper.write(Types.VAR_INT, entity.javaId());
                    wrapper.write(VersionedTypes.V26_4.entityDataList, List.of(new EntityData(
                            entity.getJavaEntityDataIndex(EntityDataFields.ITEM), VersionedTypes.V26_4.entityDataTypes.itemType, stack)));
                }
                case LEASH_DESTROYED -> {
                    wrapper.cancel();
                    dropLeash(wrapper.user(), entity);
                }
                default -> {
                    if (event == ActorEvent.TALISMAN_ACTIVATE && entity instanceof PlayerEntity && entity != entityTracker.getClientPlayer()) {
                        wrapper.cancel();
                        return;
                    }
                    if (event == ActorEvent.FIREWORKS_EXPLODE) {
                        final EntityData display = entity.entityData().get(ActorDataIds.DISPLAY_TILE_RUNTIME_ID);
                        if (display == null || display.dataType() != EntityDataTypesBedrock.TAG || !(display.value() instanceof CompoundTag tag) || tag.isEmpty()) {
                            wrapper.cancel();
                            return;
                        }
                    }
                    if (event == ActorEvent.START_ATTACKING && entity.javaType() == EntityTypes26_4.EVOKER_FANGS) {
                        entity.playSound("fang");
                    }
                    final EntityEvent javaEvent = javaEntityEvent(event, entity.javaType());
                    if (event == ActorEvent.START_ATTACKING && javaEvent == null && entity instanceof LivingEntity) {
                        wrapper.write(Types.VAR_INT, entity.javaId());
                        writeSwing(wrapper, entity, entityRuntimeId, HandSlot.Mainhand, ActorSwingSource.Attack);
                    } else if (javaEvent == null) {
                        wrapper.cancel();
                    } else {
                        wrapper.write(Types.INT, entity.javaId()); // entity id
                        wrapper.write(Types.BYTE, javaEvent.getValue()); // event
                    }
                }
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_ATTRIBUTES, ClientboundPackets26_4.UPDATE_ATTRIBUTES, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);

            final long entityRuntimeId;
            final long tick;
            final EntityAttribute[] attributes;
            try {
                entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                if (count < 0) {
                    wrapper.cancel();
                    return;
                }
                final List<EntityAttribute> decoded = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    final float minValue = wrapper.read(BedrockTypes.FLOAT_LE); // min value
                    final float maxValue = wrapper.read(BedrockTypes.FLOAT_LE); // max value
                    final float currentValue = wrapper.read(BedrockTypes.FLOAT_LE); // current value
                    final float defaultMinValue = wrapper.read(BedrockTypes.FLOAT_LE); // default min value
                    final float defaultMaxValue = wrapper.read(BedrockTypes.FLOAT_LE); // default max value
                    final float defaultValue = wrapper.read(BedrockTypes.FLOAT_LE); // default value
                    final String name = wrapper.read(BedrockTypes.STRING); // name
                    final int modifierCount = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                    if (modifierCount < 0 || !Float.isFinite(minValue) || !Float.isFinite(maxValue) || !Float.isFinite(currentValue)
                            || !Float.isFinite(defaultMinValue) || !Float.isFinite(defaultMaxValue) || !Float.isFinite(defaultValue)) {
                        wrapper.cancel();
                        return;
                    }
                    final List<EntityAttribute.Modifier> modifiers = new ArrayList<>();
                    for (int j = 0; j < modifierCount; j++) {
                        final String id = wrapper.read(BedrockTypes.STRING); // id
                        final String modifierName = wrapper.read(BedrockTypes.STRING); // name
                        final float amount = wrapper.read(BedrockTypes.FLOAT_LE); // amount
                        final AttributeModifierOperation operation = AttributeModifierOperation.getByValue(wrapper.read(BedrockTypes.INT_LE), AttributeModifierOperation.OPERATION_INVALID); // operation
                        final AttributeOperands operand = AttributeOperands.getByValue(wrapper.read(BedrockTypes.INT_LE), AttributeOperands.OPERAND_INVALID); // operand
                        final boolean isSerializable = wrapper.read(Types.BOOLEAN); // is serializable
                        if (!Float.isFinite(amount)) {
                            wrapper.cancel();
                            return;
                        }
                        modifiers.add(new EntityAttribute.Modifier(id, modifierName, amount, operation, operand, isSerializable));
                    }
                    decoded.add(new EntityAttribute(name, currentValue, minValue, maxValue, defaultValue, defaultMinValue, defaultMaxValue,
                            modifiers.toArray(EntityAttribute.Modifier[]::new)));
                }
                tick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
                attributes = decoded.toArray(EntityAttribute[]::new);
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }
            PlayerModeStorage.sendAttributeTiming(wrapper.user(), entityRuntimeId, tick);

            final Entity entity = entityTracker.getEntityByRid(entityRuntimeId);
            if (entity instanceof LivingEntity livingEntity) {
                final boolean wasAlive = !livingEntity.isDead();
                livingEntity.updateAttributes(attributes, wrapper);
                if (entity == entityTracker.getClientPlayer() && livingEntity.isDead()) {
                    PacketFactory.sendJavaLocalDeath(wrapper.user(), wasAlive);
                }
            } else {
                if (entity instanceof CustomEntity customEntity) {
                    customEntity.updateAgentMovement(attributes);
                }
                wrapper.cancel();
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_ENTITY_DATA, ClientboundPackets26_4.SET_ENTITY_DATA, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);

            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final EntityData[] entityData = wrapper.read(BedrockTypes.ENTITY_DATA_ARRAY); // entity data
            final EntityProperties entityProperties = wrapper.read(BedrockTypes.ENTITY_PROPERTIES); // entity properties
            final long tick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // tick

            final Entity entity = entityTracker.getEntityByRid(entityRuntimeId);
            if (entity == null) {
                wrapper.cancel();
                return;
            }

            final List<EntityData> javaEntityData = new ArrayList<>();
            final int previousSeat = entity.controllingSeat();
            final boolean local = entity == entityTracker.getClientPlayer();
            final boolean sleeping = local && entity.entityFlags().contains(ActorFlags.SLEEPING);
            entity.updateEntityData(entityData, javaEntityData);
            if (local && sleeping != entity.entityFlags().contains(ActorFlags.SLEEPING)) {
                entityTracker.getClientPlayer().reportSleeping(!sleeping);
                if (!sleeping) {
                    WorldEffectPackets.showSleepingPlayers(wrapper.user());
                }
            }
            if (previousSeat != entity.controllingSeat() && entity.passengers().size() > 1 && !entityTracker.nativeSeatSelection()) {
                PlayerActionPacketFactory.sendJavaSetPassengers(wrapper.user(), entity);
            }
            sendHistoricalMetadata(wrapper.user(), entityTracker, entity, entityData, tick);
            entity.translateEntityProperties(entityProperties, javaEntityData);
            if (!local && entityTracker.getClientPlayer() != null) {
                entityTracker.getClientPlayer().requestHoverRefresh(entity);
            }
            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(VersionedTypes.V26_4.entityDataList, javaEntityData); // entity data
        });
        protocol.registerClientbound(ClientboundBedrockPackets.MOB_EFFECT, ClientboundPackets26_4.UPDATE_MOB_EFFECT, wrapper -> {
            final long entityRuntimeId;
            final MobEffectPacketPayload_Event event;
            final int effectId;
            final int amplifier;
            final boolean showParticles;
            final int duration;
            final long tick;
            final boolean ambient;
            try {
                entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                event = MobEffectPacketPayload_Event.getByValue(wrapper.read(Types.BYTE), MobEffectPacketPayload_Event.Invalid);
                effectId = wrapper.read(BedrockTypes.VAR_INT);
                amplifier = wrapper.read(BedrockTypes.VAR_INT);
                showParticles = wrapper.read(Types.BOOLEAN);
                duration = wrapper.read(BedrockTypes.VAR_INT);
                tick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                ambient = wrapper.read(Types.BOOLEAN);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByRid(entityRuntimeId);
            if (!(entity instanceof LivingEntity livingEntity) || effectId == 0) {
                wrapper.cancel();
                return;
            }
            final String bedrockIdentifier = BedrockProtocol.MAPPINGS.getBedrockEffects().inverse().get(effectId);
            final String javaIdentifier = bedrockIdentifier == null ? null : BedrockProtocol.MAPPINGS.getBedrockToJavaEffects().get(bedrockIdentifier);
            if (javaIdentifier == null || !BedrockProtocol.MAPPINGS.getJavaEffects().containsKey(javaIdentifier)) {
                if (event == MobEffectPacketPayload_Event.Add || event == MobEffectPacketPayload_Event.Update) {
                    ViaBedrock.getPlatform().getLogger().warning("Ignoring unsupported Bedrock effect " + effectId + (bedrockIdentifier == null ? "" : " (" + bedrockIdentifier + ")"));
                }
                wrapper.cancel();
                return;
            }
            switch (event) {
                case Invalid -> wrapper.cancel();
                case Add, Update -> {
                    final int remaining = remainingEffectDuration(wrapper.user(), entityRuntimeId, tick, duration);
                    if (remaining == 0 && duration > 0) {
                        wrapper.cancel();
                        return;
                    }
                    final EntityEffect effect = new EntityEffect(bedrockIdentifier, amplifier, remaining, showParticles, ambient);
                    livingEntity.updateEffect(effect, wrapper, event == MobEffectPacketPayload_Event.Add);
                }
                case Remove -> {
                    wrapper.setPacketType(ClientboundPackets26_4.REMOVE_MOB_EFFECT);
                    livingEntity.removeEffect(bedrockIdentifier, wrapper);
                }
                default -> throw new IllegalStateException("Unhandled MobEffectPacketPayload_Event: " + event);
            }
            if (!wrapper.isCancelled()) {
                // A suppressed effect has no corresponding Java update to bind to this tick.
                PlayerModeStorage.effectChanged(wrapper.user(), entityRuntimeId, tick);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.ANIMATE, ClientboundPackets26_4.ANIMATE, wrapper -> {
            final AnimatePacketPayload_Action action = AnimatePacketPayload_Action.getByValue(wrapper.read(Types.UNSIGNED_BYTE), AnimatePacketPayload_Action.NoAction); // action
            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final float data = wrapper.read(BedrockTypes.FLOAT_LE);
            final String source = wrapper.read(BedrockTypes.OPTIONAL_STRING); // swing source
            final HandSlot hand = HandSlot.getByValue(wrapper.read(Types.UNSIGNED_BYTE));

            // The wire decoder checks the optional enum before dispatching to an actor.
            final ActorSwingSource cause = source == null ? ActorSwingSource.None : ActorSwingSource.getByName(source);
            if (cause == null) {
                wrapper.cancel();
                final PacketWrapper warning = wrapper.create(ServerboundBedrockPackets.PACKET_VIOLATION_WARNING);
                warning.write(BedrockTypes.VAR_INT, PacketViolationType.PacketMalformed.getValue());
                warning.write(BedrockTypes.VAR_INT, PacketViolationSeverity.TerminatingConnection.getValue());
                warning.write(BedrockTypes.VAR_INT, ClientboundBedrockPackets.ANIMATE.getId());
                warning.write(BedrockTypes.STRING, "This value is bound to 'ActorSwingSource' and expects one of the following strings: "
                        + "'none', 'build', 'mine', ... (6 others). Found: '" + (source.isEmpty() ? "" : "<invalid>") + "'\nreadNoHeader failed! packetId: " + ClientboundBedrockPackets.ANIMATE.getId());
                warning.sendToServer(BedrockProtocol.class);
                BedrockProtocol.kickForIllegalState(wrapper.user(), "Malformed swing source.");
                return;
            }

            final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByRid(entityRuntimeId);
            if (entity == null) {
                wrapper.cancel();
                return;
            }

            if (action == AnimatePacketPayload_Action.CriticalHit || action == AnimatePacketPayload_Action.MagicCriticalHit) {
                WorldEffectPackets.writeCriticalHit(wrapper, entity, action == AnimatePacketPayload_Action.MagicCriticalHit, data);
                return;
            }

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            switch (action) {
                case NoAction -> wrapper.cancel();
                case Swing -> {
                    if (!(entity instanceof LivingEntity) || hand == null
                            || hand == HandSlot.Offhand && !wrapper.user().get(GameSessionStorage.class).isOffhandParity()) {
                        wrapper.cancel();
                        return;
                    }
                    writeSwing(wrapper, entity, entityRuntimeId, hand, cause);
                }
                case WakeUp -> {
                    if (entity instanceof ClientPlayerEntity player) {
                        player.reportSleeping(false);
                    }
                    wrapper.write(Types.UNSIGNED_BYTE, (short) AnimateAction.WAKE_UP.ordinal()); // action
                }
                default -> throw new IllegalStateException("Unhandled AnimatePacket_Action: " + action);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.MOB_ARMOR_EQUIPMENT, ClientboundPackets26_4.SET_EQUIPMENT, wrapper -> {
            final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);
            final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final BedrockItem head = wrapper.read(itemRewriter.newItemType()); // head
            final BedrockItem chest = wrapper.read(itemRewriter.newItemType()); // chest
            final BedrockItem legs = wrapper.read(itemRewriter.newItemType()); // legs
            final BedrockItem feet = wrapper.read(itemRewriter.newItemType()); // feet
            final BedrockItem body = wrapper.read(itemRewriter.newItemType()); // body

            final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByRid(entityRuntimeId);
            if (!(entity instanceof LivingEntity living) || entity instanceof ClientPlayerEntity) {
                wrapper.cancel();
                return;
            }

            if ("minecraft:wolf".equals(entity.type())) {
                living.setWearingWolfArmor("minecraft:wolf_armor".equals(itemRewriter.itemIdentifier(body)));
            }
            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            wrapper.write(Types.BYTE, (byte) (EquipmentSlot.FEET.ordinal() | Byte.MIN_VALUE)); // slot
            wrapper.write(VersionedTypes.V26_4.item, itemRewriter.javaItem(feet)); // item
            wrapper.write(Types.BYTE, (byte) (EquipmentSlot.LEGS.ordinal() | Byte.MIN_VALUE)); // slot
            wrapper.write(VersionedTypes.V26_4.item, itemRewriter.javaItem(legs)); // item
            wrapper.write(Types.BYTE, (byte) (EquipmentSlot.CHEST.ordinal() | Byte.MIN_VALUE)); // slot
            wrapper.write(VersionedTypes.V26_4.item, itemRewriter.javaItem(chest)); // item
            // A sulfur cube's body slot mirrors its absorbed block, independent of armor updates.
            final boolean cube = entity.javaType() == EntityTypes26_4.SULFUR_CUBE;
            wrapper.write(Types.BYTE, (byte) (EquipmentSlot.HEAD.ordinal() | (cube ? 0 : Byte.MIN_VALUE))); // slot
            wrapper.write(VersionedTypes.V26_4.item, itemRewriter.javaItem(head)); // item
            if (!cube) {
                wrapper.write(Types.BYTE, (byte) EquipmentSlot.BODY.ordinal()); // slot
                wrapper.write(VersionedTypes.V26_4.item, itemRewriter.javaItem(body)); // item
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.MOB_EQUIPMENT, ClientboundPackets26_4.SET_EQUIPMENT, wrapper -> {
            final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);
            final long entityRuntimeId;
            BedrockItem item;
            final byte slot;
            final byte selectedSlot;
            final byte containerId;
            try {
                entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                item = wrapper.read(itemRewriter.newItemType());
                slot = wrapper.read(Types.BYTE);
                selectedSlot = wrapper.read(Types.BYTE);
                containerId = wrapper.read(Types.BYTE);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByRid(entityRuntimeId);
            if (entity == null) {
                wrapper.cancel();
                return;
            }
            if (entity instanceof ClientPlayerEntity) {
                final var inventory = wrapper.user().get(InventoryTracker.class).getInventoryContainer();
                if (containerId == inventory.containerId() && inventory.setSelectedHotbarSlot(selectedSlot)) {
                    wrapper.setPacketType(ClientboundPackets26_4.SET_HELD_SLOT);
                    wrapper.write(Types.VAR_INT, (int) selectedSlot);
                } else {
                    wrapper.cancel();
                }
                return;
            }

            wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
            final HandSlot hand;
            if (containerId == ContainerID.CONTAINER_ID_OFFHAND.getValue()) {
                hand = HandSlot.Offhand;
            } else if (entity instanceof PlayerEntity player) {
                if (containerId != ContainerID.CONTAINER_ID_INVENTORY.getValue()) {
                    wrapper.cancel();
                    return;
                }
                // MobEquipment writes one stack and selects a hotbar slot independently.
                item = player.updateRemoteHotbar(slot, item, selectedSlot);
                hand = HandSlot.Mainhand;
            } else {
                hand = HandSlot.getByValue(slot);
            }
            if (hand == HandSlot.Mainhand) {
                final var stack = itemRewriter.javaItem(item);
                final boolean cube = entity.javaType() == EntityTypes26_4.SULFUR_CUBE;
                wrapper.write(Types.BYTE, (byte) (EquipmentSlot.MAINHAND.ordinal() | (cube ? Byte.MIN_VALUE : 0))); // slot
                wrapper.write(VersionedTypes.V26_4.item, stack); // item
                if (cube) {
                    // Bedrock queries the hand. Java draws the absorbed block from body equipment.
                    wrapper.write(Types.BYTE, (byte) EquipmentSlot.BODY.ordinal());
                    wrapper.write(VersionedTypes.V26_4.item, stack.copy());
                }
                final boolean mainhandShield = item.identifier() == itemRewriter.getItems().getOrDefault("minecraft:shield", -1);
                if (entity.isMainhandShield() != mainhandShield) {
                    entity.setMainhandShield(mainhandShield);
                    if (entity.javaType().isOrHasParent(EntityTypes26_4.LIVING_ENTITY) && entity.entityFlags().contains(ActorFlags.BLOCKING)) {
                        final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, wrapper.user());
                        setEntityData.write(Types.VAR_INT, entity.javaId()); // entity id
                        setEntityData.write(VersionedTypes.V26_4.entityDataList, List.of(EntityMetadataRewriter.livingUseMetadata(entity))); // entity data
                        setEntityData.scheduleSend(BedrockProtocol.class);
                    }
                }
                if (entity.javaType() == EntityTypes26_4.ENDERMAN) {
                    // Native query.is_carrying_block (0x142cb9210) and the carried block render read the enderman's
                    // held block item. Java draws the carried block from CARRY_STATE instead of the hand.
                    final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, wrapper.user());
                    setEntityData.write(Types.VAR_INT, entity.javaId()); // entity id
                    setEntityData.write(VersionedTypes.V26_4.entityDataList, List.of(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.CARRY_STATE),
                            VersionedTypes.V26_4.entityDataTypes().optionalBlockStateType, EntityMetadataRewriter.carriedBlockState(item, wrapper.user().get(BlockStateRewriter.class)::javaId)))); // entity data
                    setEntityData.scheduleSend(BedrockProtocol.class);
                }
            } else if (hand == HandSlot.Offhand) {
                final boolean offhandShield = item.identifier() == itemRewriter.getItems().getOrDefault("minecraft:shield", -1);
                final boolean shieldChanged = entity.isOffhandShield() != offhandShield;
                entity.setOffhandShield(offhandShield);
                wrapper.write(Types.BYTE, (byte) EquipmentSlot.OFFHAND.ordinal()); // slot
                wrapper.write(VersionedTypes.V26_4.item, itemRewriter.javaItem(item)); // item
                if (shieldChanged && entity.javaType().isOrHasParent(EntityTypes26_4.LIVING_ENTITY)
                        && (entity.entityFlags().contains(ActorFlags.BLOCKING) || entity.entityFlags().contains(ActorFlags.USINGITEM))) {
                    final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, wrapper.user());
                    setEntityData.write(Types.VAR_INT, entity.javaId()); // entity id
                    setEntityData.write(VersionedTypes.V26_4.entityDataList, List.of(EntityMetadataRewriter.livingUseMetadata(entity))); // entity data
                    setEntityData.scheduleSend(BedrockProtocol.class);
                }
            } else {
                wrapper.cancel();
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.TAKE_ITEM_ENTITY, ClientboundPackets26_4.TAKE_ITEM_ENTITY, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final long itemEntityRuntimeId;
            final long collectorEntityRuntimeId;
            try {
                itemEntityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                collectorEntityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            final Entity itemEntity = entityTracker.getEntityByRid(itemEntityRuntimeId);
            final Entity collectorEntity = entityTracker.getEntityByRid(collectorEntityRuntimeId);
            // The Java listener casts the collector to LivingEntity before playing the pickup.
            if (itemEntity == null || collectorEntity == null || !collectorEntity.javaType().isOrHasParent(EntityTypes26_4.LIVING_ENTITY)) {
                wrapper.cancel();
                return;
            }
            final int amount = itemEntity instanceof DroppedItemEntity drop ? drop.pickupAmount() : switch (itemEntity.javaType()) {
                case ARROW, TRIDENT -> 1;
                default -> 0;
            };
            if (amount <= 0) {
                wrapper.cancel();
                return;
            }
            wrapper.write(Types.VAR_INT, itemEntity.javaId()); // item entity id
            wrapper.write(Types.VAR_INT, collectorEntity.javaId()); // collector entity id
            wrapper.write(Types.VAR_INT, amount); // amount
        });
        protocol.registerClientboundTransition(ClientboundBedrockPackets.SYNC_ENTITY_PROPERTY,
            State.CONFIGURATION, SYNC_ENTITY_PROPERTY_HANDLER,
            State.PLAY, SYNC_ENTITY_PROPERTY_HANDLER
        );
        protocol.registerClientbound(ClientboundBedrockPackets.PLAYER_UPDATE_ENTITY_OVERRIDES, null, wrapper -> {
            wrapper.cancel();
            final long entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG); // target id
            final int propertyIndex = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // property index
            final int variant = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            final UpdateType updateType = UpdateType.getByName(wrapper.read(BedrockTypes.STRING));
            if (updateType == null || updateType.getValue() != variant) {
                ViaBedrock.getPlatform().getLogger().warning("Received invalid entity property override update type");
                return;
            }
            final Number value = switch (updateType) {
                case SetIntOverride -> wrapper.read(BedrockTypes.INT_LE); // int value
                case SetFloatOverride -> wrapper.read(BedrockTypes.FLOAT_LE); // float value
                default -> null;
            };
            if (!applyPropertyOverride(wrapper.user().get(EntityPropertyTracker.class), entityUniqueId, propertyIndex, updateType, value)) {
                ViaBedrock.getPlatform().getLogger().warning("Received non-finite entity property override");
            }
        });
    }

    /**
     * Stores a per-player property override like the native client does. The native handler only updates its store;
     * the next property sync for the actor applies the value. The native packet schema rejects a non-finite float,
     * so this returns false and keeps the store unchanged for one.
     */
    static boolean applyPropertyOverride(final EntityPropertyTracker tracker, final long entityUniqueId, final int propertyIndex,
                                         final UpdateType updateType, final Number value) {
        switch (updateType) {
            case ClearOverrides -> tracker.clearOverrides(entityUniqueId);
            case RemoveOverride -> tracker.removeOverride(entityUniqueId, propertyIndex);
            case SetIntOverride, SetFloatOverride -> {
                if (value instanceof Float floatValue && !Float.isFinite(floatValue)) {
                    return false;
                }
                tracker.setOverride(entityUniqueId, propertyIndex, value);
            }
        }
        return true;
    }

    private static void sendHistoricalMetadata(final UserConnection user, final EntityTracker tracker, final Entity entity,
                                               final EntityData[] changes, final long tick) {
        if (tick == 0 || !tracker.nativeActorsJoined() || user.getProtocolInfo().getServerState() != State.PLAY
                || entity != tracker.getClientPlayer() && !tracker.isLocallyControlledVehicle(entity)) {
            return;
        }
        final ChannelStorage channels = user.get(ChannelStorage.class);
        final PlayerPredictionStorage predictions = user.get(PlayerPredictionStorage.class);
        if (channels == null || !channels.hasChannel(ActorMetadataCommand.CHANNEL) || predictions == null) {
            return;
        }
        final var timing = predictions.metadataTiming(tick);
        if (timing == null) {
            return;
        }
        final Long epoch = predictionEpoch(user, tracker, entity);
        if (epoch == null) {
            return;
        }
        Long flags = null;
        Long flags2 = null;
        Long flags3 = null;
        Float scale = null;
        for (EntityData change : changes) {
            final ActorDataIds id = ActorDataIds.getByValue(change.id());
            if (id == null || entity.entityData().get(id) != change) {
                continue;
            }
            switch (id) {
                case RESERVED_0 -> flags = change.value();
                case RESERVED_092 -> flags2 = change.value();
                case RESERVED_139 -> flags3 = change.value();
                case RESERVED_038 -> {
                    if (change.value() instanceof Float value && Float.isFinite(value)) {
                        scale = value;
                    }
                }
            }
        }
        if (flags == null && flags2 == null && flags3 == null && scale == null) {
            return;
        }
        final var target = new PlayerUpdateTiming(entity.javaId(), entity.javaUuid(), entity.nativeActorSnapshot().lifetime(), timing);
        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        payload.write(Types.STRING, ActorMetadataCommand.CHANNEL);
        payload.write(ActorMetadataCommand.TYPE, new ActorMetadataCommand(target, epoch, flags, flags2, flags3, scale));
        payload.send(BedrockProtocol.class);
    }

    private static Long predictionEpoch(final UserConnection user, final EntityTracker tracker, final Entity entity) {
        long vehicleEpoch = -1;
        if (entity != tracker.getClientPlayer()) {
            final VehiclePredictionStorage vehicles = user.get(VehiclePredictionStorage.class);
            final var context = vehicles == null ? null : vehicles.context();
            if (context == null || context.vehicle() == null || context.vehicle().javaId() != entity.javaId()
                    || context.vehicle().runtimeId() != entity.runtimeId() || context.vehicle().uniqueId() != entity.uniqueId()
                    || !context.vehicle().javaUuid().equals(entity.javaUuid())
                    || !context.vehicle().lifetime().equals(entity.nativeActorSnapshot().lifetime())) {
                return null;
            }
            vehicleEpoch = context.epoch();
        }
        return vehicleEpoch;
    }

    private static void writeTickedEntityMotion(final PacketWrapper wrapper, final long runtimeId, final Position3f motion, final long tick) {
        final EntityTracker tracker = wrapper.user().get(EntityTracker.class);
        final Entity entity = tracker.getEntityByRid(runtimeId);
        final PlayerPredictionStorage predictions = wrapper.user().get(PlayerPredictionStorage.class);
        final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
        if (entity == null || tick == 0 || predictions == null || predictions.inputFrame() < 0
                || channels == null || !channels.hasChannel(ActorMotionCommand.CHANNEL)
                || entity != tracker.getClientPlayer() && !tracker.isLocallyControlledVehicle(entity)) {
            writeEntityMotion(wrapper, runtimeId, motion);
            return;
        }
        final Long vehicleEpoch = predictionEpoch(wrapper.user(), tracker, entity);
        if (vehicleEpoch == null) {
            writeEntityMotion(wrapper, runtimeId, motion);
            return;
        }
        final long retainedTick = Long.compareUnsigned(tick, predictions.oldestInputTick()) < 0 ? predictions.oldestInputTick() : tick;
        final var timing = new MovementCorrectionTiming(tick, predictions.inputTick(), predictions.inputFrame(),
                predictions.oldestInputTick(), predictions.clientFrame(retainedTick + 1));
        wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
        wrapper.write(Types.STRING, ActorMotionCommand.CHANNEL);
        wrapper.write(ActorMotionCommand.TYPE, new ActorMotionCommand(entity.javaId(), entity.javaUuid(),
                entity.nativeActorSnapshot().lifetime(), vehicleEpoch, timing, motion));
    }

    private static int remainingEffectDuration(final UserConnection user, final long runtimeId, final long tick, final int duration) {
        if (tick == 0 || duration <= 0) {
            return duration;
        }
        final var player = user.get(EntityTracker.class).getClientPlayer();
        if (player == null || player.runtimeId() != runtimeId) {
            return duration;
        }
        final PlayerPredictionStorage predictions = user.get(PlayerPredictionStorage.class);
        // Retained changes already count down when the add-on replays subsequent inputs.
        if (predictions == null || Long.compareUnsigned(tick, predictions.inputTick()) >= 0 || predictions.timing(tick) != null) {
            return duration;
        }
        return Math.max(0, duration + (int) (tick - predictions.inputTick()));
    }

    private static void writeEntityMotion(final PacketWrapper wrapper, final long runtimeId, final Position3f motion) {
        final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByRid(runtimeId);
        if (entity == null) {
            wrapper.cancel();
            return;
        }
        wrapper.write(Types.VAR_INT, entity.javaId()); // entity id
        wrapper.write(Types.LOW_PRECISION_VECTOR, new Vector3d(motion.x(), motion.y(), motion.z())); // velocity
    }

    /**
     * The native actor handler clears the holder with the same setter as a server update: LEASHED off and LEASH_HOLDER -1.
     * Its only other effect is on the native rope simulation, which Java does not have.
     */
    static void dropLeash(final UserConnection user, final Entity entity) {
        final EntityData flags = entity.entityData().get(ActorDataIds.RESERVED_0);
        if (flags != null && flags.value() instanceof Long mask) {
            entity.entityData().put(ActorDataIds.RESERVED_0, new EntityData(flags.id(), flags.dataType(), mask & ~(1L << ActorFlags.LEASHED.getValue())));
        }
        final List<EntityData> javaEntityData = new ArrayList<>();
        entity.updateEntityData(new EntityData[]{new EntityData(ActorDataIds.LEASH_HOLDER.getValue(), EntityDataTypesBedrock.LONG, -1L)}, javaEntityData);
        if (!javaEntityData.isEmpty()) {
            final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, user);
            setEntityData.write(Types.VAR_INT, entity.javaId()); // entity id
            setEntityData.write(VersionedTypes.V26_4.entityDataList, javaEntityData); // entity data
            setEntityData.send(BedrockProtocol.class);
        }
    }

    /**
     * Native Squid and GlowSquid handle only the fleeing event: an ink emitter of 15 particles, or 8 for a baby, five
     * ink bubbles, and the class's ink squirt sound.
     */
    static SquidInk squidInk(final EntityTypes26_4 javaEntityType) {
        if (javaEntityType == EntityTypes26_4.GLOW_SQUID) {
            return new SquidInk("minecraft:glow_squid_ink", "glow_squid.ink_squirt");
        } else if (javaEntityType == EntityTypes26_4.SQUID) {
            return new SquidInk("minecraft:squid_ink", "squid.ink_squirt");
        }
        return null;
    }

    private static void sendSquidParticle(final UserConnection user, final Particle particle, final NativeSquidInk burst, final boolean bubble) {
        final Position3f velocity = burst.velocity(bubble);
        PacketFactory.sendJavaLevelParticles(user, burst.origin(), new BedrockMappingData.JavaParticle(particle, velocity.x(), velocity.y(), velocity.z(), 1F, 0));
    }

    private static Position3f viewVector(final Position3f rotation, final float scale) {
        final double pitch = Math.toRadians(rotation.x());
        final double yaw = Math.toRadians(rotation.y());
        return new Position3f((float) (-Math.sin(yaw) * Math.cos(pitch) * scale), (float) (-Math.sin(pitch) * scale), (float) (Math.cos(yaw) * Math.cos(pitch) * scale));
    }

    /** Box metadata holds the unscaled collision size; the native AABB multiplies it by the actor scale. */
    private static float actorBoxDimension(final Entity entity, final ActorDataIds id, final float fallback) {
        final EntityData dimension = entity.entityData().get(id);
        final EntityData scale = entity.entityData().get(ActorDataIds.RESERVED_038);
        final float size = dimension != null && dimension.value() instanceof Number number ? number.floatValue() : fallback;
        final float factor = scale != null && scale.value() instanceof Number number ? number.floatValue() : 1F;
        final float scaled = size * factor;
        return Float.isFinite(scaled) && scaled > 0F ? scaled : 0F;
    }

    /**
     * The native breath helper spawns eight rings of six particles. Each ring starts at one Gaussian offset, added to
     * all three axes, from the head. The horizontal view direction turns 45 degrees right, then 11.25 degrees left
     * after each ring, and the j-th particle of a ring moves 0.08 * j opposite that direction.
     */
    static List<DirectedParticle> dragonBreath(final Position3f view, final Position3f head, final DoubleSupplier gaussian) {
        final float length = (float) Math.sqrt(view.x() * view.x() + view.y() * view.y() + view.z() * view.z());
        final Position3f direction = length < 1.0E-4F ? new Position3f(0F, 0F, 0F) : new Position3f(view.x() / length, view.y() / length, view.z() / length);
        final float x = direction.x() * DIAGONAL;
        final float z = direction.z() * DIAGONAL;
        float a = x - z;
        float b = x + z;
        final float velocityY = direction.y() * -0.6F;
        final List<DirectedParticle> particles = new ArrayList<>(DRAGON_BREATH_RINGS * DRAGON_BREATH_RING_PARTICLES);
        for (int ring = 0; ring < DRAGON_BREATH_RINGS; ring++) {
            final float offset = (float) gaussian.getAsDouble() * 0.5F;
            final Position3f position = new Position3f(head.x() + offset, head.y() + offset, head.z() + offset);
            for (int j = 0; j < DRAGON_BREATH_RING_PARTICLES; j++) {
                particles.add(new DirectedParticle(position, new Position3f(a * -0.08F * j, velocityY, b * -0.08F * j)));
            }
            final float nextA = a * BREATH_RING_COS + b * BREATH_RING_SIN;
            b = b * BREATH_RING_COS - a * BREATH_RING_SIN;
            a = nextA;
        }
        return particles;
    }

    private static Position3f headPosition(final Entity entity) {
        if (entity.javaType().is(EntityTypes26_4.ENDER_DRAGON)) {
            return attachmentPosition(entity, -0.4375F, 0.25F);
        }
        return modelAttachment(entity, false);
    }

    private static Position3f feedingPosition(final Entity entity) {
        if (entity instanceof PlayerEntity) {
            return attachmentPosition(entity, 0.9F, 0.9F);
        }
        return modelAttachment(entity, true);
    }

    // Attachments 3 and 8 use the first and fourth pairs from the last constructor assignment.
    private static Position3f modelAttachment(final Entity entity, final boolean mouth) {
        return switch (entity.type()) {
            case "minecraft:axolotl", "minecraft:bee", "minecraft:camel", "minecraft:camel_husk",
                 "minecraft:cat", "minecraft:chicken", "minecraft:cow", "minecraft:goat", "minecraft:horse", "minecraft:llama",
                 "minecraft:mooshroom", "minecraft:ocelot", "minecraft:parrot", "minecraft:pig", "minecraft:polar_bear",
                 "minecraft:rabbit", "minecraft:sheep", "minecraft:sniffer", "minecraft:strider", "minecraft:turtle",
                 "minecraft:wolf" -> attachmentPosition(entity, mouth ? 0.9F : 0.85F, 0.85F);
            case "minecraft:armadillo" -> mouth ? attachmentPosition(entity, 0.8F, 0.24F) : attachmentPosition(entity, 0.6F, 0.84F);
            case "minecraft:panda" -> attachmentPosition(entity, mouth ? 0.65F : 0.85F, 0.95F);
            case "minecraft:ghast", "minecraft:happy_ghast" -> mouth ? attachmentPosition(entity, 0.5F, 0.2F) : attachmentPosition(entity, 0F, 0.5F);
            case "minecraft:nautilus" -> attachmentPosition(entity, -0.6F, mouth ? 0.15F : 0.25F);
            case "minecraft:breeze" -> attachmentPosition(entity, 0F, mouth ? 0.76F : 0.7F);
            case null, default -> attachmentPosition(entity, 0F, 0.85F);
        };
    }

    private static Position3f attachmentPosition(final Entity entity, final float depthFactor, final float heightFactor) {
        final Position3f feet = entity.position().subtract(0F, entity.eyeOffset(), 0F);
        final boolean player = entity instanceof PlayerEntity;
        final float height = heightFactor * actorBoxDimension(entity, ActorDataIds.RESERVED_054, player ? 1.8F : 0F);
        final float depth = depthFactor * actorBoxDimension(entity, ActorDataIds.RESERVED_053, player ? 0.6F : 0F);
        if (depth == 0F) {
            return feet.add(0F, height, 0F);
        }
        // Both attachments rotate with head yaw independently of the body.
        final double yaw = Math.toRadians(entity.rotation().z());
        return feet.add((float) (-Math.sin(yaw) * depth), height, (float) (Math.cos(yaw) * depth));
    }

    private static void writeSwing(final PacketWrapper wrapper, final Entity entity, final long runtimeId, final HandSlot hand, final ActorSwingSource cause) {
        if (entity instanceof ClientPlayerEntity player) {
            if (!player.startSwing(hand)) {
                wrapper.cancel();
                return;
            }
            ActorSwingPacketFactory.sendSwing(wrapper.user(), runtimeId, cause, hand);
        }
        wrapper.setPacketType(ClientboundPackets26_4.SWING_ANIMATION);
        wrapper.write(Types.VAR_INT, hand.getValue()); // hand
        wrapper.write(SwingAnimation.TYPE, entity instanceof ClientPlayerEntity player
                ? ItemRewriter.javaSwingAnimation(player.baseSwingDuration(hand)) : DEFAULT_SWING_ANIMATION);
    }

    static EntityEvent javaEntityEvent(final ActorEvent event, final EntityTypes26_4 javaEntityType) {
        return switch (event) {
            case SHAKE_WETNESS -> javaEntityType.is(EntityTypes26_4.WOLF) ? EntityEvent.SHAKE_WETNESS : null;
            case EAT_GRASS -> javaEntityType.is(EntityTypes26_4.SHEEP) ? EntityEvent.EAT_GRASS : null;
            case FIREWORKS_EXPLODE -> javaEntityType.is(EntityTypes26_4.FIREWORK_ROCKET) ? EntityEvent.FIREWORKS_EXPLODE : null;
            case TALISMAN_ACTIVATE -> EntityEvent.PROTECTED_FROM_DEATH;
            case VIBRATION_DETECTED -> EntityEvent.TENDRILS_SHIVER;
            // These Java actors use status 4 for their own attack animation instead of an arm swing.
            case START_ATTACKING -> switch (javaEntityType) {
                case IRON_GOLEM, RAVAGER, HOGLIN, ZOGLIN, WARDEN, EVOKER_FANGS -> EntityEvent.START_ATTACKING;
                default -> null;
            };
            case SHAKE_WETNESS_STOP -> javaEntityType.is(EntityTypes26_4.WOLF) ? EntityEvent.CANCEL_SHAKE_WETNESS : null;
            default -> null;
        };
    }

    private EntityPackets() {
    }

    /**
     * Bedrock carries a falling block's block runtime ID in its VARIANT field; Java reads the block state from the
     * spawn data. An unknown ID keeps Java's default block.
     */
    static int fallingBlockState(final EntityData[] entityData, final IntUnaryOperator javaBlockState) {
        for (final EntityData field : entityData) {
            if (field.id() == ActorDataIds.VARIANT.getValue() && field.value() instanceof Number variant) {
                return Math.max(javaBlockState.applyAsInt(variant.intValue()), 0);
            }
        }
        return 0;
    }

    private static boolean wolfArmorAbsorbs(final SharedTypes_Legacy_ActorDamageCause cause) {
        return switch (cause) {
            case Anvil, BlockExplosion, Campfire, Charging, Contact, EntityAttack, EntityExplosion, Fall,
                 FallingBlock, Fire, FireTick, Fireworks, FlyIntoWall, Lava, Lightning, Magma, Projectile,
                 RamAttack, SonicBoom, SoulCampfire, Stalactite, Stalagmite -> true;
            default -> false;
        };
    }

    private static String mobSound(final Entity entity, final String event) {
        if (entity.type() == null) {
            return event;
        }
        return switch (entity.type()) {
            case "minecraft:goat" -> {
                final EntityData variant = entity.entityData().get(ActorDataIds.VARIANT);
                yield variant != null && variant.value() instanceof Number value && value.intValue() == 1 ? event + ".screamer" : event;
            }
            case "minecraft:turtle" -> entity.entityFlags().contains(ActorFlags.BABY) ? event + ".baby" : event;
            // Only these actors have distinct in-water entries in the protocol 2259 sound tables.
            case "minecraft:guardian", "minecraft:elder_guardian", "minecraft:drowned", "minecraft:nautilus", "minecraft:zombie_nautilus" -> {
                final ChunkTracker chunks = entity.user().get(ChunkTracker.class);
                final Position3f feet = entity.javaPosition();
                if (chunks == null || feet == null) {
                    yield event;
                }
                final BlockPosition block = new BlockPosition(MathUtil.floor(feet.x()), MathUtil.floor(feet.y()), MathUtil.floor(feet.z()));
                yield chunks.hasWater(block) ? event + ".in.water" : event;
            }
            default -> event;
        };
    }

    private static boolean isBerryContact(final Entity entity, final SharedTypes_Legacy_ActorDamageCause cause) {
        if (cause != SharedTypes_Legacy_ActorDamageCause.Contact) {
            return false;
        }
        final Position3f feet = entity.javaPosition();
        final ChunkTracker chunks = entity.user().get(ChunkTracker.class);
        if (feet == null || chunks == null) {
            return false;
        }
        // Contact events omit the block. Bedrock visits the player's box with each face inset by 0.001.
        final var bounds = entity.boundingBoxDimensions();
        final float halfWidth = bounds.width().orElse(0.6F) / 2F;
        final float height = bounds.height().orElse(1.8F);
        final BlockStateRewriter blocks = entity.user().get(BlockStateRewriter.class);
        // Keep oversized server-supplied dimensions from forcing an unbounded chunk scan.
        if (halfWidth > 8F || height > 16F) {
            return isBerryBush(chunks, blocks, MathUtil.floor(feet.x()), MathUtil.floor(feet.y()), MathUtil.floor(feet.z()));
        }
        final int maxX = MathUtil.floor(feet.x() + halfWidth - 0.001F);
        final int maxY = MathUtil.floor(feet.y() + height - 0.001F);
        final int maxZ = MathUtil.floor(feet.z() + halfWidth - 0.001F);
        for (long x = MathUtil.floor(feet.x() - halfWidth + 0.001F); x <= maxX; x++) {
            for (long y = MathUtil.floor(feet.y() + 0.001F); y <= maxY; y++) {
                for (long z = MathUtil.floor(feet.z() - halfWidth + 0.001F); z <= maxZ; z++) {
                    if (isBerryBush(chunks, blocks, (int) x, (int) y, (int) z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isBerryBush(final ChunkTracker chunks, final BlockStateRewriter blocks, final int x, final int y, final int z) {
        final var block = blocks.blockState(chunks.getBlockState(new BlockPosition(x, y, z)));
        return block != null && "minecraft:sweet_berry_bush".equals(block.namespacedIdentifier());
    }

    private static String hurtSound(final Entity entity, final SharedTypes_Legacy_ActorDamageCause cause, final GameSessionStorage session) {
        if (entity instanceof LivingEntity living && living.isWearingWolfArmor() && wolfArmorAbsorbs(cause)) {
            return "hurt.reduced";
        }
        if (entity instanceof ArmadilloEntity armadillo && armadillo.isRolledUp()) {
            return "hurt.reduced";
        }
        if (!(entity instanceof PlayerEntity)) {
            return mobSound(entity, "hurt");
        }
        if (isBerryContact(entity, cause)) {
            return "block.sweet_berry_bush.hurt";
        }
        if (session.getBedrockBaseGameVersion().isLowerThan(PLAYER_HURT_SOUNDS)) {
            return "hurt";
        }
        return switch (cause) {
            case Fire, FireTick, Magma -> "mob.player.hurt_on_fire";
            case Drowning -> "mob.player.hurt_drown";
            case Freezing -> "mob.player.hurt_freeze";
            default -> "hurt";
        };
    }

    record SquidInk(String particle, String soundEvent) {
    }

    record DirectedParticle(Position3f position, Position3f velocity) {
    }

}
