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

import net.raphimc.viabedrock.api.model.FlightMovementContextCodec;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.GlobalBlockPosition;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.Pair;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.util.EnumUtil;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ActorSwingPacketFactory;
import net.raphimc.viabedrock.protocol.data.generated.java.Attributes;
import net.raphimc.viabedrock.protocol.PlayerActionPacketFactory;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.*;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.InteractionHand;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.EntityLink;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.PassengerOfBlocks;
import net.raphimc.viabedrock.api.model.HoveredActor;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.api.model.PlayerMiningInput;
import net.pistonmaster.stackanvil.movement.FlightMovementContext;
import net.raphimc.viabedrock.api.model.LastDeathLocation;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.packet.WorldEffectPackets;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;
import net.raphimc.viabedrock.protocol.storage.BlockUseStorage;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.BreakingTracker;
import net.raphimc.viabedrock.protocol.storage.CommandsStorage;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerInputStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerListStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerModeStorage;
import net.raphimc.viabedrock.protocol.storage.VehiclePredictionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.*;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public class ClientPlayerEntity extends PlayerEntity {

    private static final float SPRINT_SPEED_BOOST = 0.3F;
    private static final EntityAttribute.Modifier SPRINT_MODIFIER = new EntityAttribute.Modifier(
            "d208fc00-42aa-4aad-9276-d5446530de43", "Sprinting speed boost", SPRINT_SPEED_BOOST,
            AttributeModifierOperation.OPERATION_MULTIPLY_TOTAL, AttributeOperands.OPERAND_CURRENT, false);

    private final AtomicInteger teleportId = new AtomicInteger(1);
    private final GameSessionStorage gameSession;

    // Initial spawn and respawning
    private boolean initiallySpawned;
    private volatile boolean waitingForTickingAreas;
    private LastDeathLocation lastDeathLocation = LastDeathLocation.NONE;
    private DimensionChangeInfo dimensionChangeInfo;
    private boolean dimensionScreenStarted;
    private boolean pendingDimensionAck;
    private DimensionChangeInfo loadingDimension;
    private boolean respawnDimensionAck;
    private boolean terrainReadyDuringRespawn;
    private ScheduledFuture<?> pendingRespawn;
    private volatile String currentStructureFeature = "";
    private Integer lastHurtByActorType;
    private boolean showingCredits;
    private BlockPosition sleepingUseResult;
    private boolean reportedSleeping;
    private boolean wakeRequested;
    private Position3f sleepingInputPosition;
    private boolean sleepStartPending;
    private boolean wasInsideUnloadedChunk;
    private int respawnTeleportId;

    // Position syncing
    private int pendingTeleportId;
    private int authoritativeTeleportId;
    private boolean waitingForPositionSync;
    private boolean serverSideTeleportConfirmed;

    // Server Authoritative Movement
    private Position3f prevPosition;
    private boolean prevOnGround;
    private final Set<PlayerAuthInputData> authInputData = EnumSet.noneOf(PlayerAuthInputData.class);
    private final List<AuthInputBlockAction> authInputBlockActions = new ArrayList<>();
    private final FoodUseFeed foodUseFeed = new FoodUseFeed();
    private final List<AuthInputBlockAction> nextAuthInputBlockActions = new ArrayList<>();
    private ItemStackRequestInfo authInputItemStackRequest;
    private BedrockInventoryTransaction authInputItemInteraction;
    private final Deque<BedrockInventoryTransaction> pendingFlightItemUses = new ArrayDeque<>();
    private Set<InputFlag> inputFlags = EnumSet.noneOf(InputFlag.class);
    private Set<InputFlag> prevInputFlags = EnumSet.noneOf(InputFlag.class);
    private boolean horizontalCollision;
    private boolean sneaking;
    private boolean bedrockSneaking;
    private InteractionHand shieldBlockingHand;
    private InteractionHand itemUseHand = InteractionHand.MAIN_HAND;
    private boolean firedChargedItem;
    private boolean sprinting;
    private boolean reportedSprinting;
    private boolean gliding;

    // Riding
    private BlockSeatView blockSeatView;
    private boolean requestedDismount = false;
    private boolean dismountSneakHeld;
    private Position3f requestedDismountExit;
    private Position3f pendingUnlinkExit;
    private NativeVehicleLerp vehicleLerp;
    private boolean groundedAtBoarding;
    private boolean boarding;
    private InputYaw previousInputYaw;
    private long predictedVehicleRuntimeId = -1;
    private Position3f previousVehiclePosition;
    private Position3f lastVehicleDelta = Position3f.ZERO;

    // Misc data
    private GameType gameType;
    private GameMode javaGameMode;
    private boolean cancelNextSwingPacket;
    private HandSlot swingingHand;
    private int swingTicks;
    private boolean flightLegacyFriction;
    private BlockBreakingInfo blockBreakingInfo;
    private BlockBreakingInfo blockBreakingAfterClose;
    private BlockBreakingInfo completedBlockBreaking;
    private boolean nativeMiningInput;
    private int miningProgress = -1;
    private BlockPosition continuingMiningTarget;
    private boolean nextInstantBreak;
    private boolean holdingFrame;
    private EntityTracker.ItemFrame attackedFrame;
    private int attackedFrameId;
    private int frameTicks;
    private long frameProgress;
    private boolean closingCompletedBlockBreak;
    private long hoveredActorRuntimeId;
    private Position3f hoveredActorPosition;
    private Entity pendingHoverRefresh;

    public ClientPlayerEntity(final UserConnection user, final long runtimeId, final UUID javaUuid, final PlayerAbilities abilities) {
        super(user, runtimeId, 1, javaUuid, abilities);
        this.attributes.put("minecraft:movement", new EntityAttribute("minecraft:movement", 0.7F, 0F, Float.MAX_VALUE));
        this.attributes.put("minecraft:player.hunger", new EntityAttribute("minecraft:player.hunger", 20F, 0F, 20F));
        this.attributes.put("minecraft:player.saturation", new EntityAttribute("minecraft:player.saturation", 5F, 0F, 20F));
        this.attributes.put("minecraft:player.experience", new EntityAttribute("minecraft:player.experience", 0F, 0F, 1F));
        this.attributes.put("minecraft:player.level", new EntityAttribute("minecraft:player.level", 0F, 0F, 24791F));

        this.gameSession = user.get(GameSessionStorage.class);
    }

    public void sendStepHeight() {
        // Native 1.26.51 player initialization sets MaxAutoStepComponent to 9/16.
        // This is client simulation state, not a Bedrock network attribute.
        final PacketWrapper attributes = PacketWrapper.create(ClientboundPackets26_4.UPDATE_ATTRIBUTES, this.user);
        attributes.write(Types.VAR_INT, this.javaId); // entity id
        attributes.write(Types.VAR_INT, 1); // attribute count
        attributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.STEP_HEIGHT)); // attribute id
        attributes.write(Types.DOUBLE, 0.5625D); // base value
        attributes.write(Types.VAR_INT, 0); // modifier count
        attributes.send(BedrockProtocol.class);
    }

    /** Java does not derive these attributes from translated Bedrock abilities. */
    public void sendInteractionRanges() {
        final PacketWrapper attributes = PacketWrapper.create(ClientboundPackets26_4.UPDATE_ATTRIBUTES, this.user);
        attributes.write(Types.VAR_INT, this.javaId); // entity id
        attributes.write(Types.VAR_INT, 2); // attribute count
        attributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.BLOCK_INTERACTION_RANGE));
        attributes.write(Types.DOUBLE, (double) 5.7F);
        attributes.write(Types.VAR_INT, 0); // modifier count
        attributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.ENTITY_INTERACTION_RANGE));
        attributes.write(Types.DOUBLE, GameTypeRewriter.isCreativeMode(this.gameType, this.gameSession.getLevelGameType()) ? (double) 5.7F : 3D);
        attributes.write(Types.VAR_INT, 0); // modifier count
        attributes.send(BedrockProtocol.class);
    }

    public boolean correctGroundedFlight() {
        if (this.initiallySpawned && this.dimensionChangeInfo == null && !this.isDead()
                && this.abilities.stopGroundedFlight(this.onGround, this.gameType, this.gameSession.getLevelGameType())) {
            // The native landing correction uses RequestAbility, independently of manual auth-input toggles.
            final PacketWrapper request = PacketWrapper.create(ServerboundBedrockPackets.REQUEST_ABILITY, this.user);
            request.write(BedrockTypes.VAR_INT, AbilitiesIndex.Flying.getValue());
            request.write(Types.BYTE, (byte) RequestAbilityPacketPayload_Type.Bool.getValue());
            request.write(Types.BOOLEAN, false);
            request.write(Types.FLOAT, 0F);
            request.sendToServer(BedrockProtocol.class);
            this.setAbilities(this.abilities);
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        this.correctGroundedFlight();
        if (this.swingingHand != null && ++this.swingTicks >= this.swingDuration()) {
            this.swingingHand = null;
        }

        this.prevPosition = this.position;
        this.prevOnGround = this.onGround;
        this.prevInputFlags = this.inputFlags;
    }

    /**
     * Native 1.26.60.5 sends the stop-riding interact on the tick of the sneak press, before that tick's input, which
     * already reports the exit as the player's own position. The press never becomes sneak input: native sent no sneak
     * or raw sneak flags until the key was released. Paired horse trials on BDS 1.26.66.1 rejected add-on exits that
     * reported a sneaking rider for a few ticks first.
     *
     * @param rawSneaking whether the sneak key is physically held
     * @return whether this tick's sneak input belongs to a dismount press
     */
    public boolean dismountOnSneakPress(final boolean rawSneaking) {
        if (this.mountRuntimeId != -1 && this.inputFlags.contains(InputFlag.SHIFT) && !this.requestedDismount && !this.dismountSneakHeld
                && this.user.get(PlayerInputStorage.class).permissions().allows(PlayerInputPermissions.Control.DISMOUNT)) {
            final EntityTracker entityTracker = this.user.get(EntityTracker.class);
            final Entity vehicle = entityTracker == null ? null : entityTracker.getEntityByRid(this.mountRuntimeId);
            this.requestDismount(vehicle == null ? null : this.dismountExit(vehicle));
            this.dismountSneakHeld = true;
        }
        final boolean held = this.dismountSneakHeld;
        if (held && !rawSneaking && !this.inputFlags.contains(InputFlag.SHIFT)) {
            this.dismountSneakHeld = false;
        }
        return held;
    }

    /** Send the mounted press first, then leave in time for the next input to jump on foot. */
    public boolean handleHorseJumpExit(final Entity predictedVehicle, final Runnable sendMountedInput) {
        if (!(predictedVehicle instanceof AbstractHorseEntity horse) || horse.runtimeId() != this.mountRuntimeId
                || this.requestedDismount || horse.attributes().containsKey("minecraft:horse.jump_strength")
                || !this.user.get(PlayerInputStorage.class).permissions().allows(PlayerInputPermissions.Control.JUMP)) {
            return false;
        }
        final Position3f exit = this.dismountExit(horse);
        sendMountedInput.run();
        this.requestDismount(exit);
        if (exit != null) {
            this.user.get(EntityTracker.class).applyEntityLink(new EntityLink(horse.uniqueId(), this.uniqueId(), ActorLinkType.None, false, false, 0F));
        }
        return true;
    }

    /** Whether the player asked to leave its vehicle and now reports the exit spot until the server unlinks it. */
    public boolean isLeavingVehicle() {
        return this.mountRuntimeId != -1 && this.requestedDismount && this.requestedDismountExit != null;
    }

    public void sendPlayerPositionPacketToClient(final Set<Relative> relatives) {
        final PacketWrapper playerPosition = PacketWrapper.create(ClientboundPackets26_4.PLAYER_POSITION, this.user);
        this.writePlayerPositionPacketToClient(playerPosition, relatives, true);
        playerPosition.send(BedrockProtocol.class);
    }

    public void writePlayerPositionPacketToClient(final PacketWrapper wrapper, final Set<Relative> relatives, final boolean fakeTeleport) {
        this.writePlayerPositionPacketToClient(wrapper, relatives, fakeTeleport, Position3f.ZERO);
    }

    public void writePlayerPositionPacketToClient(final PacketWrapper wrapper, final Set<Relative> relatives,
                                                  final boolean fakeTeleport, final Position3f velocity) {
        this.writePlayerPositionPacketToClient(wrapper, relatives, fakeTeleport, velocity, this.position);
    }

    public void writePlayerPositionPacketToClient(final PacketWrapper wrapper, final Set<Relative> relatives,
                                                  final boolean fakeTeleport, final Position3f velocity, final Position3f position) {
        this.serverSideTeleportConfirmed = false;
        this.pendingTeleportId = this.teleportId.getAndIncrement() * (fakeTeleport ? -1 : 1);
        if (!fakeTeleport) {
            this.authoritativeTeleportId = this.pendingTeleportId;
        }

        wrapper.write(Types.VAR_INT, this.pendingTeleportId); // teleport id
        wrapper.write(Types.DOUBLE, relatives.contains(Relative.X) ? 0D : (double) position.x()); // x
        wrapper.write(Types.DOUBLE, relatives.contains(Relative.Y) ? 0D : (double) (position.y() - this.movementEyeOffset())); // y
        wrapper.write(Types.DOUBLE, relatives.contains(Relative.Z) ? 0D : (double) position.z()); // z
        wrapper.write(Types.DOUBLE, (double) velocity.x()); // velocity x
        wrapper.write(Types.DOUBLE, (double) velocity.y()); // velocity y
        wrapper.write(Types.DOUBLE, (double) velocity.z()); // velocity z
        wrapper.write(Types.FLOAT, relatives.contains(Relative.Y_ROT) ? 0F : this.rotation.y()); // yaw
        wrapper.write(Types.FLOAT, relatives.contains(Relative.X_ROT) ? 0F : this.rotation.x()); // pitch
        wrapper.write(Types.INT, EnumUtil.getIntBitmaskFromEnumSet(relatives, Relative::ordinal)); // flags
    }

    public float movementEyeOffset() {
        // WakeUp can precede a teleport while the old bed position is still in metadata.
        return this.inBed() ? this.eyeOffset() : STANDING_EYE_OFFSET;
    }

    @Override
    public Position3f javaPosition() {
        // Match completed predictions against the same origin used to encode the movement.
        // A retained bed frame still uses the sleeping origin until the first exit position.
        return this.position.equals(this.sleepingInputPosition) ? super.javaPosition()
                : this.position.subtract(0F, this.movementEyeOffset(), 0F);
    }

    private Position3f movementPosition(final float x, final float y, final float z) {
        // A completed frame can still describe the bed while the wake teleport is in transit.
        final float offset = this.eyeOffset();
        if (!this.inBed() && offset != STANDING_EYE_OFFSET && this.position.x() == x && this.position.z() == z
                && this.position.y() == y + offset) {
            return this.position;
        }
        return new Position3f(x, y + this.movementEyeOffset(), z);
    }

    public Position3f playerInputDelta(final Position3f previous) {
        if (this.inBed()) {
            this.sleepingInputPosition = this.position;
        }
        if (this.sleepingInputPosition != null) {
            // A final bed frame can arrive after WakeUp. Moving to the exit is not a stride.
            if (!this.position.equals(this.sleepingInputPosition)) {
                this.sleepingInputPosition = null;
            }
            return Position3f.ZERO;
        }
        return this.position.subtract(previous);
    }

    public boolean hasSleepingInput() {
        return this.sleepingInputPosition != null;
    }

    public boolean inBed() {
        return this.sleepStartPending || this.reportedSleeping && !this.wakeRequested;
    }

    // A request from the Leave Bed button is separate from the server-confirmed transition.
    public boolean requestWake() {
        if (!this.inBed()) {
            return false;
        }
        this.flushSleepStart();
        this.wakeRequested = true;
        this.sendWakeAction();
        return true;
    }

    private void sendWakeAction() {
        this.sendPlayerActionPacketToServer(PlayerActionType.StopSleeping);
        this.refreshCameraAimAssist();
    }

    public void reportSleeping(final boolean sleeping) {
        if (sleeping) {
            this.sleepStartPending = !this.reportedSleeping;
        } else if (this.sleepStartPending || this.reportedSleeping) {
            if (this.sleepStartPending) {
                this.flushSleepStart();
            }
            this.wakeRequested = false;
            this.reportedSleeping = false;
            this.sendWakeAction();
        }
    }

    private void releaseBedUse() {
        if (this.sleepingUseResult != null) {
            this.sendPlayerActionPacketToServer(PlayerActionType.StopItemUseOn, this.sleepingUseResult, 0);
            this.sleepingUseResult = null;
        }
    }

    public void flushSleepStart() {
        // A confirmed or locally requested wake releases the hold with the next input frame.
        if (!this.reportedSleeping || this.wakeRequested) {
            this.releaseBedUse();
        }
        if (!this.sleepStartPending) {
            return;
        }
        // Process a quick release before entry. Only a hold that survives this input frame lasts until wake.
        this.sleepStartPending = false;
        this.reportedSleeping = true;
        this.sendPlayerActionPacketToServer(PlayerActionType.StartSleeping);
        final BlockUseStorage use = this.user().get(BlockUseStorage.class);
        this.sleepingUseResult = use != null ? use.release() : null;
    }

    public void sendPlayerActionPacketToServer(final PlayerActionType action) {
        this.sendPlayerActionPacketToServer(action, 0);
    }

    public void sendPlayerActionPacketToServer(final PlayerActionType action, final int direction) {
        this.sendPlayerActionPacketToServer(action, new BlockPosition(0, 0, 0), direction);
    }

    public void sendPlayerActionPacketToServer(final PlayerActionType action, final BlockPosition blockPosition, final int direction) {
        final PacketWrapper playerAction = PacketWrapper.create(ServerboundBedrockPackets.PLAYER_ACTION, this.user);
        playerAction.write(BedrockTypes.UNSIGNED_VAR_LONG, this.runtimeId); // entity runtime id
        playerAction.write(BedrockTypes.VAR_INT, action.getValue()); // action
        playerAction.write(BedrockTypes.BLOCK_POSITION, blockPosition); // block position
        playerAction.write(BedrockTypes.BLOCK_POSITION, new BlockPosition(0, 0, 0)); // result position
        playerAction.write(BedrockTypes.VAR_INT, direction); // facing
        playerAction.sendToServer(BedrockProtocol.class);
    }

    public int baseSwingDuration(final HandSlot hand) {
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final var held = hand == HandSlot.Offhand ? inventory.getOffhandContainer().getItem(0)
                : inventory.getInventoryContainer().getSelectedHotbarItem();
        return this.user.get(ItemRewriter.class).swingDuration(held);
    }

    private int swingDuration() {
        final int base = this.baseSwingDuration(this.swingingHand);
        final int speed = Math.max(this.effectLevel("minecraft:haste"), this.effectLevel("minecraft:conduit_power"));
        return speed > 0 ? base - speed : base + 2 * this.effectLevel("minecraft:mining_fatigue");
    }

    private int effectLevel(final String identifier) {
        final var effect = this.effects.get(identifier);
        return effect == null ? 0 : effect.amplifier() + 1;
    }

    /** The previous hand sets the restart threshold, even if the new swing switches hands. */
    public boolean startSwing(final HandSlot hand) {
        if (this.swingingHand != null && this.swingTicks >= 0 && this.swingTicks < this.swingDuration() / 2) {
            return false;
        }
        this.swingingHand = hand;
        this.swingTicks = -1;
        return true;
    }

    public void sendSwingPacketToServer() {
        this.startSwing(HandSlot.Mainhand);
        ActorSwingPacketFactory.sendSwing(this.user, this.runtimeId, ActorSwingSource.Attack, HandSlot.Mainhand);
    }

    /** Apply a matching completed frame through the same admission gates as Java movement. */
    public boolean updatePredictionPosition(final Position3f javaPosition) {
        final Position3f newPosition = this.movementPosition(javaPosition.x(), javaPosition.y(), javaPosition.z());
        if (!this.preMove(newPosition, null, this.onGround, false)) {
            return false;
        }
        // The movement packet may already have applied this completed frame.
        if (!newPosition.equals(this.position)) {
            this.applyLocalMovement(newPosition, this.onGround);
        }
        return true;
    }

    private void applyLocalMovement(final Position3f next, final boolean grounded) {
        final boolean falling = this.mountRuntimeId == -1 && !this.abilities.getBooleanValue(AbilitiesIndex.Flying)
                && !this.effects.containsKey("minecraft:slow_falling");
        if (!grounded || !falling) {
            this.trackFall(next, !falling);
        }
        if (next != null) {
            this.position = next;
        }
        if (grounded) {
            // The local landing uses the accumulated airborne distance and the new contact position.
            if (!this.onGround && this.fallDistance() > 3F) {
                WorldEffectPackets.sendLandingDust(this);
            }
            this.trackFall(null, true);
        }
    }

    public void updatePlayerPosition(final short flags) {
        final boolean newOnGround = (flags & MovePlayerFlag.ON_GROUND.getBit()) != 0;

        if (!this.preMove(null, null, newOnGround)) {
            return;
        }
        this.applyLocalMovement(null, newOnGround);

        this.onGround = newOnGround;
        this.horizontalCollision = (flags & MovePlayerFlag.HORIZONTAL_COLLISION.getBit()) != 0;
    }

    public void updatePlayerPosition(final double x, final double y, final double z, final short flags) {
        final Position3f newPosition = this.movementPosition((float) x, (float) y, (float) z);
        final boolean newOnGround = (flags & MovePlayerFlag.ON_GROUND.getBit()) != 0;

        if (!this.preMove(newPosition, null, newOnGround)) {
            return;
        }

        this.applyLocalMovement(newPosition, newOnGround);
        this.onGround = newOnGround;
        this.horizontalCollision = (flags & MovePlayerFlag.HORIZONTAL_COLLISION.getBit()) != 0;
    }

    public void updatePlayerPosition(final double x, final double y, final double z, final float yaw, final float pitch, final short flags) {
        final Position3f newPosition = this.movementPosition((float) x, (float) y, (float) z);
        final Position3f newRotation = new Position3f(pitch, yaw, yaw);
        final boolean newOnGround = (flags & MovePlayerFlag.ON_GROUND.getBit()) != 0;

        if (!this.preMove(newPosition, newRotation, newOnGround)) {
            return;
        }

        this.applyLocalMovement(newPosition, newOnGround);
        this.rotation = newRotation;
        this.onGround = newOnGround;
        this.horizontalCollision = (flags & MovePlayerFlag.HORIZONTAL_COLLISION.getBit()) != 0;
    }

    public void updatePlayerPosition(final float yaw, final float pitch, final short flags) {
        final Position3f newRotation = new Position3f(pitch, yaw, yaw);
        final boolean newOnGround = (flags & MovePlayerFlag.ON_GROUND.getBit()) != 0;

        if (!this.preMove(null, newRotation, newOnGround)) {
            return;
        }
        this.applyLocalMovement(null, newOnGround);

        this.rotation = newRotation;
        this.onGround = newOnGround;
        this.horizontalCollision = (flags & MovePlayerFlag.HORIZONTAL_COLLISION.getBit()) != 0;
    }

    /** Completed mount physics cannot release the player's existing position synchronization wait. */
    public boolean canReportVehiclePrediction() {
        return !this.waitingForPositionSync && !this.wasInsideUnloadedChunk;
    }

    public void confirmTeleport(final int teleportId) {
        if (teleportId == 0) {
            return;
        }
        if (this.respawnTeleportId == teleportId) {
            this.respawnTeleportId = 0;
        }
        if (this.pendingTeleportId == teleportId) {
            this.pendingTeleportId = 0;
            this.waitingForPositionSync = false;
            if (teleportId > 0) {
                this.serverSideTeleportConfirmed = true;
            }
        }
        if (teleportId > 0 && this.authoritativeTeleportId == teleportId) {
            this.authoritativeTeleportId = 0;
            if (!this.initiallySpawned) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received teleport confirm for teleport id " + teleportId + " but player is not spawned yet");
            }
            this.authInputData.add(PlayerAuthInputData.HandledTeleport);
        }
    }

    public Position3f prevPosition() {
        return this.prevPosition;
    }

    public boolean prevOnGround() {
        return this.prevOnGround;
    }

    public Set<PlayerAuthInputData> authInputData() {
        return this.authInputData;
    }

    public void addAuthInputData(final PlayerAuthInputData data) {
        this.authInputData.add(data);
    }

    public void addAuthInputData(final PlayerAuthInputData... data) {
        this.authInputData.addAll(Arrays.asList(data));
    }

    /** Keeps only the input that a tick without PlayerAuthInput still owes the next sent tick. */
    public void discardUnsentAuthInput() {
        // A transition describes the tick that produced it. The first input after respawn must not
        // replay death-time pairs such as StartSprinting and StopSprinting. The teleport
        // acknowledgement and queued block actions still need delivery.
        this.authInputData.retainAll(EnumSet.of(PlayerAuthInputData.HandledTeleport, PlayerAuthInputData.PerformBlockActions));
    }

    public List<AuthInputBlockAction> authInputBlockActions() {
        return this.authInputBlockActions;
    }

    public void addAuthInputBlockAction(final AuthInputBlockAction blockAction) {
        this.authInputData.add(PlayerAuthInputData.PerformBlockActions);
        this.authInputBlockActions.add(blockAction);
    }

    public void addNextAuthInputBlockAction(final AuthInputBlockAction blockAction) {
        this.nextAuthInputBlockActions.add(blockAction);
    }

    public boolean hasNativeMiningInput() {
        final ChannelStorage channels = this.user.get(ChannelStorage.class);
        return this.nativeMiningInput && this.javaGameMode == GameMode.SURVIVAL && this.gameSession != null
                && this.gameSession.isBlockBreakingServerAuthoritative() && channels != null
                && channels.hasChannel(PlayerInputPermissions.CHANNEL);
    }

    public void retainCompletedBlockBreaking(final BlockBreakingInfo completed) {
        this.completedBlockBreaking = completed;
    }

    public boolean continueBlockBreaking(final BlockBreakingInfo next) {
        if (!this.hasNativeMiningInput()) {
            return false;
        }
        if (this.completedBlockBreaking == null) {
            // Java aborts the old block immediately before starting the new one on a held retarget.
            if (this.continuingMiningTarget == null || this.continuingMiningTarget.equals(next.position())
                    || this.authInputBlockActions.isEmpty()) {
                return false;
            }
            final AuthInputBlockAction previous = this.authInputBlockActions.getLast();
            if (previous.action() != PlayerActionType.AbortDestroyBlock || !this.continuingMiningTarget.equals(previous.position())) {
                return false;
            }
            this.authInputBlockActions.removeLast();
        }
        this.continuingMiningTarget = null;
        this.completedBlockBreaking = null;
        this.setBlockBreakingInfo(next);
        this.addAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.ContinueDestroyBlock,
                next.position(), next.direction().ordinal()));
        return true;
    }

    public void attackFrame(final int javaId, final EntityTracker.ItemFrame frame) {
        this.addAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.StartDestroyBlock, frame.position(), frame.facing()));
        this.attackedFrame = frame;
        this.attackedFrameId = javaId;
        this.frameTicks = 0;
        this.frameProgress = 0;
    }

    /** A frame is a Java entity. Only a held attack on the same empty frame can continue its Bedrock block break. */
    public void advanceFrameAttack() {
        final boolean held = this.holdingFrame;
        this.holdingFrame = false;
        final EntityTracker.ItemFrame frame = this.attackedFrame;
        if (frame == null) {
            return;
        }
        final var position = frame.position();
        final var data = this.user.get(ChunkTracker.class).getBlockEntity(position);
        if (!held || !this.hasNativeMiningInput() || this.user.get(EntityTracker.class).getItemFrameByJid(this.attackedFrameId) != frame
                || data == null || data.tag().contains("Item")) {
            final var abort = new AuthInputBlockAction(PlayerActionType.AbortDestroyBlock, position, frame.facing());
            if (this.frameTicks == 0) {
                this.addNextAuthInputBlockAction(abort);
            } else {
                this.addAuthInputBlockAction(abort);
            }
            this.attackedFrame = null;
            return;
        }
        if (++this.frameTicks == 1) {
            return;
        }
        this.addAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.ContinueDestroyBlock, position, frame.facing()));
        // The first cracking event arrives after Start. Include the ticks already held while waiting for it.
        final long rate = this.user.get(BreakingTracker.class).progressPerTick(position);
        this.frameProgress += rate * (this.frameProgress == 0 ? this.frameTicks : 1);
        if (this.frameProgress >= 65535) {
            this.addAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.PredictDestroyBlock, position, frame.facing()));
            this.addNextAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.AbortDestroyBlock, position, frame.facing()));
            this.attackedFrame = null;
        }
    }

    public void applyMiningInput(final PlayerMiningInput input) {
        this.nativeMiningInput = true;
        // Java also sends stopDestroyBlock for an entity hit. Preserve the frame signal until this tick ends.
        this.holdingFrame |= input.holdingFrame();
        this.nextInstantBreak = input.instantBreak() && this.hasNativeMiningInput();
        if (!input.continuing() || !this.hasNativeMiningInput()) {
            this.continuingMiningTarget = null;
            this.cancelCompletedBlockBreaking();
        } else if (this.blockBreakingInfo != null) {
            this.continuingMiningTarget = this.blockBreakingInfo.position();
        }
    }

    public void applyMiningProgress(final PlayerMiningInput.Progress progress) {
        this.miningProgress = this.hasNativeMiningInput() && this.blockBreakingInfo != null
                && this.blockBreakingInfo.position().equals(progress.position()) ? progress.percent() : -1;
    }

    public void abortBlockBreaking(final BlockPosition position, final int fallback) {
        // PlayerBlockActionData overloads Facing with the whole percentage on AbortDestroyBlock.
        final int value = this.miningProgress >= 0 && this.hasNativeMiningInput() && this.blockBreakingInfo != null
                && this.blockBreakingInfo.position().equals(position) ? this.miningProgress : fallback;
        this.setBlockBreakingInfo(null);
        this.addAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.AbortDestroyBlock, position, value));
    }

    public void disableNativeMiningInput() {
        this.miningProgress = -1;
        this.nativeMiningInput = false;
        this.continuingMiningTarget = null;
        this.holdingFrame = false;
        this.nextInstantBreak = false;
        this.cancelCompletedBlockBreaking();
    }

    public void cancelCompletedBlockBreaking() {
        if (this.completedBlockBreaking == null) {
            return;
        }
        final BlockBreakingInfo completed = this.completedBlockBreaking;
        this.completedBlockBreaking = null;
        this.addAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.AbortDestroyBlock,
                completed.position(), 0));
        // A fresh Start arriving in this input must follow the completed gesture's Abort.
        this.closingCompletedBlockBreak = true;
    }

    public void discardCompletedBlockBreaking() {
        this.completedBlockBreaking = null;
    }

    public boolean isClosingCompletedBlockBreak() {
        return this.closingCompletedBlockBreak || this.nextAuthInputBlockActions.stream()
                .anyMatch(action -> action.action() == PlayerActionType.AbortDestroyBlock);
    }

    public void startBlockBreakingAfterClose(final BlockBreakingInfo breaking) {
        this.blockBreakingInfo = null;
        this.blockBreakingAfterClose = breaking;
    }

    public void updateBlockBreakingAfterClose(final BlockPosition position, final Direction direction) {
        if (this.blockBreakingAfterClose != null && this.blockBreakingAfterClose.position().equals(position)) {
            this.blockBreakingAfterClose = new BlockBreakingInfo(position, direction, this.blockBreakingAfterClose.instantBreak());
        }
    }

    public void completeAuthInputFrame() {
        this.continuingMiningTarget = null;
        this.authInputData.clear();
        this.miningProgress = -1;
        this.authInputBlockActions.clear();
        this.setAuthInputItemInteraction(null);
        this.setAuthInputItemStackRequest(null);
        this.closingCompletedBlockBreak = false;
        for (final AuthInputBlockAction action : this.nextAuthInputBlockActions) {
            this.addAuthInputBlockAction(action);
            this.closingCompletedBlockBreak |= action.action() == PlayerActionType.AbortDestroyBlock;
        }
        this.nextAuthInputBlockActions.clear();
        if (!this.closingCompletedBlockBreak && this.blockBreakingAfterClose != null) {
            this.blockBreakingInfo = this.blockBreakingAfterClose;
            this.blockBreakingAfterClose = null;
            this.addAuthInputBlockAction(new AuthInputBlockAction(PlayerActionType.StartDestroyBlock,
                    this.blockBreakingInfo.position(), this.blockBreakingInfo.direction().ordinal()));
        }
    }

    @Override
    public void setPosition(final Position3f position) {
        this.trackFall(null, true);
        super.setPosition(position);
        this.pendingUnlinkExit = null;
        this.sleepingInputPosition = null;
        this.prevPosition = position;
        final PlayerPredictionStorage predictions = this.user.get(PlayerPredictionStorage.class);
        if (predictions != null) {
            predictions.discardPending();
        }
    }

    @Override
    public void setOnGround(final boolean onGround) {
        super.setOnGround(onGround);
        this.prevOnGround = onGround;
    }

    @Override
    public String name() {
        final PlayerListStorage playerList = this.user.get(PlayerListStorage.class);
        final Pair<Long, String> entry = playerList.getPlayer(this.javaUuid);
        if (entry != null) {
            return entry.value();
        }

        return this.name;
    }

    @Override
    public void setAbilities(final PlayerAbilities abilities) {
        final PacketWrapper playerAbilities = PacketWrapper.create(ClientboundPackets26_4.PLAYER_ABILITIES, this.user);
        this.setAbilities(abilities, playerAbilities);
        playerAbilities.send(BedrockProtocol.class);
    }

    public void setAbilities(final PlayerAbilities abilities, final PacketWrapper javaAbilities) {
        final PlayerAbilities prevAbilities = this.abilities;
        super.setAbilities(abilities);

        if (abilities.commandPermission() != prevAbilities.commandPermission()) {
            final CommandsStorage commandsStorage = this.user.get(CommandsStorage.class);
            if (commandsStorage != null) {
                commandsStorage.updateCommandTree();
            }
        }

        final PlayerPermissionLevel playerPermission = PlayerPermissionLevel.getByValue(abilities.playerPermission());
        if (playerPermission == PlayerPermissionLevel.Operator || (playerPermission == PlayerPermissionLevel.Custom && abilities.getBooleanValue(AbilitiesIndex.OperatorCommands))) {
            PacketFactory.sendJavaEntityEvent(this.user, this, EntityEvent.PERMISSION_LEVEL_OWNERS);
        } else {
            PacketFactory.sendJavaEntityEvent(this.user, this, EntityEvent.PERMISSION_LEVEL_ALL);
        }

        byte flags = 0;
        if (abilities.getBooleanValue(AbilitiesIndex.Invulnerable)) {
            flags |= AbilitiesFlag.INVULNERABLE.getBit();
        }
        if (abilities.getBooleanValue(AbilitiesIndex.Flying)) {
            flags |= AbilitiesFlag.FLYING.getBit();
        }
        if (abilities.getBooleanValue(AbilitiesIndex.MayFly)) {
            flags |= AbilitiesFlag.CAN_FLY.getBit();
        }
        if (abilities.getBooleanValue(AbilitiesIndex.Instabuild)) {
            flags |= AbilitiesFlag.INSTABUILD.getBit();
        }
        javaAbilities.write(Types.BYTE, flags); // flags
        javaAbilities.write(Types.FLOAT, abilities.getFloatValue(AbilitiesIndex.FlySpeed)); // fly speed
        javaAbilities.write(Types.FLOAT, abilities.getFloatValue(AbilitiesIndex.WalkSpeed)); // walk speed
        this.sendFlightMovementSnapshot();
    }

    public void sendFlightMovementSnapshot() {
        this.sendFlightMovementSnapshot(true);
    }

    private void sendFlightMovementSnapshot(final boolean sendMode) {
        if (sendMode) {
            final PlayerModeStorage modes = this.user.get(PlayerModeStorage.class);
            if (modes != null) {
                modes.send(this.user, false, 0);
            }
        }
        if (this.user.getProtocolInfo().getServerState() != State.PLAY
                || !this.user.get(EntityTracker.class).nativeActorsJoined()
                || !this.user.get(ChannelStorage.class).hasChannel(FlightMovementContext.CHANNEL)) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
        packet.write(Types.STRING, FlightMovementContext.CHANNEL);
        packet.write(FlightMovementContextCodec.TYPE, new FlightMovementContext(this.javaId, this.gameType.getValue(),
                this.gameSession.getLevelGameType().getValue(), this.abilities.getFloatValue(AbilitiesIndex.VerticalFlySpeed), this.entityFlags().contains(ActorFlags.USES_LEGACY_FRICTION),
                this.flightModifier("minecraft:friction_modifier"), this.flightModifier("minecraft:air_drag_modifier")));
        packet.send(BedrockProtocol.class);
    }

    private float flightModifier(final String name) {
        final EntityAttribute attribute = this.attributes.get(name);
        return attribute != null ? attribute.computeClampedValue() : 1F;
    }

    @Override
    protected void finishEntityDataUpdate(final List<EntityData> javaEntityData) {
        super.finishEntityDataUpdate(javaEntityData);
        final boolean legacy = this.entityFlags().contains(ActorFlags.USES_LEGACY_FRICTION);
        if (legacy != this.flightLegacyFriction) {
            this.flightLegacyFriction = legacy;
            this.sendFlightMovementSnapshot();
        }
        final LastDeathLocation lastDeathLocation = LastDeathLocation.fromActorData(this.entityData.get(ActorDataIds.PLAYER_LAST_DEATH_POS),
                this.entityData.get(ActorDataIds.PLAYER_LAST_DEATH_DIMENSION), this.entityData.get(ActorDataIds.PLAYER_HAS_DIED));
        if (!lastDeathLocation.equals(this.lastDeathLocation)) {
            this.lastDeathLocation = lastDeathLocation;
            this.sendLastDeathLocation();
        }
    }

    /** Java respawn and login packets carry this location; recreating the player resets it. */
    public GlobalBlockPosition lastDeathLocation() {
        return this.lastDeathLocation.position();
    }

    private void sendLastDeathLocation() {
        final ChannelStorage channels = this.user.get(ChannelStorage.class);
        if (this.user.getProtocolInfo().getServerState() != State.PLAY || channels == null || !channels.hasChannel(LastDeathLocation.CHANNEL)) {
            return;
        }
        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
        payload.write(Types.STRING, LastDeathLocation.CHANNEL);
        payload.write(LastDeathLocation.TYPE, this.lastDeathLocation);
        payload.send(BedrockProtocol.class);
    }

    public boolean isInitiallySpawned() {
        return this.initiallySpawned;
    }

    public void setInitiallySpawned() {
        this.initiallySpawned = true;
        this.waitingForTickingAreas = false;
    }

    public boolean isWaitingForTickingAreas() {
        return this.waitingForTickingAreas;
    }

    public void setWaitingForTickingAreas(final boolean waiting) {
        // Only initial terrain loading can enter the preload wait. Ignore late packets during play.
        this.waitingForTickingAreas = waiting && !this.initiallySpawned && this.dimensionChangeInfo == null;
    }

    /** The server supplies a signed actor type, not an attacker runtime ID. */
    public Integer lastHurtByActorType() {
        return this.lastHurtByActorType;
    }

    public void setLastHurtByActorType(final int type) {
        this.lastHurtByActorType = type;
    }

    public boolean showingCredits() {
        return this.showingCredits;
    }

    public void setShowingCredits(final boolean showingCredits) {
        this.showingCredits = showingCredits;
    }

    /** The server sends an empty identifier when the player leaves a structure. */
    public String currentStructureFeature() {
        return this.currentStructureFeature;
    }

    public void setCurrentStructureFeature(final String identifier) {
        this.currentStructureFeature = identifier;
    }

    public void requestAutomaticRespawn() {
        if (this.pendingRespawn != null || this.isLoadingDimension() || this.isAwaitingRespawn()) {
            return;
        }
        // BDS can still be processing the death when Java immediately asks to respawn.
        this.pendingRespawn = this.user.getChannel().eventLoop().schedule(() -> {
            this.pendingRespawn = null;
            final EntityTracker tracker = this.user.get(EntityTracker.class);
            if (!this.user.getChannel().isActive() || tracker == null || tracker.getClientPlayer() != this
                    || !this.isDead() || this.isLoadingDimension() || this.isAwaitingRespawn()) {
                return;
            }
            final PacketWrapper request = PacketWrapper.create(ServerboundBedrockPackets.RESPAWN, this.user);
            this.writeRespawnRequest(request);
            request.sendToServer(BedrockProtocol.class);
        }, 50, TimeUnit.MILLISECONDS);
    }

    public void writeRespawnRequest(final PacketWrapper request) {
        request.write(BedrockTypes.POSITION_3F, Position3f.ZERO);
        request.write(Types.BYTE, (byte) PlayerRespawnState.ClientReadyToSpawn.getValue());
        request.write(BedrockTypes.UNSIGNED_VAR_LONG, this.runtimeId);
    }

    private void cancelPendingRespawn() {
        if (this.pendingRespawn != null) {
            this.pendingRespawn.cancel(false);
            this.pendingRespawn = null;
        }
    }

    private void refreshCameraAimAssist() {
        final CameraEffectsStorage camera = this.user().get(CameraEffectsStorage.class);
        if (camera != null) {
            camera.refreshAimAssist();
        }
    }

    public void acknowledgeRespawn() {
        this.cancelPendingRespawn();
        this.sendPlayerActionPacketToServer(PlayerActionType.Respawn, -1);
        this.refreshCameraAimAssist();
        if (this.respawnDimensionAck) {
            this.respawnDimensionAck = false;
            this.sendPlayerActionPacketToServer(PlayerActionType.ChangeDimensionAck);
            if (this.terrainReadyDuringRespawn) {
                this.terrainReadyDuringRespawn = false;
                this.finishDimensionLoad();
            }
        }
    }

    public void beginDimensionChange(final Long loadingScreenId) {
        this.pendingDimensionAck = false;
        // A second destination replaces the ID on an open screen. Respawns without an ID do not report a screen.
        if (loadingScreenId == null) {
            this.dimensionScreenStarted = false;
        }
        this.cancelPendingRespawn();
        this.respawnDimensionAck = false;
        this.terrainReadyDuringRespawn = false;
        this.loadingDimension = new DimensionChangeInfo(loadingScreenId);
        this.setDimensionChangeInfo(this.loadingDimension);
    }

    public boolean isLoadingDimension() {
        return this.loadingDimension != null;
    }

    public boolean isDimensionScreenPending() {
        return this.loadingDimension != null && this.loadingDimension.loadingScreenId() != null && !this.dimensionScreenStarted;
    }

    public void tickDimensionScreen() {
        // Ignore ticks still in flight from the old world.
        if (this.pendingTeleportId == 0) {
            this.startDimensionScreen();
        }
    }

    public void acknowledgeDimensionChange() {
        // The server can acknowledge travel before the destination starts its first tick.
        if (this.isDimensionScreenPending()) {
            this.pendingDimensionAck = true;
        } else if (this.loadingDimension != null && this.loadingDimension.loadingScreenId() == null && this.isDead()) {
            // BDS sends the dimension action before the ready position on a cross-dimension respawn.
            this.respawnDimensionAck = true;
        } else {
            this.sendPlayerActionPacketToServer(PlayerActionType.ChangeDimensionAck);
        }
    }

    private void startDimensionScreen() {
        if (this.isDimensionScreenPending()) {
            this.dimensionScreenStarted = true;
            PacketFactory.sendBedrockLoadingScreen(this.user, ServerboundLoadingScreenPacketType.StartLoadingScreen, this.loadingDimension.loadingScreenId());
            if (this.pendingDimensionAck) {
                this.pendingDimensionAck = false;
                this.sendPlayerActionPacketToServer(PlayerActionType.ChangeDimensionAck);
            }
        }
    }

    public void finishDimensionLoad() {
        // Ignore an earlier world's ready signal while the latest change still awaits its server acknowledgment.
        if (this.dimensionChangeInfo != null || this.loadingDimension == null) {
            return;
        }
        // Java can report cached terrain before BDS supplies the respawn position.
        if (this.respawnDimensionAck) {
            this.terrainReadyDuringRespawn = true;
            return;
        }
        this.startDimensionScreen();
        this.dimensionScreenStarted = false;
        final Long id = this.loadingDimension.loadingScreenId();
        this.loadingDimension = null;
        this.refreshCameraAimAssist();
        if (id != null) {
            PacketFactory.sendBedrockLoadingScreen(this.user, ServerboundLoadingScreenPacketType.EndLoadingScreen, id);
        }
    }

    public DimensionChangeInfo dimensionChangeInfo() {
        return this.dimensionChangeInfo;
    }

    public void setDimensionChangeInfo(final DimensionChangeInfo dimensionChangeInfo) {
        this.dimensionChangeInfo = dimensionChangeInfo;
        if (dimensionChangeInfo != null) {
            this.blockSeatView = null;
            this.waitingForTickingAreas = false;
            this.currentStructureFeature = "";
        }
        this.refreshVehiclePrediction();
    }

    public Set<InputFlag> inputFlags() {
        return this.inputFlags;
    }

    public void setInputFlags(final Set<InputFlag> inputFlags) {
        final int input = inputFlags.stream().mapToInt(InputFlag::getBit).reduce(0, (left, right) -> left | right);
        final int filtered = this.user.get(PlayerInputStorage.class).permissions().filterInput(input, this.mountEntityRuntimeId() != -1);
        this.inputFlags = EnumSet.noneOf(InputFlag.class);
        for (InputFlag flag : InputFlag.values()) {
            if ((filtered & flag.getBit()) != 0) {
                this.inputFlags.add(flag);
            }
        }
    }

    public Set<InputFlag> prevInputFlags() {
        return this.prevInputFlags;
    }

    public boolean horizontalCollision() {
        return this.horizontalCollision;
    }

    public void setHorizontalCollision(final boolean horizontalCollision) {
        this.horizontalCollision = horizontalCollision;
    }

    public InteractionHand itemUseHand() {
        return this.itemUseHand;
    }

    public void setItemUseHand(final InteractionHand hand) {
        this.setItemUseHand(hand, false);
    }

    public void setItemUseHand(final InteractionHand hand, final boolean firedChargedItem) {
        this.itemUseHand = hand;
        this.firedChargedItem = firedChargedItem;
    }

    public boolean firedChargedItem() {
        return this.firedChargedItem;
    }

    public boolean canUseFromOffhand(final String identifier, final boolean food) {
        if (this.gameSession == null || !this.gameSession.isOffhandParity() || identifier == null) {
            return false;
        }
        // These items use the server inventory update without a predicted hotbar debit.
        return switch (identifier) {
            case "minecraft:potion", "minecraft:milk_bucket", "minecraft:honey_bottle",
                    "minecraft:ice_ball", "minecraft:snowball", "minecraft:egg", "minecraft:experience_bottle",
                    "minecraft:splash_potion", "minecraft:lingering_potion" -> true;
            default -> food;
        };
    }

    public boolean isSneaking() {
        return this.sneaking;
    }

    public void setSneaking(final boolean sneaking) {
        this.sneaking = sneaking;
    }

    public void dismountVehicle(final Entity vehicle) {
        if (this.mountRuntimeId != vehicle.runtimeId()) {
            return;
        }

        final Position3f feet = this.requestedDismountExit != null ? this.requestedDismountExit : vehicle.javaPosition();
        this.setPosition(feet.add(0F, this.eyeOffset(), 0F));
        this.setMountEntityRuntimeId(-1);
    }

    /**
     * A server unlink. The native client also picks the exit for it and reports it with its own stop-riding interact
     * right after the link packet.
     */
    public void leaveVehicleOnUnlink(final Entity vehicle) {
        if (this.mountRuntimeId == vehicle.runtimeId() && !this.requestedDismount) {
            final Position3f exit = this.dismountExit(vehicle);
            if (exit != null) {
                this.requestDismount(exit);
                this.dismountVehicle(vehicle);
                this.pendingUnlinkExit = exit;
                return;
            } else if (this.predictedVehicleRuntimeId != vehicle.runtimeId()) {
                // With no exit, native stays where it is: on its seat, or where a MovePlayer just before the unlink put it.
                this.setMountEntityRuntimeId(-1);
                return;
            }
        }
        this.dismountVehicle(vehicle);
    }

    /** The first input after a forced unlink repeats the exit request unless movement has already replaced it. */
    public Position3f takeDismountInputPosition() {
        final Position3f exit = this.pendingUnlinkExit;
        this.pendingUnlinkExit = null;
        return exit != null && this.position.equals(exit.add(0F, this.eyeOffset(), 0F)) ? this.dismountEye(exit) : this.position;
    }

    private Position3f dismountEye(final Position3f exit) {
        return exit.add(0F, this.eyeOffset() + 0.001F, 0F);
    }

    private void requestDismount(final Position3f exit) {
        // The interact and initial input include a small clearance. The unlink places the player on the floor.
        final Position3f eye = exit == null ? null : this.dismountEye(exit);
        this.sendDismountRequest(eye);
        this.requestedDismount = true;
        this.requestedDismountExit = exit;
        if (eye != null) {
            this.setPosition(eye);
        }
    }

    /** Sends the stop-riding interact with the exit's eye position, or without a position when no exit fits. */
    protected void sendDismountRequest(final Position3f eye) {
        PlayerActionPacketFactory.sendBedrockDismount(this.user, this.mountRuntimeId, eye);
    }

    /**
     * The eye position that a native rider reports this tick while a vehicle it does not predict carries it, or {@code null} when
     * it does not ride such a vehicle. Java sends no player position while riding, so this follows the vehicle the way native
     * moves it between network updates. Call it once per input tick.
     */
    public Position3f tickRiderSeatEye() {
        if (this.mountRuntimeId == -1) {
            return null;
        }
        final EntityTracker entityTracker = this.user.get(EntityTracker.class);
        final Entity vehicle = entityTracker == null ? null : entityTracker.getEntityByRid(this.mountRuntimeId);
        if (vehicle == null) {
            return null;
        }
        final List<Long> riders = vehicle.passengers();
        if (this.vehicleLerp == null) {
            this.vehicleLerp = new NativeVehicleLerp();
        }
        final Position3f position = this.vehicleLerp.tick(vehicle);
        final float yaw = vehicle.rotation().y();
        final Position3f eye = VehicleDismount.riderEye(Key.namespaced(vehicle.type()), position, yaw, riders.indexOf(this.uniqueId()), riders.size());
        if (eye != null) {
            return eye;
        }
        // A custom seat's passenger anchor already includes the rider's eye height.
        return this.riderSeatPosition().map(anchor -> VehicleDismount.turned(position, yaw, anchor.x(), anchor.y(), anchor.z())).orElse(null);
    }

    protected Position3f dismountExit(final Entity vehicle) {
        final Position3f motion = this.predictedVehicleRuntimeId == vehicle.runtimeId() ? this.lastVehicleDelta : Position3f.ZERO;
        return this.dismountExit(vehicle, motion);
    }

    public void scheduleDismountPositionCorrection() {
        final PacketWrapper playerPosition = PacketWrapper.create(ClientboundPackets26_4.PLAYER_POSITION, this.user);
        this.writeDismountPositionCorrection(playerPosition);
        playerPosition.scheduleSend(BedrockProtocol.class);
    }

    void writeDismountPositionCorrection(final PacketWrapper playerPosition) {
        // A final Java movement from the old seat can arrive before the client applies the unlink.
        this.waitingForPositionSync = true;
        this.writePlayerPositionPacketToClient(playerPosition, Relative.union(Relative.ROTATION, Relative.VELOCITY), true);
    }

    public boolean isShieldBlocking() {
        return this.shieldBlockingHand != null;
    }

    public InteractionHand shieldBlockingHand() {
        return this.shieldBlockingHand;
    }

    public void setShieldBlockingHand(final InteractionHand hand) {
        this.shieldBlockingHand = hand;
    }

    /**
     * Records the actor under the crosshair and the point the view ray hits on it.
     *
     * @return whether the hovered actor changed, which is when the native client reports it
     */
    public boolean hoverActor(final long runtimeId, final Position3f position) {
        final boolean changed = this.hoveredActorRuntimeId != runtimeId;
        if (changed) {
            this.pendingHoverRefresh = null;
        }
        this.hoveredActorRuntimeId = runtimeId;
        this.hoveredActorPosition = runtimeId == 0 ? null : position;
        return changed;
    }

    public void requestHoverRefresh(final Entity actor) {
        if (this.hoveredActorRuntimeId != 0 && this.hoveredActorRuntimeId == actor.runtimeId()) {
            this.pendingHoverRefresh = actor;
        }
    }

    public Entity takeHoverRefresh() {
        final Entity actor = this.pendingHoverRefresh;
        this.pendingHoverRefresh = null;
        return actor;
    }

    public long hoveredActorRuntimeId() {
        return this.hoveredActorRuntimeId;
    }

    public Position3f hoveredActorPosition() {
        return this.hoveredActorPosition;
    }

    /** The interact button text the server derived from the hovered actor and the held item, or an empty string. */
    public String interactText() {
        final EntityData data = this.entityData.get(ActorDataIds.INTERACT_TEXT);
        return data != null && data.value() instanceof String text ? text : "";
    }

    /**
     * Forwards each interact text change to a client that registered for it. A client behind a proxy has no access to
     * this entity, and needs the text to tell an actor interaction from an air use.
     */
    @Override
    protected boolean translateEntityData(final ActorDataIds id, final EntityData entityData, final List<EntityData> javaEntityData) {
        if (id != ActorDataIds.INTERACT_TEXT) {
            return super.translateEntityData(id, entityData, javaEntityData);
        }
        final ChannelStorage channels = this.user.get(ChannelStorage.class);
        if (channels != null && channels.hasChannel(HoveredActor.INTERACT_TEXT_CHANNEL)) {
            final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
            payload.write(Types.STRING, HoveredActor.INTERACT_TEXT_CHANNEL);
            payload.write(Types.STRING, this.interactText());
            payload.send(BedrockProtocol.class);
        }
        return true;
    }

    public boolean isBedrockSneaking() {
        return this.bedrockSneaking;
    }

    public void updateBedrockSneakingInput(final boolean postureSneaking) {
        if (this.sneaking || this.isShieldBlocking()) {
            this.addAuthInputData(PlayerAuthInputData.SneakDown, PlayerAuthInputData.WantDown);
        }
        final boolean shouldSneak = postureSneaking || this.isShieldBlocking();
        if (shouldSneak) {
            this.addAuthInputData(PlayerAuthInputData.Sneaking);
        }
        if (shouldSneak != this.bedrockSneaking) {
            this.addAuthInputData(shouldSneak ? PlayerAuthInputData.StartSneaking : PlayerAuthInputData.StopSneaking);
            this.bedrockSneaking = shouldSneak;
        }
    }

    /** Boat steering turns the head one input before body and interaction yaw. */
    public InputYaw advanceInputYaw(final Entity vehicle, final float body, final float interaction) {
        final boolean firstBoatInput = this.boarding && vehicle != null && vehicle.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_BOAT);
        this.boarding = false;
        if (!firstBoatInput || this.previousInputYaw == null) {
            this.previousInputYaw = new InputYaw(body, interaction);
        }
        return this.previousInputYaw;
    }

    public void addPredictedVehicleInput(final Entity vehicle) {
        this.addAuthInputData(PlayerAuthInputData.IsInClientPredictedVehicle);
        if (vehicle.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_BOAT)) {
            // Mounted Java movement updates overwrite the rider's ground flag while the boat floats.
            if (this.groundedAtBoarding) {
                this.addAuthInputData(PlayerAuthInputData.VerticalCollision);
            } else {
                this.authInputData.remove(PlayerAuthInputData.VerticalCollision);
            }
        }
    }

    public Position3f vehiclePositionDelta(final Entity vehicle) {
        // Predicted movement does not increment the server spatial revision. Resume at the last driven position.
        this.vehicleLerp = null;
        final Position3f delta = this.predictedVehicleRuntimeId == vehicle.runtimeId() && this.previousVehiclePosition != null
                ? vehicle.position().subtract(this.previousVehiclePosition)
                : Position3f.ZERO;
        this.predictedVehicleRuntimeId = vehicle.runtimeId();
        this.previousVehiclePosition = vehicle.position();
        this.lastVehicleDelta = delta;
        return delta;
    }

    public void resetPredictedVehicle() {
        this.predictedVehicleRuntimeId = -1;
        this.previousVehiclePosition = null;
        this.lastVehicleDelta = Position3f.ZERO;
    }

    /** Local free look survives entry. Replacing a seat applies the previous view limit before setting a new one. */
    public boolean replaceBlockSeatView(final PassengerOfBlocks seat) {
        if (seat == null) {
            this.blockSeatView = null;
            return false;
        }

        final float yaw = this.rotation.y();
        final float nextYaw = this.blockSeatView == null ? yaw : this.blockSeatView.constrain(yaw);
        final float center = new BlockSeatView(seat.rotation(), seat.rotationLimit() * 0.5F).constrain(nextYaw);
        this.blockSeatView = new BlockSeatView(center, seat.rotationLimit());
        if (nextYaw == yaw) {
            return false;
        }
        this.setRotation(new Position3f(this.rotation.x(), nextYaw, nextYaw));
        return true;
    }

    @Override
    public void setMountEntityRuntimeId(final long runtimeId) {
        if (runtimeId != -1) {
            this.blockSeatView = null;
        }
        if (this.mountRuntimeId != runtimeId) {
            this.groundedAtBoarding = this.isOnGround();
            this.pendingUnlinkExit = null;
            this.boarding = runtimeId != -1;
            this.vehicleLerp = null;
            // A new riding link can replace the old mount before its unlink arrives.
            this.requestedDismount = false;
            this.requestedDismountExit = null;
            this.resetPredictedVehicle();
        }
        super.setMountEntityRuntimeId(runtimeId);
    }

    /**
     * Native 1.26.60.5 boat riders send PaddlingLeft while turning left and PaddlingRight while turning right, and no
     * paddle flag while paddling straight. Java's paddle state instead paddles both sides forward and the opposite side
     * when turning, so derive the flags from the turn input.
     */
    public void addPaddlingInput() {
        final boolean left = this.authInputData.contains(PlayerAuthInputData.Left);
        final boolean right = this.authInputData.contains(PlayerAuthInputData.Right);
        if (left && !right) {
            this.addAuthInputData(PlayerAuthInputData.PaddlingLeft);
        } else if (right && !left) {
            this.addAuthInputData(PlayerAuthInputData.PaddlingRight);
        }
    }

    public boolean isSprinting() {
        return this.sprinting;
    }

    private static boolean isSprintBoost(final EntityAttribute.Modifier modifier) {
        return modifier.id().equals(SPRINT_MODIFIER.id()) && modifier.name().equals(SPRINT_MODIFIER.name())
                && modifier.operation() == SPRINT_MODIFIER.operation() && modifier.operand() == SPRINT_MODIFIER.operand();
    }

    /**
     * Returns the sprint edge that the next sent input owes, or null. Native reports only the net change since its
     * previous input, so a player that died sprinting stops in its first input after respawn, also when Java's new
     * player never sends a sprint command.
     */
    public PlayerAuthInputData takeSprintTransition() {
        if (this.sprinting == this.reportedSprinting) {
            return null;
        }
        this.reportedSprinting = this.sprinting;
        return this.sprinting ? PlayerAuthInputData.StartSprinting : PlayerAuthInputData.StopSprinting;
    }

    /** Holds PlayerAuthInput until Java confirms the respawn position, the first tick of its respawned player. */
    public void awaitRespawn() {
        this.blockSeatView = null;
        this.respawnTeleportId = this.pendingTeleportId;
    }

    public boolean isAwaitingRespawn() {
        return this.respawnTeleportId != 0;
    }

    public void setSprinting(final boolean sprinting) {
        this.sprinting = sprinting;

        final EntityAttribute movement = this.attributes.get("minecraft:movement");
        if (Arrays.stream(movement.modifiers()).anyMatch(ClientPlayerEntity::isSprintBoost) == sprinting) {
            // Keep the server value while refreshing the Java sprint modifier.
            this.updateAttributes(new EntityAttribute[]{movement});
            return;
        }
        final List<EntityAttribute.Modifier> modifiers = new ArrayList<>(Arrays.asList(movement.modifiers()));
        if (sprinting) {
            modifiers.add(SPRINT_MODIFIER);
        } else {
            modifiers.removeIf(ClientPlayerEntity::isSprintBoost);
        }
        final EntityAttribute updated = movement.withModifiers(modifiers.toArray(new EntityAttribute.Modifier[0]));
        this.updateAttributes(new EntityAttribute[]{updated.withValue(updated.computeCurrentValue())});
    }

    public boolean isGliding() {
        return this.gliding;
    }

    public void setGliding(final boolean gliding) {
        this.gliding = gliding;
    }

    public GameType gameType() {
        return this.gameType;
    }

    public void setGameType(final GameType gameType) {
        this.gameType = gameType;
        this.updateJavaGameMode();
    }

    public GameMode javaGameMode() {
        return this.javaGameMode;
    }

    public void updateJavaGameMode() {
        this.javaGameMode = GameTypeRewriter.getEffectiveGameMode(this.gameType, this.gameSession.getLevelGameType());
        if (this.initiallySpawned) {
            this.sendInteractionRanges();
        }
        final VehiclePredictionStorage vehicles = this.user.get(VehiclePredictionStorage.class);
        if (vehicles != null) {
            vehicles.invalidate(this);
        }

        this.abilities.applyGameType(this.gameType, this.gameSession.getLevelGameType());
        this.sendFlightMovementSnapshot(false);
    }

    public boolean checkCancelSwingPacket() {
        final boolean cancel = this.cancelNextSwingPacket;
        this.cancelNextSwingPacket = false;
        return cancel;
    }

    public void cancelNextSwingPacket() {
        this.cancelNextSwingPacket = true;
    }

    public BlockBreakingInfo blockBreakingInfo() {
        return this.blockBreakingInfo;
    }

    public boolean takeInstantBreak() {
        final boolean instant = this.nextInstantBreak;
        this.nextInstantBreak = false;
        return instant && this.hasNativeMiningInput();
    }

    public void setBlockBreakingInfo(final BlockBreakingInfo blockBreakingInfo) {
        this.blockBreakingAfterClose = null;
        this.miningProgress = -1;
        this.blockBreakingInfo = blockBreakingInfo;
    }

    public FoodUseFeed foodUseFeed() {
        return this.foodUseFeed;
    }

    public ItemStackRequestInfo authInputItemStackRequest() {
        return this.authInputItemStackRequest;
    }

    public void setAuthInputItemStackRequest(final ItemStackRequestInfo request) {
        this.authInputItemStackRequest = request;
        if (request != null) {
            this.authInputData.add(PlayerAuthInputData.PerformItemStackRequest);
        } else {
            this.authInputData.remove(PlayerAuthInputData.PerformItemStackRequest);
        }
    }

    public BedrockInventoryTransaction authInputItemInteraction() {
        return this.authInputItemInteraction;
    }

    public Deque<BedrockInventoryTransaction> pendingFlightItemUses() {
        return this.pendingFlightItemUses;
    }

    public void setAuthInputItemInteraction(final BedrockInventoryTransaction transaction) {
        this.authInputItemInteraction = transaction;
        if (transaction != null) {
            this.authInputData.add(PlayerAuthInputData.PerformItemInteraction);
        } else {
            this.authInputData.remove(PlayerAuthInputData.PerformItemInteraction);
        }
    }

    public void setRequestedDismount(final boolean requestedDismount) {
        this.requestedDismount = requestedDismount;
    }

    @Override
    protected boolean translateAttribute(final EntityAttribute attribute, final PacketWrapper javaAttributes, final AtomicInteger attributeCount, final List<EntityData> javaEntityData) {
        return switch (attribute.name()) {
            case "minecraft:movement" -> {
                javaAttributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.MOVEMENT_SPEED)); // attribute id
                // Preserve the effective Bedrock value, including its limits and server overrides.
                // Java replaces its local sprint modifier by id when sprint is reapplied.
                final double speed = attribute.computeClampedValue();
                javaAttributes.write(Types.DOUBLE, this.sprinting ? speed / (1D + SPRINT_SPEED_BOOST) : speed); // base value
                javaAttributes.write(Types.VAR_INT, this.sprinting ? 1 : 0); // modifier count
                if (this.sprinting) {
                    javaAttributes.write(Types.STRING, "minecraft:sprinting"); // modifier id
                    javaAttributes.write(Types.DOUBLE, (double) SPRINT_SPEED_BOOST); // amount
                    javaAttributes.write(Types.BYTE, (byte) 2); // add multiplied total
                }
                attributeCount.incrementAndGet();
                yield true;
            }
            case "minecraft:health", "minecraft:player.hunger", "minecraft:player.saturation" -> {
                final EntityAttribute health = attribute.name().equals("minecraft:health") ? attribute : this.attributes.get("minecraft:health");
                final EntityAttribute hunger = attribute.name().equals("minecraft:player.hunger") ? attribute : this.attributes.get("minecraft:player.hunger");
                final EntityAttribute saturation = attribute.name().equals("minecraft:player.saturation") ? attribute : this.attributes.get("minecraft:player.saturation");
                final PacketWrapper setHealth = PacketWrapper.create(ClientboundPackets26_4.SET_HEALTH, this.user);
                setHealth.write(Types.FLOAT, health.computeClampedValue()); // health
                setHealth.write(Types.VAR_INT, (int) hunger.computeClampedValue()); // food
                setHealth.write(Types.FLOAT, saturation.computeClampedValue()); // saturation
                setHealth.send(BedrockProtocol.class);

                if (attribute.name().equals("minecraft:health")) { // Call super to translate max health
                    yield super.translateAttribute(attribute, javaAttributes, attributeCount, javaEntityData);
                } else {
                    yield true;
                }
            }
            case "minecraft:player.experience", "minecraft:player.level" -> {
                final EntityAttribute experience = attribute.name().equals("minecraft:player.experience") ? attribute : this.attributes.get("minecraft:player.experience");
                final EntityAttribute level = attribute.name().equals("minecraft:player.level") ? attribute : this.attributes.get("minecraft:player.level");
                final PacketWrapper setExperience = PacketWrapper.create(ClientboundPackets26_4.SET_EXPERIENCE, this.user);
                setExperience.write(Types.FLOAT, experience.computeClampedValue()); // bar progress
                setExperience.write(Types.VAR_INT, (int) level.computeClampedValue()); // experience level
                setExperience.write(Types.VAR_INT, 0); // total experience
                setExperience.send(BedrockProtocol.class);
                yield true;
            }
            case "minecraft:player.exhaustion" -> true; // Ignore exhaustion
            default -> super.translateAttribute(attribute, javaAttributes, attributeCount, javaEntityData);
        };
    }

    private boolean preMove(final Position3f newPosition, final Position3f newRotation, final boolean newOnGround) {
        return this.preMove(newPosition, newRotation, newOnGround, true);
    }

    private boolean preMove(final Position3f newPosition, final Position3f newRotation, final boolean newOnGround,
                            final boolean requireChange) {
        final ChunkTracker chunkTracker = this.user.get(ChunkTracker.class);

        // Allow position packet which is sent immediately after confirming a teleport
        if (this.serverSideTeleportConfirmed) {
            this.serverSideTeleportConfirmed = false;
            return true;
        }
        // Waiting for position sync
        if (this.waitingForPositionSync) {
            return false;
        }
        // Not spawned yet or respawning
        if (!this.initiallySpawned || this.dimensionChangeInfo != null) {
            if (!this.position.equals(newPosition)) {
                this.sendPlayerPositionPacketToClient(Relative.NONE);
            }
            return false;
        }
        // A client that replays server corrections holds its own physics while its chunk is missing, as native
        // does. Its frames there carry replayed server state, and a Java resynchronization teleport would discard
        // the history that later corrections replay through.
        final boolean clientHoldsUnloadedChunks = this.user.get(ChannelStorage.class).hasChannel(PlayerCorrection.CHANNEL);
        // Is in unloaded chunk
        if (!clientHoldsUnloadedChunks && chunkTracker.isInUnloadedChunkSection(this.position)) {
            this.wasInsideUnloadedChunk = true;
            if (!this.position.equals(newPosition)) {
                this.waitingForPositionSync = true;
                this.sendPlayerPositionPacketToClient(Relative.ROTATION);
            }
            return false;
        } else if (!clientHoldsUnloadedChunks && this.wasInsideUnloadedChunk) {
            this.wasInsideUnloadedChunk = false;
            this.waitingForPositionSync = true;
            this.sendPlayerPositionPacketToClient(Relative.ROTATION);
            return false;
        }
        // Loaded -> Unloaded chunk
        if (!clientHoldsUnloadedChunks && newPosition != null && chunkTracker.isInUnloadedChunkSection(newPosition)) {
            this.waitingForPositionSync = true;
            this.sendPlayerPositionPacketToClient(Relative.ROTATION);
            return false;
        }

        return !requireChange || newPosition != null && !this.position.equals(newPosition)
                || newRotation != null && !this.rotation.equals(newRotation) || this.onGround != newOnGround;
    }

    public record InputYaw(float body, float interaction) {
    }

    public record DimensionChangeInfo(Long loadingScreenId) {
    }

    public record BlockBreakingInfo(BlockPosition position, Direction direction, boolean instantBreak) {

        public BlockBreakingInfo(final BlockPosition position, final Direction direction) {
            this(position, direction, false);
        }

    }

    public record AuthInputBlockAction(PlayerActionType action, BlockPosition position, int direction) {

        public AuthInputBlockAction(final PlayerActionType action) {
            this(action, null, -1);
        }

    }

    private record BlockSeatView(float center, float limit) {
        float constrain(final float yaw) {
            final float delta = MathUtil.wrapDegrees(yaw - this.center);
            if (Math.abs(delta) <= this.limit) {
                return yaw;
            }
            return MathUtil.wrapDegrees(this.center + Math.copySign(this.limit, delta));
        }
    }

}
