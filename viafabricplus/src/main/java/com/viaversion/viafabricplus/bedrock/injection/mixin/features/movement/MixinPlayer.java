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

import net.pistonmaster.stackanvil.movement.MotionVector;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockMovementEffects;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockFlightMotion;
import com.viaversion.viafabricplus.bedrock.movement.BedrockAirMovement;
import com.viaversion.viafabricplus.bedrock.movement.BedrockCollisionContacts;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalCollisions;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import com.viaversion.viafabricplus.bedrock.movement.BedrockFlightPhysics;
import net.pistonmaster.stackanvil.movement.FlightMovement;
import org.spongepowered.asm.mixin.Unique;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockPlayerModes;
import com.viaversion.viafabricplus.bedrock.movement.BedrockFluidPhysics;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockPlayerPosture;
import com.viaversion.viafabricplus.bedrock.movement.BedrockPlayerPosture;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class MixinPlayer extends Avatar implements IBedrockFlightMotion, PhysicalStateAccess.Player {

    @Unique
    private Vec3 viaFabricPlusBedrock$flightMotion;
    @Unique
    private float viaFabricPlusBedrock$flightFriction;
    @Unique
    private float viaFabricPlusBedrock$flightInputX;
    @Unique
    private float viaFabricPlusBedrock$flightInputZ;
    @Unique
    private boolean viaFabricPlusBedrock$flightInputPrepared;
    @Unique
    private boolean viaFabricPlusBedrock$flightStartedInAir;
    @Shadow
    protected int jumpTriggerTime;
    @Shadow
    protected boolean wasUnderwater;

    protected MixinPlayer(final EntityType<? extends LivingEntity> type, final Level level) {
        super(type, level);
    }

    @WrapOperation(method = "hasEnoughFoodToDoExhaustiveManoeuvres", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;hasEnoughFood()Z"))
    private boolean retainHistoricalFoodEligibility(final FoodData food, final Operation<Boolean> original) {
        final boolean live = original.call(food);
        return (Object) this instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()
                ? PhysicalReplayContext.foodEligibility(food, live) : live;
    }

    @WrapWithCondition(method = "handleEntityEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;completeUsingItem()V"))
    private boolean retainLocalUseAcrossServerAcknowledgment(final Player player) {
        // Native ActorUseItem is a notification. A delayed acknowledgment must not complete a newer cycle.
        return !(player instanceof LocalPlayer) || !BedrockInputPermissions.isBedrockConnection();
    }

    @Override
    public void viaFabricPlusBedrock$prepareFlightInput(final float inputX, final float inputZ, final boolean startedInAir) {
        this.viaFabricPlusBedrock$flightInputX = inputX;
        this.viaFabricPlusBedrock$flightInputZ = inputZ;
        this.viaFabricPlusBedrock$flightInputPrepared = true;
        this.viaFabricPlusBedrock$flightStartedInAir = startedInAir;
    }

    @Override
    public void viaFabricPlusBedrock$captureFlightMotion(final Vec3 motion, final float friction) {
        this.viaFabricPlusBedrock$flightMotion = motion;
        this.viaFabricPlusBedrock$flightFriction = friction;
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void beginNativeTravel(final Vec3 input, final CallbackInfo ci) {
        this.viaFabricPlusBedrock$flightMotion = null;
        if ((Object) this instanceof LocalPlayer player && BedrockInputPermissions.isBedrockConnection()
                && BedrockPlayerModes.holdIfImmobile(player)) {
            ci.cancel();
        }
    }

    @ModifyReturnValue(method = "getDesiredPose", at = @At("RETURN"))
    private Pose retainNativeCrawlingPose(final Pose desiredPose) {
        if (!((Object) this instanceof LocalPlayer) || !BedrockInputPermissions.isBedrockConnection()
                || (desiredPose != Pose.STANDING && desiredPose != Pose.CROUCHING)) {
            return desiredPose;
        }
        return ((IBedrockPlayerPosture) this).viaFabricPlusBedrock$posture().crawling() ? Pose.SWIMMING : desiredPose;
    }

    @ModifyReturnValue(method = "isSwimming", at = @At("RETURN"), require = 1, allow = 1)
    private boolean retainSwimmingWhileFlying(final boolean swimming) {
        return BedrockFlightPhysics.retainSwimming((Player) (Object) this, swimming, super.isSwimming());
    }

    @Shadow
    protected abstract boolean isStayingOnGroundSurface();

    @Inject(method = "maybeBackOffFromEdge", at = @At("HEAD"), cancellable = true)
    private void useNativeSneakSupport(final Vec3 delta, final MoverType type, final CallbackInfoReturnable<Vec3> cir) {
        if (!((Object) this instanceof LocalPlayer player) || !BedrockAirMovement.applies(player)) {
            return;
        }
        // Native SneakMovementSystem needs ground membership and sneak input; it has no fall-distance window.
        final boolean admitted = !(delta.y > 0D) && (type == MoverType.SELF || type == MoverType.PLAYER)
                && this.isStayingOnGroundSurface() && this.onGround();
        if (PhysicalCollisions.sneakSupport(player, admitted)) {
            cir.setReturnValue(delta);
        }
    }

    @Inject(method = "canFallAtLeast", at = @At("HEAD"), cancellable = true)
    private void useNativeEdgeContacts(final double x, final double z, final double distance, final CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()) {
            cir.setReturnValue(BedrockCollisionContacts.canFallAtLeast((Player) (Object) this, x, z, distance));
        }
    }

    @Shadow
    protected abstract boolean canPlayerFitWithinBlocksAndEntitiesWhen(Pose pose);

    @Redirect(method = "updatePlayerPose", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;canPlayerFitWithinBlocksAndEntitiesWhen(Lnet/minecraft/world/entity/Pose;)Z"))
    private boolean useNativePostureSpace(final Player player, final Pose pose) {
        return player instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()
                && (pose == Pose.STANDING || pose == Pose.CROUCHING || pose == Pose.SWIMMING)
                ? BedrockPlayerPosture.fits(player, pose) : this.canPlayerFitWithinBlocksAndEntitiesWhen(pose);
    }

    @Redirect(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;"))
    private BlockPos modifyWaterAbovePosition(final double x, final double y, final double z) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            return BlockPos.containing(x, y - 0.9, z);
        } else {
            return BlockPos.containing(x, y, z);
        }
    }

    @WrapWithCondition(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;addDeltaMovement(DDD)V", ordinal = 0))
    private boolean preventSwimmingMotionWhenJumping(final Player instance, final double x, final double y, final double z) {
        return !BedrockInputPermissions.isBedrockConnection() || !BedrockFlightPhysics.isJumping(instance);
    }

    @Inject(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getAbilities()Lnet/minecraft/world/entity/player/Abilities;"))
    private void suppressLiquidJumpDuringSwimmingTransition(final Vec3 input, final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection() || !this.isInWater() || !BedrockFlightPhysics.isJumping((Player) (Object) this)) {
            return;
        }
        final boolean headInWater = BedrockFluidPhysics.isHeadInWater(this.level(), this.getEyePosition());
        if (BedrockFluidPhysics.shouldSuppressLiquidJump(this.getSwimAmount(1F), this.isSwimming(), headInWater)) {
            this.setDeltaMovement(this.getDeltaMovement().x(), 0, this.getDeltaMovement().z());
        }
    }

    @Redirect(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSwimming()Z"))
    private boolean preventSwimmingResurface(final Player instance) {
        if (!BedrockInputPermissions.isBedrockConnection() || !instance.isSwimming()) {
            return instance.isSwimming();
        }

        // Native swimming control requires WasInWater; an airborne swimming pose retains its momentum.
        if (!instance.isInWater()) {
            return false;
        }
        if (instance instanceof LocalPlayer player && BedrockFlightPhysics.applies(player)) {
            // VerticalFlySpeedControl precedes JumpInput and SwimControl in the native category executor.
            BedrockFlightPhysics.applySwimmingControl(player);
            return false;
        }
        if (instance.getAbilities().flying || instance.isJumping()) {
            return true;
        }
        final boolean breathingInLiquid = this.level().getBlockState(BlockPos.containing(this.getEyePosition())).liquid();
        if (BedrockFluidPhysics.shouldCapSwimming(this.getLookAngle().y, breathingInLiquid)) {
            instance.setDeltaMovement(instance.getDeltaMovement().x(), 0, instance.getDeltaMovement().z());
            return false;
        }

        return true;
    }

    @Redirect(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", ordinal = 0))
    private void finishNativeFlightMovement(final Player instance, final Vec3 movement) {
        if (instance instanceof LocalPlayer player && BedrockFlightPhysics.applies(player)
                && this.viaFabricPlusBedrock$flightMotion != null && this.viaFabricPlusBedrock$flightInputPrepared) {
            final Vec3 motion = this.viaFabricPlusBedrock$flightMotion;
            final MotionVector result = FlightMovement.finish(new MotionVector((float) motion.x, (float) motion.y, (float) motion.z),
                    this.viaFabricPlusBedrock$flightFriction, this.viaFabricPlusBedrock$flightInputX, this.viaFabricPlusBedrock$flightInputZ,
                    BedrockMovementEffects.flightContext(player.getId()));
            final float vertical = BedrockFlightPhysics.verticalVelocity((float) motion.y, result.y(),
                    this.viaFabricPlusBedrock$flightStartedInAir, player.getGravity());
            instance.setDeltaMovement(result.x(), vertical, result.z());
        } else {
            instance.setDeltaMovement(movement);
        }
        this.viaFabricPlusBedrock$flightInputPrepared = false;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSpectator()Z", ordinal = 0))
    private boolean nativeNoClip(final boolean spectator) {
        return BedrockPlayerModes.noClip((Player) (Object) this, spectator);
    }

    @ModifyReturnValue(method = "getDimensionChangingDelay", at = @At("RETURN"))
    private int nativePortalDuration(final int delay) {
        return BedrockPlayerModes.portalDuration((Player) (Object) this, delay);
    }

    @Shadow
    protected abstract boolean updateIsUnderwater();

    @Shadow
    protected abstract void updatePlayerPose();

    @Override
    public void replayPlayerTick() {
        final Player player = (Player) (Object) this;
        this.noPhysics = BedrockPlayerModes.noClip(player, player.isSpectator());
        if (player.isSpectator() || this.isPassenger()) {
            this.setOnGround(false);
        }
        this.updateIsUnderwater();
        super.tick();
        final double x = Math.clamp(this.getX(), -2.9999999E7, 2.9999999E7);
        final double z = Math.clamp(this.getZ(), -2.9999999E7, 2.9999999E7);
        if (x != this.getX() || z != this.getZ()) {
            this.setPos(x, this.getY(), z);
        }
        this.updatePlayerPose();
    }

    @Override
    public void replayPlayerAiStep() {
        if (this.jumpTriggerTime > 0) {
            this.jumpTriggerTime--;
        }
        if (((Player) (Object) this).getAbilities().flying && !this.isPassenger()) {
            this.resetFallDistance();
        }
        super.aiStep();
        this.yHeadRot = this.getYRot();
        this.setSpeed((float) this.getAttributeValue(Attributes.MOVEMENT_SPEED));
    }

    @Override
    public void capturePlayerPhysics(final PhysicalState.Builder state) {
        final Player player = (Player) (Object) this;
        final var abilities = player.getAbilities();
        BedrockPlayerModes.captureAbility(player, state, PhysicsField.FLYING, abilities.flying, value -> abilities.flying = value);
        BedrockPlayerModes.captureAbility(player, state, PhysicsField.MAY_FLY, abilities.mayfly, value -> abilities.mayfly = value);
        BedrockPlayerModes.captureAbility(player, state, PhysicsField.INVULNERABLE, abilities.invulnerable, value -> abilities.invulnerable = value);
        BedrockPlayerModes.captureAbility(player, state, PhysicsField.INSTANT_BUILD, abilities.instabuild, value -> abilities.instabuild = value);
        BedrockPlayerModes.captureAbility(player, state, PhysicsField.MAY_BUILD, abilities.mayBuild, value -> abilities.mayBuild = value);
        BedrockPlayerModes.captureAbility(player, state, PhysicsField.FLYING_SPEED, abilities.getFlyingSpeed(), abilities::setFlyingSpeed);
        BedrockPlayerModes.captureAbility(player, state, PhysicsField.WALKING_SPEED, abilities.getWalkingSpeed(), abilities::setWalkingSpeed);
        state.capture(PhysicsField.JUMP_TRIGGER, this.jumpTriggerTime, value -> this.jumpTriggerTime = value);
        state.capture(PhysicsField.WAS_UNDERWATER, this.wasUnderwater, value -> this.wasUnderwater = value);
        state.capture(PhysicsField.FLIGHT_MOTION, this.viaFabricPlusBedrock$flightMotion, value -> this.viaFabricPlusBedrock$flightMotion = value);
        state.capture(PhysicsField.FLIGHT_FRICTION, this.viaFabricPlusBedrock$flightFriction, value -> this.viaFabricPlusBedrock$flightFriction = value);
        state.capture(PhysicsField.FLIGHT_INPUT_X, this.viaFabricPlusBedrock$flightInputX, value -> this.viaFabricPlusBedrock$flightInputX = value);
        state.capture(PhysicsField.FLIGHT_INPUT_Z, this.viaFabricPlusBedrock$flightInputZ, value -> this.viaFabricPlusBedrock$flightInputZ = value);
        state.capture(PhysicsField.FLIGHT_STARTED_IN_AIR, this.viaFabricPlusBedrock$flightStartedInAir, value -> this.viaFabricPlusBedrock$flightStartedInAir = value);
        state.capture(PhysicsField.FLIGHT_PREPARED, this.viaFabricPlusBedrock$flightInputPrepared, value -> this.viaFabricPlusBedrock$flightInputPrepared = value);
    }

    private enum PhysicsField {
        FLYING, MAY_FLY, INVULNERABLE, INSTANT_BUILD, MAY_BUILD, FLYING_SPEED, WALKING_SPEED,
        JUMP_TRIGGER, WAS_UNDERWATER, FLIGHT_MOTION, FLIGHT_FRICTION, FLIGHT_INPUT_X, FLIGHT_INPUT_Z, FLIGHT_STARTED_IN_AIR, FLIGHT_PREPARED
    }

}
