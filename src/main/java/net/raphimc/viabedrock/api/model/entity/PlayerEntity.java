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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.java.PlayerTeamMethod;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.TeamCollisionRule;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.TeamVisibility;
import net.raphimc.viabedrock.protocol.data.generated.java.Attributes;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.BlockSeatSupport;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.PassengerOfBlocks;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.packet.PassengerOfBlockPackets;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public class PlayerEntity extends LivingEntity {

    protected static final float STANDING_EYE_OFFSET = 1.62001F;

    // The native player collision box, used when the server sends no collision metadata.
    private static final float PLAYER_WIDTH = 0.6F;
    private static final float PLAYER_HEIGHT = 1.8F;

    protected PlayerAbilities abilities;
    private BlockSeatSupport blockSeatSupport;

    private final BedrockItem[] remoteHotbar = BedrockItem.emptyArray(9);
    private int remoteSelectedSlot;

    private boolean crawling;
    private BlockPosition sleepingPosition;

    public PlayerEntity(final UserConnection user, final long runtimeId, final int javaId, final UUID javaUuid, final PlayerAbilities abilities) {
        super(user, abilities.entityUniqueId(), runtimeId, "minecraft:player", javaId, javaUuid, EntityTypes26_4.PLAYER);

        this.abilities = abilities;
    }

    public BedrockItem updateRemoteHotbar(final int slot, final BedrockItem item, final int selectedSlot) {
        if (slot >= 0 && slot < this.remoteHotbar.length) {
            this.remoteHotbar[slot] = item;
        }
        if (selectedSlot >= 0 && selectedSlot < this.remoteHotbar.length) {
            this.remoteSelectedSlot = selectedSlot;
        }
        return this.remoteHotbar[this.remoteSelectedSlot];
    }

    public void trackBlockSeat(final PassengerOfBlocks seat) {
        this.blockSeatSupport = seat == null || seat.blockType() == 0 ? null : new BlockSeatSupport(seat);
    }

    @Override
    public void setMountEntityRuntimeId(final long runtimeId) {
        if (runtimeId != -1) {
            this.blockSeatSupport = null;
        }
        super.setMountEntityRuntimeId(runtimeId);
    }

    @Override
    public void tick() {
        super.tick();
        this.checkBlockSeat();
    }

    public void checkBlockSeat() {
        if (this.blockSeatSupport == null) {
            return;
        }
        final ChunkTracker chunks = this.user().get(ChunkTracker.class);
        final BlockStateRewriter blocks = this.user().get(BlockStateRewriter.class);
        if (chunks != null && blocks != null && this.blockSeatSupport.replaced(chunks, blocks)) {
            PassengerOfBlockPackets.leaveBlockSeat(this);
        }
    }

    public final void createTeam() {
        final PacketWrapper setPlayerTeam = PacketWrapper.create(ClientboundPackets26_4.SET_PLAYER_TEAM, this.user);
        setPlayerTeam.write(Types.STRING, "vb_" + this.javaId); // team name
        setPlayerTeam.write(Types.BYTE, (byte) PlayerTeamMethod.ADD.ordinal()); // mode
        setPlayerTeam.write(Types.TAG, TextUtil.stringToNbt("vb_" + this.javaId)); // display name
        setPlayerTeam.write(Types.TAG, TextUtil.stringToNbt("")); // prefix
        setPlayerTeam.write(Types.TAG, TextUtil.stringToNbt("")); // suffix
        setPlayerTeam.write(Types.VAR_INT, TeamVisibility.ALWAYS.ordinal()); // name tag visibility
        setPlayerTeam.write(Types.VAR_INT, TeamCollisionRule.NEVER.ordinal()); // collision rule
        setPlayerTeam.write(Types.BOOL_OPTIONAL_VAR_INT, null); // color
        setPlayerTeam.write(Types.BYTE, (byte) 3); // flags
        setPlayerTeam.write(Types.STRING_ARRAY, new String[]{StringUtil.encodeUuid(this.javaUuid)}); // players
        setPlayerTeam.send(BedrockProtocol.class);
    }

    public final void updateName(final String name) {
        this.setName(name);
        this.updateNameTag();
    }

    private void updateNameTag() {
        final EntityData metadata = this.entityData.get(ActorDataIds.NAME);
        final String displayName = metadata == null ? this.name : metadata.value();
        final PacketWrapper setPlayerTeam = PacketWrapper.create(ClientboundPackets26_4.SET_PLAYER_TEAM, this.user);
        setPlayerTeam.write(Types.STRING, "vb_" + this.javaId); // team name
        setPlayerTeam.write(Types.BYTE, (byte) PlayerTeamMethod.CHANGE.ordinal()); // mode
        setPlayerTeam.write(Types.TAG, TextUtil.stringToNbt("vb_" + this.javaId)); // display name
        setPlayerTeam.write(Types.TAG, TextUtil.stringToNbt(displayName, this.user)); // prefix
        setPlayerTeam.write(Types.TAG, TextUtil.stringToNbt("")); // suffix
        setPlayerTeam.write(Types.VAR_INT, (displayName.isEmpty() ? TeamVisibility.NEVER : TeamVisibility.ALWAYS).ordinal()); // name tag visibility
        setPlayerTeam.write(Types.VAR_INT, TeamCollisionRule.NEVER.ordinal()); // collision rule
        setPlayerTeam.write(Types.BOOL_OPTIONAL_VAR_INT, null); // color
        setPlayerTeam.write(Types.BYTE, (byte) 3); // flags
        setPlayerTeam.send(BedrockProtocol.class);
    }

    public final void sendInitialEntityData() {
        final List<EntityData> entityData = new ArrayList<>();
        entityData.add(new EntityData(this.getJavaEntityDataIndex(EntityDataFields.PLAYER_MODE_CUSTOMISATION), VersionedTypes.V26_4.entityDataTypes.byteType, (byte) 0xFF));

        final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, this.user);
        setEntityData.write(Types.VAR_INT, this.javaId); // entity id
        setEntityData.write(VersionedTypes.V26_4.entityDataList, entityData); // entity data
        setEntityData.send(BedrockProtocol.class);
    }

    @Override
    public void remove() {
        super.remove();

        final PacketWrapper setPlayerTeam = PacketWrapper.create(ClientboundPackets26_4.SET_PLAYER_TEAM, this.user);
        setPlayerTeam.write(Types.STRING, "vb_" + this.javaId); // team name
        setPlayerTeam.write(Types.BYTE, (byte) PlayerTeamMethod.REMOVE.ordinal()); // mode
        setPlayerTeam.send(BedrockProtocol.class);
    }

    @Override
    public float eyeOffset() {
        // Sleeping corrections use the Bedrock anchor (29/32) above the Java bed surface (9/16).
        return this.sleepingPosition != null ? 0.34375F : STANDING_EYE_OFFSET;
    }

    /**
     * The seat that the exit search starts from: the one this rider holds, as both a requested dismount and a server unlink
     * search while the rider is still listed. A player that joined a mob rider sits first in the native order, so on a boat
     * with a villager in front native 1.26.60.5 exits one block from the 0.2 seat. A rider not listed counts as the last one.
     */
    protected Position3f dismountSeat(final Entity vehicle) {
        final List<Long> riders = vehicle.passengers();
        final int index = riders.indexOf(this.uniqueId());
        return VehicleDismount.seat(Key.namespaced(vehicle.type()), vehicle.position(), vehicle.rotation().y(),
                index < 0 ? riders.size() : index, index < 0 ? riders.size() + 1 : riders.size());
    }

    /** Find the exit before removing the rider from the vehicle (see {@link VehicleDismount}). */
    public Position3f dismountExit(final Entity vehicle, final Position3f motion) {
        final ChunkTracker chunkTracker = this.user.get(ChunkTracker.class);
        final BlockStateRewriter blockStateRewriter = this.user.get(BlockStateRewriter.class);
        if (chunkTracker == null || blockStateRewriter == null) {
            return null;
        }
        final BoundingBoxDimensions dimensions = this.boundingBoxDimensions();
        final Position3f seat = this.dismountSeat(vehicle);
        // A remote rider tests the destination column, even when the seat overlaps the next column.
        final Position3f origin = this instanceof ClientPlayerEntity ? seat
                : new Position3f((float) Math.floor(seat.x()) + 0.5F, seat.y(), (float) Math.floor(seat.z()) + 0.5F);
        final Position3f exit = VehicleDismount.exit(origin, motion, dimensions.width().orElse(PLAYER_WIDTH), dimensions.height().orElse(PLAYER_HEIGHT), (x, y, z) -> {
            final int bedrockState = chunkTracker.getBlockState(new BlockPosition(x, y, z));
            final NativeBlockGeometry geometry = blockStateRewriter.blockGeometry(bedrockState);
            if (geometry == null) {
                return BedrockProtocol.MAPPINGS.getJavaCollisionBoxes(blockStateRewriter.javaId(bedrockState));
            }
            if (geometry.collisionBoxes().isEmpty()) {
                return null;
            }
            final var offset = geometry.randomOffset().at(x, y, z);
            final float[] boxes = new float[geometry.collisionBoxes().size() * 6];
            for (int i = 0; i < geometry.collisionBoxes().size(); i++) {
                final var box = geometry.collisionBoxes().get(i);
                boxes[i * 6] = (float) (box.minX() + Math.floor(offset.x()));
                boxes[i * 6 + 1] = (float) (box.minY() + Math.floor(offset.y()));
                boxes[i * 6 + 2] = (float) (box.minZ() + Math.floor(offset.z()));
                boxes[i * 6 + 3] = (float) (box.maxX() + Math.floor(offset.x()));
                boxes[i * 6 + 4] = (float) (box.maxY() + Math.floor(offset.y()));
                boxes[i * 6 + 5] = (float) (box.maxZ() + Math.floor(offset.z()));
            }
            return boxes;
        });
        if (exit == null) {
            return VehicleDismount.fallback(Key.namespaced(vehicle.type()), seat);
        }
        // Keep the seat's fractional coordinates when applying the chosen offset.
        return origin == seat ? exit : new Position3f(seat.x() + (exit.x() - origin.x()), exit.y(), seat.z() + (exit.z() - origin.z()));
    }

    public PlayerAbilities abilities() {
        return this.abilities;
    }

    public void setAbilities(final PlayerAbilities abilities) {
        this.abilities = abilities;
    }

    @Override
    protected boolean translateEntityData(final ActorDataIds id, final EntityData entityData, final List<EntityData> javaEntityData) {
        final boolean translated = super.translateEntityData(id, entityData, javaEntityData);
        if (id == ActorDataIds.NAME) {
            this.updateNameTag();
        }
        return translated;
    }

    @Override
    protected void finishEntityDataUpdate(final List<EntityData> javaEntityData) {
        final var flags = this.entityFlags();
        final boolean crawling = flags.contains(ActorFlags.CRAWLING);
        final boolean nativeFlagsKnown = this.entityData.containsKey(ActorDataIds.RESERVED_0)
                || this.entityData.containsKey(ActorDataIds.RESERVED_092);
        // Position and flags can arrive in either order. The zero position is valid while asleep.
        final boolean sleeping = flags.contains(ActorFlags.SLEEPING);
        final EntityData bed = this.entityData.get(ActorDataIds.BED_POSITION);
        final BlockPosition position = sleeping && bed != null && bed.value() instanceof BlockPosition pos ? pos : null;
        final boolean bedChanged = !Objects.equals(position, this.sleepingPosition);
        if (bedChanged) {
            javaEntityData.add(new EntityData(this.getJavaEntityDataIndex(EntityDataFields.SLEEPING_POS),
                    VersionedTypes.V26_4.entityDataTypes().optionalBlockPositionType, position));
            this.sleepingPosition = position;
        }
        if (!(this instanceof ClientPlayerEntity) && nativeFlagsKnown || crawling || this.crawling || bedChanged) {
            // Remote avatars do not derive their pose from Java's shared flags. Local players also need
            // an explicit pose at bed transitions and while crawling without the swimming flag.
            final int pose = sleeping ? 2 : crawling || flags.contains(ActorFlags.SWIMMING) ? 3
                    : flags.contains(ActorFlags.GLIDING) ? 1
                    : flags.contains(ActorFlags.SNEAKING) ? 5 : 0;
            final int index = this.getJavaEntityDataIndex(EntityDataFields.POSE);
            javaEntityData.removeIf(data -> data.id() == index);
            javaEntityData.add(new EntityData(index, VersionedTypes.V26_4.entityDataTypes().poseType, pose));
        }
        this.crawling = crawling;
    }

    @Override
    protected boolean translateAttribute(final EntityAttribute attribute, final PacketWrapper javaAttributes, final AtomicInteger attributeCount, final List<EntityData> javaEntityData) {
        return switch (attribute.name()) {
            case "minecraft:absorption" -> {
                javaEntityData.add(new EntityData(this.getJavaEntityDataIndex(EntityDataFields.PLAYER_ABSORPTION), VersionedTypes.V26_4.entityDataTypes.floatType, attribute.computeClampedValue()));
                javaAttributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.MAX_ABSORPTION)); // attribute id
                javaAttributes.write(Types.DOUBLE, (double) attribute.maxValue()); // base value
                javaAttributes.write(Types.VAR_INT, 0); // modifier count
                attributeCount.incrementAndGet();
                yield true;
            }
            // Ordinary players retain this attribute but their ground jump does not use horse power.
            case "minecraft:horse.jump_strength" -> true;
            case "minecraft:luck" -> {
                javaAttributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.LUCK)); // attribute id
                javaAttributes.write(Types.DOUBLE, (double) attribute.computeClampedValue()); // base value
                javaAttributes.write(Types.VAR_INT, 0); // modifier count
                attributeCount.incrementAndGet();
                yield true;
            }
            case "minecraft:player.hunger", "minecraft:player.saturation", "minecraft:player.experience", "minecraft:player.level", "minecraft:player.exhaustion" -> true; // Ignore for non client player entities
            default -> super.translateAttribute(attribute, javaAttributes, attributeCount, javaEntityData);
        };
    }

}
