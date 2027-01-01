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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.ChunkPosition;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import com.viaversion.viaversion.libs.fastutil.longs.Long2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.longs.Long2ObjectOpenHashMap;
import com.viaversion.viaversion.libs.fastutil.objects.Object2IntMap;
import com.viaversion.viaversion.libs.fastutil.objects.Object2IntOpenHashMap;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeActorPickingMessage;
import net.raphimc.viabedrock.api.model.NativeActorHitboxes;
import net.raphimc.viabedrock.api.model.NativeActorAttack;
import net.raphimc.viabedrock.api.model.entity.*;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.packet.NpcDialoguePackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorLinkType;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.EntityLink;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public class EntityTracker extends StoredObject {

    // EnderDragon.recreateFromPacket assigns the eight IDs following the dragon to its parts.
    private static final int DRAGON_PART_COUNT = 8;
    private final EntityReferenceTracker references = new EntityReferenceTracker(this::getEntityByUid);

    private final AtomicInteger idCounter = new AtomicInteger(2);
    private final InteractionHitboxProxies pickingHitboxes;

    private final Map<Long, NativeActorPickingMessage.Snapshot> publishedPicking = new HashMap<>();
    private boolean nativeActorsJoined;
    private boolean nativeAttackAdvertised;
    private ClientPlayerEntity clientPlayerEntity = null;
    private final Map<UUID, PlayerEntity> remotePlayersByUuid = new HashMap<>();
    private final Long2ObjectMap<Entity> entities = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<Long> runtimeIdToUniqueId = new Long2ObjectOpenHashMap<>();
    private final Int2ObjectMap<Long> javaIdToUniqueId = new Int2ObjectOpenHashMap<>();
    private final Map<Long, EntityLink> pendingEntityLinks = new LinkedHashMap<>();
    private final Set<Long> passengerUpdates = new LinkedHashSet<>();
    private final Object2IntMap<BlockPosition> itemFrames = new Object2IntOpenHashMap<>();
    private final Int2ObjectMap<ItemFrame> itemFramesByJavaId = new Int2ObjectOpenHashMap<>();

    public EntityTracker(final UserConnection user) {
        super(user);
        this.pickingHitboxes = new InteractionHitboxProxies(this::getNextJavaEntityId,
                change -> InteractionHitboxProxies.send(this.user(), change));
    }

    public Entity addEntity(final long uniqueId, final long runtimeId, final String type, final EntityTypes26_4 javaType) {
        final UUID javaUuid = UUID.randomUUID();
        final int javaId = javaType == EntityTypes26_4.ENDER_DRAGON ? this.idCounter.getAndAdd(1 + DRAGON_PART_COUNT) : this.getNextJavaEntityId();
        if (javaType.is(EntityTypes26_4.ARMADILLO)) {
            return this.addEntity(new ArmadilloEntity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid));
        } else if (javaType.isOrHasParent(EntityTypes26_4.ABSTRACT_BOAT)) {
            return this.addEntity(new BoatEntity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid, javaType));
        } else if (javaType == EntityTypes26_4.FALLING_BLOCK || javaType == EntityTypes26_4.TNT) {
            return this.addEntity(new CenteredBlockEntity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid, javaType));
        } else if (javaType.isOrHasParent(EntityTypes26_4.ABSTRACT_HORSE)) {
            return this.addEntity(new AbstractHorseEntity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid, javaType));
        } else if (javaType.isOrHasParent(EntityTypes26_4.MOB)) {
            return this.addEntity(new MobEntity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid, javaType));
        } else if (javaType.isOrHasParent(EntityTypes26_4.LIVING_ENTITY)) {
            return this.addEntity(new LivingEntity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid, javaType));
        } else if (javaType.isOrHasParent(EntityTypes26_4.ABSTRACT_MINECART)) {
            return this.addEntity(new MinecartEntity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid, javaType));
        } else {
            return this.addEntity(new Entity(this.user(), uniqueId, runtimeId, type, javaId, javaUuid, javaType));
        }
    }

    public <T extends Entity> T addEntity(final T entity) {
        return this.addEntity(entity, true);
    }

    public <T extends Entity> T addEntity(final T entity, final boolean updateTeam) {
        if (entity instanceof ClientPlayerEntity playerEntity) {
            this.clientPlayerEntity = playerEntity;
        }

        final Entity previous = this.entities.get(entity.uniqueId());
        if (previous != null) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Duplicate entity unique ID: " + entity.uniqueId());
            this.retireReplacedEntity(previous);
        }
        // Look up the runtime ID after removal, since both IDs may refer to the same actor.
        final Entity runtimeOwner = this.getEntityByRid(entity.runtimeId());
        if (runtimeOwner != null) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Duplicate entity runtime ID: " + entity.runtimeId());
            this.retireReplacedEntity(runtimeOwner);
        }
        if (entity instanceof PlayerEntity player && player != this.clientPlayerEntity) {
            final PlayerEntity profileOwner = this.remotePlayersByUuid.get(player.javaUuid());
            if (profileOwner != null) {
                this.retireReplacedEntity(profileOwner);
            }
            this.remotePlayersByUuid.put(player.javaUuid(), player);
        }
        this.entities.put(entity.uniqueId(), entity);
        if (this.javaIdToUniqueId.put(entity.javaId(), (Long) entity.uniqueId()) != null) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Duplicate Java entity ID: " + entity.javaId());
        }
        final int parts = javaPartCount(entity.javaType());
        if (parts > 0) {
            // Java numbers a multipart entity's parts after its own id and attacks the picked part's id.
            this.idCounter.accumulateAndGet(entity.javaId() + parts + 1, Math::max);
            for (int part = 1; part <= parts; part++) {
                this.javaIdToUniqueId.put(entity.javaId() + part, (Long) entity.uniqueId());
            }
        }
        this.runtimeIdToUniqueId.put(entity.runtimeId(), (Long) entity.uniqueId());

        if (updateTeam && entity instanceof PlayerEntity player) {
            player.createTeam();
        }

        this.resolvePendingEntityLinks();
        if (this.user().get(EntityTracker.class) == this) {
            entity.sendNativeActorSnapshot();
        }

        return entity;
    }

    public boolean conflictsWithClientPlayer(final long uniqueId, final long runtimeId) {
        return this.clientPlayerEntity != null && (this.clientPlayerEntity.uniqueId() == uniqueId
                || this.clientPlayerEntity.runtimeId() == runtimeId);
    }

    public boolean conflictsWithClientPlayer(final long uniqueId, final long runtimeId, final UUID uuid) {
        return this.conflictsWithClientPlayer(uniqueId, runtimeId)
                || this.clientPlayerEntity != null && uuid.equals(this.clientPlayerEntity.javaUuid());
    }

    private void retireReplacedEntity(final Entity entity) {
        this.removeEntity(entity);
        final PacketWrapper removeEntities = PacketWrapper.create(ClientboundPackets26_4.REMOVE_ENTITIES, this.user());
        removeEntities.write(Types.VAR_INT_ARRAY_PRIMITIVE, new int[]{entity.javaId()}); // entity ids
        removeEntities.send(BedrockProtocol.class);
    }

    public void removeEntity(final Entity entity) {
        if (entity instanceof ClientPlayerEntity) {
            throw new IllegalArgumentException("Cannot remove client player entity");
        }

        if (entity instanceof PlayerEntity player) {
            this.remotePlayersByUuid.remove(player.javaUuid(), player);
        }
        this.entities.remove(entity.uniqueId());
        final InventoryTracker inventory = this.user().get(InventoryTracker.class);
        if (inventory != null) {
            inventory.actorRemoved(entity.uniqueId());
        }
        final NpcDialogueStorage npcDialogue = this.user().get(NpcDialogueStorage.class);
        final var conversation = npcDialogue == null ? null : npcDialogue.current();
        if (npcDialogue != null && npcDialogue.close(entity.uniqueId())) {
            NpcDialoguePackets.closeScreen(this.user(), conversation.responseIdentifier());
        }
        this.runtimeIdToUniqueId.remove(entity.runtimeId());
        for (int part = 0; part <= javaPartCount(entity.javaType()); part++) {
            this.javaIdToUniqueId.remove(entity.javaId() + part);
        }
        this.discardPendingLinks(entity.uniqueId());
        this.passengerUpdates.remove(entity.uniqueId());
        for (Entity trackedEntity : this.entities.values()) {
            if (trackedEntity != this.clientPlayerEntity && trackedEntity.mountEntityRuntimeId() == entity.runtimeId()) {
                trackedEntity.setMountEntityRuntimeId(-1);
            }
            if (trackedEntity.passengers().contains(entity.uniqueId())) {
                trackedEntity.removePassenger(entity.uniqueId());
                this.passengerUpdates.add(trackedEntity.uniqueId());
            }
        }
        if (this.clientPlayerEntity != null && this.clientPlayerEntity.mountEntityRuntimeId() == entity.runtimeId()) {
            this.clientPlayerEntity.dismountVehicle(entity);
        }
        entity.remove();
    }

    public void discardPendingLinks(final long uniqueId) {
        this.pendingEntityLinks.values().removeIf(link -> link.fromEntityUniqueId() == uniqueId
                || link.toEntityUniqueId() == uniqueId);
    }

    /** A block seat supersedes the rider's link without requesting a vehicle exit or moving its other passengers. */
    public void detachForBlockSeat(final Entity passenger) {
        this.pendingEntityLinks.remove(passenger.uniqueId());
        if (passenger.mountEntityRuntimeId() == -1) {
            return;
        }

        final Entity vehicle = this.getEntityByRid(passenger.mountEntityRuntimeId());
        if (vehicle != null) {
            vehicle.removePassenger(passenger.uniqueId());
            this.passengerUpdates.add(vehicle.uniqueId());
        }
        passenger.setMountEntityRuntimeId(-1);
    }

    public void applyEntityLink(final EntityLink link) {
        if (link.type() == null) {
            return;
        }
        if (link.type() != ActorLinkType.None && link.fromEntityUniqueId() == link.toEntityUniqueId()) {
            return;
        }
        if (link.type() == ActorLinkType.None) {
            this.pendingEntityLinks.computeIfPresent(link.toEntityUniqueId(), (id, pending) ->
                    pending.fromEntityUniqueId() == link.fromEntityUniqueId() ? null : pending);
            final Entity vehicle = this.getEntityByUid(link.fromEntityUniqueId());
            // The local rider picks its exit from the seat it still holds, before the link leaves the passenger list.
            final boolean localRider = vehicle != null && this.clientPlayerEntity != null
                    && link.toEntityUniqueId() == this.clientPlayerEntity.uniqueId()
                    && this.clientPlayerEntity.mountEntityRuntimeId() == vehicle.runtimeId();
            if (localRider) {
                this.clientPlayerEntity.leaveVehicleOnUnlink(vehicle);
            }
            if (vehicle != null && vehicle.passengers().contains(link.toEntityUniqueId())) {
                vehicle.removePassenger(link.toEntityUniqueId());
                this.passengerUpdates.add(vehicle.uniqueId());
            }
            final Entity passenger = this.getEntityByUid(link.toEntityUniqueId());
            if (vehicle != null && passenger != null && passenger != this.clientPlayerEntity
                    && passenger.mountEntityRuntimeId() == vehicle.runtimeId()) {
                passenger.setMountEntityRuntimeId(-1);
            }
            if (localRider) {
                this.clientPlayerEntity.scheduleDismountPositionCorrection();
            }
            return;
        }

        // A rider can have only one mount. A late spawn must not replay an older ride.
        this.pendingEntityLinks.remove(link.toEntityUniqueId());
        final Entity vehicle = this.getEntityByUid(link.fromEntityUniqueId());
        final Entity passenger = this.getEntityByUid(link.toEntityUniqueId());
        if (vehicle == null || passenger == null) {
            this.pendingEntityLinks.put(link.toEntityUniqueId(), link);
            return;
        }
        this.applyResolvedEntityLink(vehicle, passenger);
    }

    public List<Entity> drainPassengerUpdates() {
        final List<Entity> vehicles = new ArrayList<>();
        for (long uniqueId : this.passengerUpdates) {
            final Entity vehicle = this.getEntityByUid(uniqueId);
            if (vehicle != null) {
                vehicles.add(vehicle);
            }
        }
        this.passengerUpdates.clear();
        return vehicles;
    }

    private void resolvePendingEntityLinks() {
        final Iterator<EntityLink> links = this.pendingEntityLinks.values().iterator();
        while (links.hasNext()) {
            final EntityLink link = links.next();
            final Entity vehicle = this.getEntityByUid(link.fromEntityUniqueId());
            final Entity passenger = this.getEntityByUid(link.toEntityUniqueId());
            if (vehicle != null && passenger != null) {
                links.remove();
                this.applyResolvedEntityLink(vehicle, passenger);
            }
        }
    }

    private void applyResolvedEntityLink(final Entity vehicle, final Entity passenger) {
        if (vehicle.passengers().contains(passenger.uniqueId())) {
            return;
        }
        // Java rejects a vehicle in the rider's passenger tree. Check before detaching the existing mount.
        Entity ancestor = vehicle;
        for (int depth = 0; ancestor != null; depth++) {
            if (ancestor == passenger || depth >= this.entities.size()) {
                return;
            }
            if (ancestor.mountEntityRuntimeId() == -1) {
                break;
            }
            ancestor = this.getEntityByRid(ancestor.mountEntityRuntimeId());
        }
        final Entity previousVehicle = this.getEntityByRid(passenger.mountEntityRuntimeId());
        if (previousVehicle != null && previousVehicle != vehicle) {
            previousVehicle.removePassenger(passenger.uniqueId());
            this.passengerUpdates.add(previousVehicle.uniqueId());
        }
        final Entity firstPassenger = vehicle.passengers().isEmpty() ? null : this.getEntityByUid(vehicle.passengers().getFirst());
        if (passenger instanceof PlayerEntity && firstPassenger != null && !(firstPassenger instanceof PlayerEntity)) {
            vehicle.addPrimaryPassenger(passenger.uniqueId());
        } else {
            vehicle.addPassenger(passenger.uniqueId());
        }
        this.passengerUpdates.add(vehicle.uniqueId());
        passenger.setMountEntityRuntimeId(vehicle.runtimeId());
    }

    public boolean nativeSeatSelection() {
        final ChannelStorage channels = this.user().get(ChannelStorage.class);
        return channels != null && channels.hasChannel(NativeActorMessage.DATA_CHANNEL);
    }

    /** Plain Java steers from the first seat. Keep the Bedrock list intact for rider positions and exits. */
    public List<Entity> javaPassengers(final Entity vehicle) {
        final List<Entity> riders = this.getTrackedPassengers(vehicle);
        final int seat = vehicle.controllingSeat();
        if (seat > 0 && seat < riders.size() && !this.nativeSeatSelection()) {
            riders.addFirst(riders.remove(seat));
        }
        return riders;
    }

    public List<Entity> getTrackedPassengers(final Entity vehicle) {
        final List<Entity> passengers = new ArrayList<>();
        for (long passengerUid : List.copyOf(vehicle.passengers())) {
            final Entity passenger = this.getEntityByUid(passengerUid);
            if (passenger == null) {
                vehicle.removePassenger(passengerUid);
            } else {
                passengers.add(passenger);
            }
        }
        return passengers;
    }

    public void spawnItemFrame(final BlockPosition position, final BlockState blockState) {
        this.removeItemFrame(position);

        if (!blockState.identifier().equals("frame") && !blockState.identifier().equals("glow_frame")) {
            throw new IllegalArgumentException("Block state must be a frame or glow_frame");
        }

        final int javaId = this.getNextJavaEntityId();
        this.itemFrames.put(position, javaId);
        final int facing = Integer.parseInt(blockState.properties().get("facing_direction"));
        this.itemFramesByJavaId.put(javaId, new ItemFrame(position, facing));

        final PacketWrapper spawnEntity = PacketWrapper.create(ClientboundPackets26_4.ADD_ENTITY, this.user());
        spawnEntity.write(Types.VAR_INT, javaId); // entity id
        spawnEntity.write(Types.UUID, UUID.randomUUID()); // uuid
        spawnEntity.write(Types.VAR_INT, blockState.identifier().equals("frame") ? EntityTypes26_4.ITEM_FRAME.getId() : EntityTypes26_4.GLOW_ITEM_FRAME.getId()); // type id
        spawnEntity.write(Types.DOUBLE, position.x() + 0.5D); // x
        spawnEntity.write(Types.DOUBLE, position.y() + 0.5D); // y
        spawnEntity.write(Types.DOUBLE, position.z() + 0.5D); // z
        spawnEntity.write(Types.LOW_PRECISION_VECTOR, Vector3d.ZERO); // velocity
        spawnEntity.write(Types.BYTE, (byte) 0); // pitch
        spawnEntity.write(Types.BYTE, (byte) 0); // yaw
        spawnEntity.write(Types.BYTE, (byte) 0); // head yaw
        spawnEntity.write(Types.VAR_INT, facing); // data
        spawnEntity.send(BedrockProtocol.class);
        this.updateItemFrame(position, this.user().get(ChunkTracker.class).getBlockEntity(position));
    }

    public void updateItemFrame(final BlockPosition position, final BedrockBlockEntity blockEntity) {
        if (!this.itemFrames.containsKey(position) || blockEntity == null) {
            return;
        }

        final CompoundTag tag = blockEntity.tag();
        final Item item = this.user().get(ItemRewriter.class).javaItemStack(tag.getCompoundTag("Item"));
        final float degrees = tag.get("ItemRotation") instanceof NumberTag rotationTag ? rotationTag.asFloat() : 0F;
        final CompoundTag bedrockItem = tag.getCompoundTag("Item");
        final int rotation = javaItemFrameRotation(degrees, bedrockItem != null && "minecraft:filled_map".equals(bedrockItem.getString("Name", "")));
        final EntityTypes26_4 frameType = EntityTypes26_4.ITEM_FRAME;
        final List<String> fields = BedrockProtocol.MAPPINGS.getJavaEntityDataFields().get(frameType);
        final List<EntityData> data = List.of(
                new EntityData(fields.indexOf(EntityDataFields.ITEM), VersionedTypes.V26_4.entityDataTypes.itemType,
                        item == null ? StructuredItem.empty() : item),
                new EntityData(fields.indexOf(EntityDataFields.ROTATION), VersionedTypes.V26_4.entityDataTypes.varIntType, rotation)
        );
        final PacketWrapper metadata = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, this.user());
        metadata.write(Types.VAR_INT, this.itemFrames.getInt(position));
        metadata.write(VersionedTypes.V26_4.entityDataList, data);
        metadata.send(BedrockProtocol.class);
    }

    /**
     * Bedrock stores the item rotation in degrees. Java stores eighth turns, and turns maps by
     * {@code rotation % 4} quarter turns, so a map needs quarter turns instead.
     */
    static int javaItemFrameRotation(final float degrees, final boolean map) {
        final int steps = map ? 4 : 8;
        return Math.floorMod(Math.round(degrees / (360F / steps)), steps);
    }

    public void removeItemFrame(final BlockPosition position) {
        if (this.itemFrames.containsKey(position)) {
            final int javaId = this.itemFrames.removeInt(position);
            this.itemFramesByJavaId.remove(javaId);
            final PacketWrapper removeEntities = PacketWrapper.create(ClientboundPackets26_4.REMOVE_ENTITIES, this.user());
            removeEntities.write(Types.VAR_INT_ARRAY_PRIMITIVE, new int[]{javaId}); // entity ids
            removeEntities.send(BedrockProtocol.class);
        }
    }

    public void removeItemFrame(final ChunkPosition chunkPos) {
        final List<BlockPosition> toRemove = new ArrayList<>();
        for (BlockPosition position : this.itemFrames.keySet()) {
            if (position.x() >> 4 == chunkPos.chunkX() && position.z() >> 4 == chunkPos.chunkZ()) {
                toRemove.add(position);
            }
        }
        for (BlockPosition position : toRemove) {
            this.removeItemFrame(position);
        }
    }

    public boolean nativeActorsJoined() {
        return this.nativeActorsJoined;
    }

    public void markNativeActorsJoined() {
        this.nativeActorsJoined = true;
        this.sendNativeActorSnapshots();
        this.sendNativePickingSnapshots();
        this.sendMovementEffectSnapshots();
        this.sendUnderwaterMovementSnapshots();
        this.sendFlightMovementSnapshot();
    }

    public void sendFlightMovementSnapshot() {
        if (this.clientPlayerEntity != null) {
            this.clientPlayerEntity.sendFlightMovementSnapshot();
        }
    }

    public List<Entity> getEntities() {
        return List.copyOf(this.entities.values());
    }

    public void sendNativeActorSnapshots() {
        this.entities.values().forEach(entity -> entity.sendNativeActorSnapshot(true));
    }

    public void sendNativePickingSnapshots() {
        this.advertiseNativeAttack();
        this.entities.values().forEach(entity -> {
            if (!(entity instanceof ClientPlayerEntity)) {
                this.pickingHitboxes.update(entity.uniqueId(), entity.position(), this.resolvedPickingHitboxes(entity));
            }
            this.sendNativePickingSnapshot(entity, true);
        });
    }

    private boolean nativePickingAvailable() {
        return this.nativeActorsJoined && this.user().getProtocolInfo().getServerState() == State.PLAY
                && this.user().has(ChannelStorage.class)
                && NativeActorMessage.hasStateChannel(this.user().get(ChannelStorage.class)::hasChannel)
                && this.user().get(ChannelStorage.class).hasChannel(NativeActorPickingMessage.CHANNEL);
    }

    private void advertiseNativeAttack() {
        if (!this.nativePickingAvailable()) {
            return;
        }
        if (!this.nativeAttackAdvertised) {
            final PacketWrapper register = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user());
            register.write(Types.STRING, "minecraft:register");
            register.write(Types.REMAINING_BYTES, NativeActorAttack.CHANNEL.getBytes(StandardCharsets.UTF_8));
            register.send(BedrockProtocol.class);
            this.nativeAttackAdvertised = true;
        }
    }

    private void sendNativePickingSnapshot(final Entity entity, final boolean force) {
        if (entity instanceof ClientPlayerEntity || !this.nativePickingAvailable()) {
            return;
        }
        this.advertiseNativeAttack();
        final var actor = entity.nativeActorSnapshot();
        final var parts = this.pickingHitboxes.parts(entity.uniqueId()).stream().map(proxy -> {
            final var size = proxy.box().dimensions();
            return new NativeActorPickingMessage.Part(proxy.uuid(), size.x(), size.y(), size.z());
        }).toList();
        final var snapshot = new NativeActorPickingMessage.Snapshot(entity.javaUuid(), actor.lifetime(),
                NativeActorHitboxes.PICK_PADDING, parts);
        if (force || !snapshot.equals(this.publishedPicking.get(entity.uniqueId()))) {
            this.sendNativePickingMessage(snapshot);
            this.publishedPicking.put(entity.uniqueId(), snapshot);
        }
    }

    private void sendNativePickingMessage(final NativeActorPickingMessage message) {
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user());
        packet.write(Types.STRING, NativeActorPickingMessage.CHANNEL);
        packet.write(NativeActorPickingMessage.TYPE, message);
        packet.send(BedrockProtocol.class);
    }

    public void sendMovementEffectSnapshots() {
        if (this.nativeActorsJoined) {
            this.entities.values().forEach(Entity::sendMovementEffectSnapshot);
        }
    }

    public void sendUnderwaterMovementSnapshots() {
        if (this.nativeActorsJoined) {
            for (Entity entity : this.entities.values()) {
                if (entity instanceof LivingEntity livingEntity) {
                    livingEntity.sendUnderwaterMovementSnapshot();
                }
            }
        }
    }

    public void sendNativeCustomEntitySnapshot() {
        for (Entity entity : this.entities.values()) {
            if (entity instanceof CustomEntity customEntity) {
                customEntity.refreshNativeRenderer();
            }
        }
    }

    /** Advance remote actors on the same simulation ticks as the Java level. */
    public void tick() {
        for (Entity entity : this.entities.values()) {
            if (entity != this.clientPlayerEntity) {
                entity.tick();
            }
        }
    }

    public void tickOverlays() {
        final PlayerWaypointTracker waypoints = this.user().get(PlayerWaypointTracker.class);
        if (waypoints != null) {
            waypoints.tick();
        }
        final PrimitiveShapeTracker shapes = this.user().get(PrimitiveShapeTracker.class);
        if (shapes != null) {
            shapes.tick();
        }
    }

    public void prepareForRespawn() {
        for (Entity entity : this.entities.values()) {
            entity.remove();
        }
        final PrimitiveShapeTracker shapes = this.user().get(PrimitiveShapeTracker.class);
        if (shapes != null) {
            shapes.onRespawn();
        }
    }

    public Entity getEntityByRid(final long runtimeId) {
        final Long uniqueId = this.runtimeIdToUniqueId.get(runtimeId);
        if (uniqueId == null) {
            return null;
        }
        return this.entities.get(uniqueId.longValue());
    }

    public EntityReferenceTracker references() {
        return this.references;
    }

    public void entitySpawned(final Entity entity) {
        EntityReferenceTracker.sendUpdates(this.user(), this.references.actorSpawned(entity));
        if (!(entity instanceof ClientPlayerEntity)) {
            this.pickingHitboxes.spawn(entity.uniqueId(), entity.position(), this.resolvedPickingHitboxes(entity));
            this.sendNativePickingSnapshot(entity, false);
        }
    }

    List<NativeActorHitboxes.Box> resolvedPickingHitboxes(final Entity entity) {
        final var authored = entity.pickingHitboxes();
        if (!authored.isEmpty() || !this.nativePickingAvailable()) {
            return NativeActorHitboxes.picking(authored);
        }
        if (entity.javaType() == EntityTypes26_4.ENDER_DRAGON) {
            // The client picks the dragon by the body parts that it moves itself, never by its 13 by 4 physical box.
            return List.of();
        }
        if (NativeActorHitboxes.LEASH_KNOT.equals(entity.type())) {
            return List.of(NativeActorHitboxes.physical(NativeActorHitboxes.LEASH_KNOT_SIZE, NativeActorHitboxes.LEASH_KNOT_SIZE, entity.eyeOffset()));
        }
        final var physical = entity.boundingBoxDimensions();
        if (physical.width().isEmpty() || physical.height().isEmpty()) {
            return authored;
        }
        return List.of(NativeActorHitboxes.physical(physical.width().orElseThrow(), physical.height().orElseThrow(), entity.eyeOffset()));
    }

    public void refreshPickingHitboxes(final Entity entity) {
        this.pickingHitboxes.update(entity.uniqueId(), entity.position(), this.resolvedPickingHitboxes(entity));
        this.sendNativePickingSnapshot(entity, false);
    }

    public static void removeEntityReferences(final UserConnection user, final Entity entity) {
        if (user != null) {
            final EntityTracker tracker = user.get(EntityTracker.class);
            if (tracker != null) {
                tracker.pickingHitboxes.remove(entity.uniqueId());
                final var published = tracker.publishedPicking.remove(entity.uniqueId());
                if (published != null && tracker.nativePickingAvailable()) {
                    tracker.sendNativePickingMessage(new NativeActorPickingMessage.Remove(published.owner(), published.lifetime()));
                }
                EntityReferenceTracker.sendUpdates(user, tracker.references.actorRemoved(entity));
            }
        }
    }

    public Entity getEntityByUid(final long uniqueId) {
        return this.entities.get(uniqueId);
    }

    public Entity getEntityByJid(final int javaId) {
        final var proxy = this.pickingHitboxes.alias(javaId);
        if (proxy != null) {
            return this.entities.get(proxy.ownerId());
        }
        final Long uniqueId = this.javaIdToUniqueId.get(javaId);
        return uniqueId == null ? null : this.entities.get(uniqueId.longValue());
    }

    /** Resolve the clicked proxy or owner only while its published actor lifetime is current. */
    public Entity nativeAttackTarget(final NativeActorAttack attack) {
        if (!this.nativeAttackAdvertised || !this.nativePickingAvailable()) {
            return null;
        }
        final Entity entity = this.getEntityByJid(attack.target());
        if (entity == null || entity instanceof ClientPlayerEntity || !entity.javaUuid().equals(attack.owner())) {
            return null;
        }
        final var published = this.publishedPicking.get(entity.uniqueId());
        return published != null && published.lifetime().equals(attack.lifetime()) ? entity : null;
    }

    /** Java interaction coordinates are relative to the clicked frontend target. */
    public Position3f interactionClickPosition(final int javaId, final Vector3d relative) {
        final var proxy = this.pickingHitboxes.alias(javaId);
        if (proxy != null) {
            return proxy.clickPosition(relative);
        }
        final Entity entity = this.getEntityByJid(javaId);
        if (entity == null) {
            throw new IllegalArgumentException("Unknown interaction target");
        }
        return entity.javaPosition().add((float) relative.x(), (float) relative.y(), (float) relative.z());
    }

    public ItemFrame getItemFrameByJid(final int javaId) {
        return this.itemFramesByJavaId.get(javaId);
    }

    public Entity getAttackTarget(final int javaId) {
        final Entity entity = this.getEntityByJid(javaId);
        if (entity != null) {
            return entity;
        }

        // Only Java has separate part IDs. Resolve them against live dragons for attacks only.
        for (int offset = 1; offset <= DRAGON_PART_COUNT; offset++) {
            final Entity parent = this.getEntityByJid(javaId - offset);
            if (parent != null && parent.javaType() == EntityTypes26_4.ENDER_DRAGON) {
                return parent;
            }
        }
        return null;
    }

    /** Native vehicle control follows the selected seat, with saddle and tame gates for horses. */
    public boolean isLocallyControlledVehicle(final Entity vehicle) {
        if (!(vehicle instanceof BoatEntity || vehicle instanceof AbstractHorseEntity)
                || this.getEntityByRid(vehicle.runtimeId()) != vehicle || vehicle.passengers().isEmpty()) {
            return false;
        }
        if (vehicle instanceof AbstractHorseEntity horse && !horse.isClientPredicted()) {
            return false;
        }
        final Entity controller = this.getClientPlayer();
        return controller != null && vehicle.controlledBy(controller.uniqueId()) && this.getEntityByUid(controller.uniqueId()) == controller
                && this.getEntityByRid(controller.runtimeId()) == controller;
    }

    public ClientPlayerEntity getClientPlayer() {
        return this.clientPlayerEntity;
    }

    public boolean isEmpty() {
        return this.entities.isEmpty() || (this.entities.size() == 1 && this.entities.containsKey(this.clientPlayerEntity.uniqueId()));
    }

    /** The Java client creates eight ender dragon parts with the ids directly after the dragon. */
    static int javaPartCount(final EntityTypes26_4 javaType) {
        return javaType == EntityTypes26_4.ENDER_DRAGON ? 8 : 0;
    }

    public int getNextJavaEntityId() {
        return this.idCounter.getAndIncrement();
    }

    public record ItemFrame(BlockPosition position, int facing) {
    }

}
