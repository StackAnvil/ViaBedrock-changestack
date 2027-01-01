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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.movement;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockPlayerPosture;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockRidingJump;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockTeleportTravel;
import com.viaversion.viafabricplus.bedrock.movement.BedrockTeleportTravel;
import com.mojang.authlib.GameProfile;
import com.viaversion.viafabricplus.bedrock.input.BedrockHorseMovement;
import com.viaversion.viafabricplus.bedrock.input.BedrockRiderRotation;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockPlayerModes;
import com.viaversion.viafabricplus.bedrock.input.PlayerPredictionPayload;
import com.viaversion.viafabricplus.bedrock.input.BedrockMovementEffects;
import com.viaversion.viafabricplus.bedrock.input.BedrockVehiclePredictions;
import com.viaversion.viafabricplus.bedrock.input.VehiclePredictionPayload;
import com.viaversion.viafabricplus.bedrock.movement.BedrockFluidPhysics;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.tutorial.Tutorial;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalInput;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalItemUse;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.MoverType;
import com.viaversion.viafabricplus.bedrock.input.BedrockPhysicalReplay;
import com.viaversion.viafabricplus.bedrock.movement.BedrockAirMovement;
import com.viaversion.viafabricplus.bedrock.movement.BedrockFlightPhysics;
import com.viaversion.viafabricplus.bedrock.movement.BedrockGlideStop;
import com.viaversion.viafabricplus.bedrock.movement.BedrockPlayerPosture;
import com.viaversion.viafabricplus.bedrock.movement.BedrockDepenetration;
import com.viaversion.viafabricplus.bedrock.movement.BedrockClimbingPhysics;
import com.viaversion.viafabricplus.bedrock.movement.BedrockSprintCollision;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec2;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.SneakingInputState;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayer extends AbstractClientPlayer implements IBedrockPlayerPosture, IBedrockRidingJump, IBedrockTeleportTravel, PhysicalStateAccess.Local {

    @Shadow
    public ClientInput input;
    @Unique
    private final BedrockTeleportTravel viaFabricPlusBedrock$teleportTravel = new BedrockTeleportTravel();
    @Unique
    private boolean viaFabricPlusBedrock$wasSwimming;
    @Unique
    private boolean viaFabricPlusBedrock$inputInWater;
    @Unique
    private boolean viaFabricPlusBedrock$groundJump;
    @Unique
    private boolean viaFabricPlusBedrock$stopGliding;
    @Unique
    private PlayerPosture viaFabricPlusBedrock$posture = PlayerPosture.STANDING;
    @Unique
    private boolean viaFabricPlusBedrock$serverCrawling;
    @Unique
    private final SneakingInputState viaFabricPlusBedrock$sneakingInput = new SneakingInputState();
    @Unique
    private float viaFabricPlusBedrock$sneakingScale = 0.3F;
    @Unique
    private float viaFabricPlusBedrock$itemUseScale = 1F;
    @Unique
    private int viaFabricPlusBedrock$scaffoldingJumpTicks;
    @Shadow
    private boolean wasSprinting;
    /** Whether the last self move stopped short along its dominant horizontal axis, by the native sprint wall check. */
    @Unique
    private boolean viaFabricPlusBedrock$sprintBlocked;
    @Shadow
    private boolean crouching;
    @Shadow
    private int sprintTriggerTime;
    @Shadow
    private int jumpRidingTicks;
    @Shadow
    private float jumpRidingScale;
    @Shadow
    private boolean autoJumpEnabled;
    @Shadow
    private int autoJumpTime;
    @Shadow
    private boolean wasFallFlying;
    @Shadow
    private boolean startedUsingItem;
    @Shadow
    private InteractionHand usingItemHand;
    /** Whether this tick's riding jump already ran before the vehicle moved, and the jump state before that poll. */
    @Unique
    private boolean viaFabricPlusBedrock$ridingJumpStepped;
    @Unique
    private boolean viaFabricPlusBedrock$wasJumping;

    protected MixinLocalPlayer(final ClientLevel level, final GameProfile profile) {
        super(level, profile);
    }

    @WrapWithCondition(method = "onSyncedDataUpdated", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;startUsingItem(Lnet/minecraft/world/InteractionHand;)V"))
    private boolean retainNativeLocalUseStart(final LocalPlayer player, final InteractionHand hand) {
        return !BedrockInputPermissions.isBedrockConnection();
    }

    @WrapWithCondition(method = "onSyncedDataUpdated", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;stopUsingItem()V"))
    private boolean retainNativeLocalUseStop(final LocalPlayer player) {
        // Native reconciles ActorDataFlagComponent in its tick system, after packet processing.
        return !BedrockInputPermissions.isBedrockConnection();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void reconcileNativeUseFlag(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection() || PhysicalReplayContext.replaying()) {
            return;
        }
        final byte flags = this.entityData.get(DATA_LIVING_ENTITY_FLAGS);
        if ((flags & 1) != 0 && !this.startedUsingItem) {
            this.startUsingItem((flags & 2) != 0 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        } else if ((flags & 1) == 0 && this.startedUsingItem) {
            this.stopUsingItem();
        }
    }

    @Inject(method = "startUsingItem", at = @At("RETURN"))
    private void publishNativeLocalUseStart(final InteractionHand hand, final CallbackInfo ci) {
        if (BedrockInputPermissions.isBedrockConnection() && !PhysicalReplayContext.replaying() && this.startedUsingItem) {
            this.setLivingEntityFlag(1, true);
            this.setLivingEntityFlag(2, this.usingItemHand == InteractionHand.OFF_HAND);
        }
    }

    @Inject(method = "stopUsingItem", at = @At("RETURN"))
    private void publishNativeLocalUseStop(final CallbackInfo ci) {
        if (BedrockInputPermissions.isBedrockConnection() && !PhysicalReplayContext.replaying()) {
            this.setLivingEntityFlag(1, false);
        }
    }

    @Override
    public BedrockTeleportTravel viaFabricPlusBedrock$teleportTravel() {
        return this.viaFabricPlusBedrock$teleportTravel;
    }

    /**
     * Other entities do not push a Bedrock player. The 1.26.30 vanilla player has only {@code minecraft:pushable_by_block},
     * and earlier layers set {@code minecraft:pushable} {@code is_pushable} to false. Native 1.26.60.5 players stayed where
     * they left a boat touching its hull and a horse overlapping its box, and BDS held the add-on's player there too.
     */
    @Override
    public boolean isPushable() {
        return !BedrockInputPermissions.isBedrockConnection() && super.isPushable();
    }

    @Override
    public PlayerPosture viaFabricPlusBedrock$posture() {
        return this.viaFabricPlusBedrock$posture;
    }

    @Override
    public void viaFabricPlusBedrock$reportDeadPosture(final PlayerPosture posture) {
        this.viaFabricPlusBedrock$posture = posture;
        final LocalPlayer player = (LocalPlayer) (Object) this;
        if (!BedrockInputPermissions.isBedrockConnection() || !player.connection.hasClientLoaded()
                || !ClientPlayNetworking.canSend(PlayerPredictionPayload.TYPE)) {
            return;
        }
        // Core keeps the posture edges of dead frames for the first input after respawn.
        final long frame = BedrockMovementEffects.completeFrame();
        if (frame >= 0) {
            this.viaFabricPlusBedrock$sendPrediction(player, frame);
        }
    }

    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void replaceJavaBlockEscape(final double x, final double z, final CallbackInfo ci) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            ci.cancel();
        }
    }

    /**
     * Native UpdateDepenetration (0x147b43fe0) enables the push out of blocks only for actor flag 109, which BDS keeps
     * on players. It runs in the movement systems after the posture trigger, so a player whose head cell fills crawls
     * in place, and a player inside a block for its whole crawling body is pushed out.
     */
    @Unique
    private void viaFabricPlusBedrock$escapeTowardsClosestSpace() {
        if (this.noPhysics || this.isPassenger()) {
            return;
        }
        final var actor = BedrockActorState.state(this.getUUID());
        if (actor != null && !actor.flags().contains(ActorFlags.PUSH_TOWARDS_CLOSEST_SPACE)) {
            return;
        }
        final AABB box = this.getBoundingBox();
        final AABB body = new AABB(box.minX, box.minY, box.minZ, box.maxX,
                box.minY + BedrockPlayerPosture.bodyHeight(this.viaFabricPlusBedrock$posture, BedrockPlayerPosture.sneakShape()), box.maxZ);
        final List<AABB> boxes = new ArrayList<>();
        for (final VoxelShape shape : this.level().getBlockCollisions(this, BedrockDepenetration.searchArea(body))) {
            boxes.addAll(shape.toAabbs());
        }
        final Vec2 push = BedrockDepenetration.push(body, boxes);
        final Vec3 motion = this.getDeltaMovement();
        this.setDeltaMovement(BedrockDepenetration.accumulate(motion.x, push.x), motion.y, BedrockDepenetration.accumulate(motion.z, push.y));
    }

    @Inject(method = "rideTick", at = @At("RETURN"))
    private void lockRotationToVehicle(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection() || this.getVehicle() == null) {
            return;
        }
        final var actor = BedrockActorState.state(this.getUUID());
        BedrockRiderRotation.applySeatLock(this, this.getVehicle(), actor == null ? null : BedrockRiderRotation.seatLock(actor.numericMetadata()), true);
        // MobPassengerRotationSystem runs in the tick after the seat lock, so flag 126 wins.
        if (actor != null && actor.flags().contains(ActorFlags.ROTATION_LOCKED_TO_VEHICLE)) {
            BedrockRiderRotation.lockToVehicle(this, this.getVehicle());
        }
    }

    @Override
    public void updateSwimming() {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            super.updateSwimming();
        }
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void rememberPreviousSwimming(final CallbackInfo ci, @Share("startedInAir") final LocalBooleanRef startedInAir) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            BedrockMovementEffects.replayCorrections();
        }
        startedInAir.set(this.getAbilities().mayfly && BedrockAirMovement.applies((LocalPlayer) (Object) this));
        this.viaFabricPlusBedrock$wasSwimming = this.isSwimming();
        this.viaFabricPlusBedrock$inputInWater = this.isInWater();
        this.viaFabricPlusBedrock$groundJump = false;
        this.viaFabricPlusBedrock$stopGliding = false;
        this.viaFabricPlusBedrock$itemUseScale = 1F;
        if (BedrockInputPermissions.isBedrockConnection()) {
            final var swiftSneak = this.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SWIFT_SNEAK);
            this.viaFabricPlusBedrock$sneakingScale = this.viaFabricPlusBedrock$sneakingInput.advance(this.viaFabricPlusBedrock$posture,
                    EnchantmentHelper.getItemEnchantmentLevel(swiftSneak, this.getItemBySlot(EquipmentSlot.LEGS)));
        }
    }

    @Override
    public void jumpFromGround() {
        final LocalPlayer player = (LocalPlayer) (Object) this;
        if (BedrockClimbingPhysics.applies(player) || BedrockClimbingPhysics.inScaffolding(player)) {
            return;
        }
        super.jumpFromGround();
        this.viaFabricPlusBedrock$groundJump = BedrockInputPermissions.isBedrockConnection();
    }

    // Native ScaffoldingIntentSystem counts grounded jump ticks on a scaffolding top and releases the jump on the sixth.
    @ModifyExpressionValue(method = "applyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Input;jump()Z"), require = 1, allow = 1)
    private boolean delayNativeScaffoldingJump(final boolean jump) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return jump;
        }
        final LocalPlayer player = (LocalPlayer) (Object) this;
        final boolean holding = jump && player.onGround() && BedrockClimbingPhysics.overScaffolding(player)
                && !BedrockClimbingPhysics.inScaffolding(player);
        this.viaFabricPlusBedrock$scaffoldingJumpTicks = BedrockClimbingPhysics.scaffoldingJumpTicks(this.viaFabricPlusBedrock$scaffoldingJumpTicks, holding);
        return jump && (!holding || BedrockClimbingPhysics.releasesScaffoldingJump(this.viaFabricPlusBedrock$scaffoldingJumpTicks));
    }

    @ModifyReturnValue(method = "isMovingSlowly", at = @At("RETURN"))
    private boolean usePreviousNativePostureForInput(final boolean movingSlowly) {
        // MoveInput scales input before this frame's posture trigger runs.
        return BedrockInputPermissions.isBedrockConnection()
                ? this.viaFabricPlusBedrock$posture.slowsMovementInput(this.input.keyPresses.shift(), this.getAbilities().flying,
                        this.viaFabricPlusBedrock$inputInWater)
                : movingSlowly;
    }

    @ModifyExpressionValue(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double useNativeSneakingScale(final double javaScale) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return javaScale;
        }
        return this.viaFabricPlusBedrock$sneakingScale;
    }

    @ModifyReturnValue(method = "itemUseSpeedMultiplier", at = @At("RETURN"))
    private float applyItemUseAfterNativePosture(final float javaScale) {
        return BedrockInputPermissions.isBedrockConnection() ? 1F : javaScale;
    }

    @WrapOperation(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;modifyInputSpeedForSquareMovement(Lnet/minecraft/world/phys/Vec2;)Lnet/minecraft/world/phys/Vec2;"))
    private Vec2 retainNativeNormalizedInput(final Vec2 input, final Operation<Vec2> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return original.call(input);
        }
        // Core translates the squared native modifier into USE_EFFECTS.
        // Native applies it after posture input and clears it after the frame.
        final ItemStack item = this.getUseItem();
        // A completion event can arrive after the local consumable counter expires.
        final boolean expiredConsumable = item.has(DataComponents.CONSUMABLE) && !item.useOnRelease() && this.getUseItemRemainingTicks() <= 0;
        this.viaFabricPlusBedrock$itemUseScale = this.isUsingItem() && !this.isPassenger() && !expiredConsumable
                ? item.getOrDefault(DataComponents.USE_EFFECTS, UseEffects.DEFAULT).speedMultiplier() : 1F;
        return input.scale(this.viaFabricPlusBedrock$itemUseScale);
    }

    @ModifyExpressionValue(method = "shouldStopSwimSprinting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;hasForwardImpulse()Z"))
    private boolean retainSprintUntilSwimmingStops(final boolean forward) {
        // Native checks the previous swimming state before updating this frame's pose.
        return forward || BedrockInputPermissions.isBedrockConnection();
    }

    @Inject(method = "applyInput", at = @At("RETURN"))
    private void updateSwimmingBeforeTravel(final CallbackInfo ci) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            final PlayerPosture.Space space = BedrockPlayerPosture.space(this);
            if (this.viaFabricPlusBedrock$wasSwimming && !space.standing()) {
                this.setSwimming(true);
            } else {
                super.updateSwimming();
            }
            final boolean breathingInAir = this.level().getBlockState(BlockPos.containing(this.getEyePosition())).isAir();
            if (!this.input.hasForwardImpulse()) {
                this.setSwimming(false);
            } else if (this.viaFabricPlusBedrock$wasSwimming && breathingInAir
                    && !BedrockFluidPhysics.canRemainSwimmingAtSurface(this.getLookAngle())
                    && space.standing()) {
                this.setSwimming(false);
            } else if (!this.viaFabricPlusBedrock$wasSwimming && this.isSwimming()) {
                final boolean airAboveBodyCenter = this.level().getBlockState(BedrockFluidPhysics.aboveBodyCenter(this.getBoundingBox())).isAir();
                if (!BedrockFluidPhysics.canStartSwimming(this.getLookAngle().y, breathingInAir, airAboveBodyCenter)) {
                    this.setSwimming(false);
                }
            }
            final var actor = BedrockActorState.state(this.getUUID());
            if (actor != null && actor.flags().contains(ActorFlags.CRAWLING) != this.viaFabricPlusBedrock$serverCrawling) {
                // Native posture evaluation starts from the actor's CRAWLING flag, which a server SetActorData overwrites.
                this.viaFabricPlusBedrock$serverCrawling = !this.viaFabricPlusBedrock$serverCrawling;
                this.viaFabricPlusBedrock$posture = new PlayerPosture(this.viaFabricPlusBedrock$posture.swimming(),
                        this.viaFabricPlusBedrock$serverCrawling, this.viaFabricPlusBedrock$posture.sneaking());
            }
            this.viaFabricPlusBedrock$posture = new PlayerPosture(this.isSwimming(),
                    this.viaFabricPlusBedrock$posture.crawling(), this.viaFabricPlusBedrock$posture.sneaking()).next(space,
                        new PlayerPosture.Input(this.input.keyPresses.shift(),
                            this.getAbilities().flying,
                            this.isPassenger() || this.isSpectator() || this.isFallFlying() || this.isAutoSpinAttack(),
                            this.isInWater(), this.xxa * this.xxa + this.zza * this.zza, true));
            this.setSwimming(this.viaFabricPlusBedrock$posture.swimming());
            this.setShiftKeyDown(this.viaFabricPlusBedrock$posture.sneaking());
            this.viaFabricPlusBedrock$escapeTowardsClosestSpace();
        }
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;addDeltaMovement(DDD)V"))
    private boolean replaceJavaVerticalFlightInput(final LocalPlayer player, final double x, final double y, final double z) {
        return !BedrockFlightPhysics.applies(player);
    }

    @WrapWithCondition(method = "onGameModeChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private boolean resetMotionOnlyForJavaGameModes(final LocalPlayer player, final Vec3 motion) {
        // Native mode events apply their own downward-motion boundary after the profile update.
        return !BedrockInputPermissions.isBedrockConnection();
    }

    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;aiStep()V"))
    private void applyNativeFlightInput(final CallbackInfo ci, @Share("startedInAir") final LocalBooleanRef startedInAir) {
        BedrockFlightPhysics.applyInput((LocalPlayer) (Object) this, startedInAir.get());
        // Native also ends a glide, at any glide age, once the previous move left the player in water or on the
        // ground. The landing frame still glides; the next frame moves with ground physics and reports the stop.
        if (BedrockInputPermissions.isBedrockConnection() && this.isFallFlying() && (this.isInWater() || this.onGround())) {
            this.viaFabricPlusBedrock$stopGlidingBeforeTravel();
        }
    }

    /**
     * Java reaches this call only on a jump press edge in the air. Native uses the same press to end a glide that has
     * lasted long enough, before this frame's travel; Java would only refuse to start another glide.
     */
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;tryToStartFallFlying()Z"))
    private boolean stopNativeGlideOnJumpPress(final LocalPlayer player, final Operation<Boolean> original) {
        if (BedrockInputPermissions.isBedrockConnection() && player.isFallFlying()) {
            if (BedrockGlideStop.stopsOnJumpPress(player.getFallFlyingTicks())) {
                this.viaFabricPlusBedrock$stopGlidingBeforeTravel();
            }
            return false;
        }
        return original.call(player);
    }

    @Unique
    private void viaFabricPlusBedrock$stopGlidingBeforeTravel() {
        // Java has no glide stop command. Core reports StopGliding for the completed frame that carries this stop.
        this.stopFallFlying();
        this.viaFabricPlusBedrock$stopGliding = true;
    }

    @Inject(method = "sendChanges", at = @At("RETURN"))
    private void sendBedrockPrediction(final CallbackInfo ci) {
        final LocalPlayer player = (LocalPlayer) (Object) this;
        if (!BedrockInputPermissions.isBedrockConnection() || !player.connection.hasClientLoaded()) {
            return;
        }
        final long frame = BedrockMovementEffects.completeFrame();
        BedrockPhysicalReplay.synchronizeCorrectedPosition(player);
        if (frame < 0 || !ClientPlayNetworking.canSend(PlayerPredictionPayload.TYPE)) {
            return;
        }
        this.viaFabricPlusBedrock$sendPrediction(player, frame);
        final var vehicle = BedrockVehiclePredictions.capture(player, frame);
        if (vehicle != null) {
            ClientPlayNetworking.send(new VehiclePredictionPayload(vehicle));
        }
    }

    @Unique
    private void viaFabricPlusBedrock$sendPrediction(final LocalPlayer player, final long frame) {
        final Vec3 motion = player.getDeltaMovement();
        ClientPlayNetworking.send(new PlayerPredictionPayload(new PlayerPrediction(frame,
                new Position3f((float) player.getX(), (float) player.getY(), (float) player.getZ()),
                new Position3f((float) motion.x, (float) motion.y, (float) motion.z),
                this.viaFabricPlusBedrock$posture, player.horizontalCollision, player.verticalCollision, this.viaFabricPlusBedrock$groundJump,
                this.viaFabricPlusBedrock$inputInWater, this.viaFabricPlusBedrock$itemUseScale, this.viaFabricPlusBedrock$serverCrawling,
                this.viaFabricPlusBedrock$stopGliding, BedrockPhysicalReplay.replayed(frame))));
    }

    @Shadow
    protected abstract boolean isSprintingPossible(final boolean allowedInShallowWater);

    @Redirect(method = {"shouldStopRunSprinting", "canStartSprinting"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSprintingPossible(Z)Z"))
    private boolean allowNonSwimWaterSprinting(final LocalPlayer instance, final boolean allowedInShallowWater) {
        return this.isSprintingPossible(allowedInShallowWater || BedrockInputPermissions.isBedrockConnection());
    }

    @ModifyExpressionValue(method = "shouldStopRunSprinting", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;horizontalCollision:Z"))
    private boolean stopSprintWhenTheWallHoldsTheMove(final boolean horizontalCollision) {
        return BedrockInputPermissions.isBedrockConnection() ? this.viaFabricPlusBedrock$sprintBlocked : horizontalCollision;
    }

    @ModifyExpressionValue(method = "shouldStopRunSprinting", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;minorHorizontalCollision:Z"))
    private boolean ignoreJavaMinorCollision(final boolean minorHorizontalCollision) {
        return !BedrockInputPermissions.isBedrockConnection() && minorHorizontalCollision;
    }

    @ModifyReturnValue(method = "shouldStopRunSprinting", at = @At("RETURN"))
    private boolean reportSprintRestartedAndStopped(final boolean stop) {
        // A sprint that aiStep started this tick never reaches sendIsSprintingIfNeeded. Native reports the
        // restart for the held key and the stop in the same input, every tick that the wall holds the player.
        final LocalPlayer player = (LocalPlayer) (Object) this;
        if (stop && !this.wasSprinting && BedrockInputPermissions.isBedrockConnection() && !PhysicalReplayContext.replaying()
                && player.connection.hasClientLoaded()) {
            player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
            player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
        }
        return stop;
    }

    @WrapMethod(method = "move")
    private void retainCompleteLocalWorldMovement(final MoverType type, final Vec3 motion, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(type, motion);
            return;
        }
        final double x = this.getX();
        final double z = this.getZ();
        BedrockPhysicalReplay.motion((LocalPlayer) (Object) this, () -> original.call(type, motion));
        if (type == MoverType.SELF) {
            final double dx = this.getX() - x;
            final double dz = this.getZ() - z;
            this.viaFabricPlusBedrock$sprintBlocked = BedrockSprintCollision.blocksSprint(motion.x, motion.z, dx, dz);
            // Keep Java's headroom, input and permission checks. Only defer an early sprint auto-jump.
            if (this.autoJumpTime > 0 && this.isSprinting() && this.onGround()) {
                final AABB probe = BedrockSprintCollision.autoJumpProbe(this.getBoundingBox(), dx, dz);
                if (!this.level().getBlockCollisions(this, probe).iterator().hasNext()) {
                    this.autoJumpTime = 0;
                }
            }
        }
    }

    @WrapMethod(method = "aiStep")
    private void useRecordedItemMovementState(final Operation<Void> original) {
        if (!PhysicalReplayContext.replaying()) {
            if (PhysicalReplayContext.recording()) {
                PhysicalReplayContext.recordItemUse((LocalPlayer) (Object) this,
                        new PhysicalItemUse(this.startedUsingItem, this.usingItemHand, this.useItemRemaining,
                                (byte) (this.entityData.get(DATA_LIVING_ENTITY_FLAGS) & 3), this.useItem));
                PhysicalReplayContext.recordFoodEligibility(this.getFoodData());
            }
            original.call();
            return;
        }
        final PhysicalItemUse historical = PhysicalReplayContext.itemUse((LocalPlayer) (Object) this);
        final boolean active = this.startedUsingItem;
        final InteractionHand hand = this.usingItemHand;
        final int remaining = this.useItemRemaining;
        final ItemStack item = this.useItem;
        final byte flags = (byte) (this.entityData.get(DATA_LIVING_ENTITY_FLAGS) & 3);
        this.startedUsingItem = historical.active();
        this.usingItemHand = historical.hand();
        this.useItemRemaining = historical.remaining();
        this.useItem = historical.item();
        this.entityData.set(DATA_LIVING_ENTITY_FLAGS, (byte) ((this.entityData.get(DATA_LIVING_ENTITY_FLAGS) & ~3) | historical.flags()));
        try {
            original.call();
        } finally {
            this.startedUsingItem = active;
            this.usingItemHand = hand;
            this.useItemRemaining = remaining;
            this.useItem = item;
            this.entityData.set(DATA_LIVING_ENTITY_FLAGS, (byte) ((this.entityData.get(DATA_LIVING_ENTITY_FLAGS) & ~3) | flags));
        }
    }

    @WrapMethod(method = "tick")
    private void replayOnlyPlayerPhysics(final Operation<Void> original) {
        this.viaFabricPlusBedrock$teleportTravel.runTick(() -> {
            if (PhysicalReplayContext.replaying()) {
                ((PhysicalStateAccess.Player) this).replayPlayerTick();
            } else {
                original.call();
            }
        });
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;aiStep()V"))
    private void retainPhysicalAiWithoutInventoryOrPickup(final LocalPlayer player, final Operation<Void> original) {
        if (PhysicalReplayContext.replaying()) {
            ((PhysicalStateAccess.Player) player).replayPlayerAiStep();
        } else {
            original.call(player);
        }
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;tick()V"))
    private void pollRecordedPhysicalInput(final ClientInput input, final Operation<Void> original) {
        PhysicalReplayContext.poll(input, () -> original.call(input));
    }

    // The press-edge branch is the third jumpRidingTicks write and the second jumpRidingScale write in aiStep.
    @WrapWithCondition(method = "aiStep", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;jumpRidingTicks:I", opcode = Opcodes.PUTFIELD, ordinal = 2), require = 1, allow = 1)
    private boolean keepNativeRidingJumpTicksOnPress(final LocalPlayer player, final int ticks) {
        return !BedrockHorseMovement.chargesFromCooldown(player.getVehicle());
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;jumpRidingScale:F", opcode = Opcodes.PUTFIELD, ordinal = 1), require = 1, allow = 1)
    private boolean keepNativeRidingJumpScaleOnPress(final LocalPlayer player, final float scale) {
        return !BedrockHorseMovement.chargesFromCooldown(player.getVehicle());
    }

    @Shadow
    protected abstract void sendRidingJump();

    @Shadow
    public abstract PlayerRideableJumping jumpableVehicle();

    @Override
    public void viaFabricPlusBedrock$stepRidingJumpBeforeVehicle(final boolean wasJumping) {
        // Native reads the rider's input before it moves the horse, so a released jump launches the horse on the same tick.
        // This is aiStep's riding jump block with the native charge rules of a client-predicted horse.
        this.viaFabricPlusBedrock$ridingJumpStepped = true;
        this.viaFabricPlusBedrock$wasJumping = wasJumping;
        final PlayerRideableJumping vehicle = this.jumpableVehicle();
        if (vehicle == null || vehicle.getJumpCooldown() != 0) {
            this.jumpRidingScale = 0F;
            return;
        }
        final BedrockHorseMovement.RidingJump jump = BedrockHorseMovement.stepRidingJump(this.jumpRidingTicks, this.jumpRidingScale,
                wasJumping, this.input.keyPresses.jump());
        this.jumpRidingTicks = jump.ticks();
        this.jumpRidingScale = jump.scale();
        if (jump.released()) {
            if (jump.power() >= 0) {
                vehicle.onPlayerJump(jump.power());
            }
            this.sendRidingJump();
        }
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Input;jump()Z", ordinal = 0), require = 1, allow = 1)
    private boolean keepJumpStateFromBeforeTheVehiclePoll(final boolean jumping) {
        return this.viaFabricPlusBedrock$ridingJumpStepped ? this.viaFabricPlusBedrock$wasJumping : jumping;
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;jumpableVehicle()Lnet/minecraft/world/entity/PlayerRideableJumping;", ordinal = 1), require = 1, allow = 1)
    private PlayerRideableJumping skipRidingJumpAlreadyStepped(final LocalPlayer player, final Operation<PlayerRideableJumping> original) {
        return this.viaFabricPlusBedrock$ridingJumpStepped ? null : original.call(player);
    }

    // Without a jumpable vehicle, aiStep's fifth jumpRidingScale write clears the charge.
    @WrapWithCondition(method = "aiStep", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;jumpRidingScale:F", opcode = Opcodes.PUTFIELD, ordinal = 4), require = 1, allow = 1)
    private boolean keepSteppedRidingJumpScale(final LocalPlayer player, final float scale) {
        return !this.viaFabricPlusBedrock$ridingJumpStepped;
    }

    @Inject(method = "aiStep", at = @At("RETURN"))
    private void finishSteppedRidingJump(final CallbackInfo ci) {
        this.viaFabricPlusBedrock$ridingJumpStepped = false;
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/PlayerRideableJumping;onPlayerJump(I)V"), require = 1, allow = 1)
    private boolean skipNativeRidingJumpDuringCooldown(final PlayerRideableJumping vehicle, final int power) {
        // Native requests a ridden jump only for a non-negative power; Java would turn it into a 0.4 jump.
        return power >= 0 || !BedrockHorseMovement.chargesFromCooldown(this.getVehicle());
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;handlePortalTransitionEffect(Z)V"))
    private boolean avoidReplayingPortalUi(final LocalPlayer player, final boolean active) {
        return !PhysicalReplayContext.replaying();
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;processPortalCooldown()V"))
    private boolean retainSinglePortalCooldownTick(final LocalPlayer player) {
        return !PhysicalReplayContext.replaying();
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;tickSpinningEffect()V"))
    private boolean avoidReplayingScreenRotation(final LocalPlayer player) {
        return !PhysicalReplayContext.replaying();
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/tutorial/Tutorial;onInput(Lnet/minecraft/client/player/ClientInput;)V"))
    private boolean avoidReplayingTutorialInput(final Tutorial tutorial, final ClientInput input) {
        return !PhysicalReplayContext.replaying();
    }

    @ModifyReturnValue(method = "isControlledCamera", at = @At("RETURN"))
    private boolean useHistoricalCameraOwnership(final boolean original) {
        return PhysicalReplayContext.replaying()
                ? PhysicalReplayContext.camera(Minecraft.getInstance().getCameraEntity()) == (Object) this : original;
    }

    @Override
    public void captureLocalPhysics(final PhysicalState.Builder state) {
        this.viaFabricPlusBedrock$teleportTravel.capture(state);
        state.capture(PhysicsField.PERMISSIONS, BedrockInputPermissions.current(), PhysicalReplayContext::restorePermissions);
        BedrockPlayerModes.capture((LocalPlayer) (Object) this, state);
        BedrockPlayerModes.captureAbility((LocalPlayer) (Object) this, state, PhysicsField.GAME_MODE,
                Minecraft.getInstance().gameMode.getPlayerMode(), PhysicalReplayContext::restoreGameMode);
        state.capture(PhysicsField.INPUT, PhysicalInput.capture(this.input), value -> value.restore(this.input));
        state.capture(PhysicsField.POSTURE, this.viaFabricPlusBedrock$posture, value -> this.viaFabricPlusBedrock$posture = value);
        state.capture(PhysicsField.SERVER_CRAWLING, this.viaFabricPlusBedrock$serverCrawling, value -> this.viaFabricPlusBedrock$serverCrawling = value);
        state.capture(PhysicsField.WAS_SWIMMING, this.viaFabricPlusBedrock$wasSwimming, value -> this.viaFabricPlusBedrock$wasSwimming = value);
        state.capture(PhysicsField.INPUT_IN_WATER, this.viaFabricPlusBedrock$inputInWater, value -> this.viaFabricPlusBedrock$inputInWater = value);
        state.capture(PhysicsField.GROUND_JUMP, this.viaFabricPlusBedrock$groundJump, value -> this.viaFabricPlusBedrock$groundJump = value);
        state.capture(PhysicsField.STOP_GLIDING, this.viaFabricPlusBedrock$stopGliding, value -> this.viaFabricPlusBedrock$stopGliding = value);
        state.capture(PhysicsField.SNEAKING_INPUT, this.viaFabricPlusBedrock$sneakingInput.snapshot(), this.viaFabricPlusBedrock$sneakingInput::restore);
        state.capture(PhysicsField.SNEAKING_SCALE, this.viaFabricPlusBedrock$sneakingScale, value -> this.viaFabricPlusBedrock$sneakingScale = value);
        state.capture(PhysicsField.ITEM_USE_SCALE, this.viaFabricPlusBedrock$itemUseScale, value -> this.viaFabricPlusBedrock$itemUseScale = value);
        state.capture(PhysicsField.CROUCHING, this.crouching, value -> this.crouching = value);
        state.capture(PhysicsField.SPRINT_TRIGGER_TIME, this.sprintTriggerTime, value -> this.sprintTriggerTime = value);
        state.capture(PhysicsField.SPRINT_BLOCKED, this.viaFabricPlusBedrock$sprintBlocked, value -> this.viaFabricPlusBedrock$sprintBlocked = value);
        state.capture(PhysicsField.JUMP_RIDING_TICKS, this.jumpRidingTicks, value -> this.jumpRidingTicks = value);
        state.capture(PhysicsField.JUMP_RIDING_SCALE, this.jumpRidingScale, value -> this.jumpRidingScale = value);
        state.capture(PhysicsField.AUTO_JUMP_ENABLED, this.autoJumpEnabled, value -> this.autoJumpEnabled = value);
        state.capture(PhysicsField.AUTO_JUMP_TIME, this.autoJumpTime, value -> this.autoJumpTime = value);
        state.capture(PhysicsField.WAS_FALL_FLYING, this.wasFallFlying, value -> this.wasFallFlying = value);
        state.capture(PhysicsField.SCAFFOLDING_JUMP_TICKS, this.viaFabricPlusBedrock$scaffoldingJumpTicks, value -> this.viaFabricPlusBedrock$scaffoldingJumpTicks = value);
    }

    private enum PhysicsField {
        PERMISSIONS, GAME_MODE, INPUT, POSTURE, SERVER_CRAWLING, WAS_SWIMMING, INPUT_IN_WATER, GROUND_JUMP, STOP_GLIDING, SNEAKING_INPUT, SNEAKING_SCALE, ITEM_USE_SCALE,
        CROUCHING, SPRINT_TRIGGER_TIME, SPRINT_BLOCKED, JUMP_RIDING_TICKS, JUMP_RIDING_SCALE, AUTO_JUMP_ENABLED, AUTO_JUMP_TIME, WAS_FALL_FLYING,
        SCAFFOLDING_JUMP_TICKS
    }

}
