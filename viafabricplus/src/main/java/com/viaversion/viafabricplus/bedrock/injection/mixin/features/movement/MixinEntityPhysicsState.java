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

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.input.BedrockPhysicalReplay;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.MoverType;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalBoundingBox;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Optional;
import java.util.List;
import java.util.ArrayDeque;
import java.util.Objects;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import com.google.common.collect.ImmutableList;

@Mixin(Entity.class)
public abstract class MixinEntityPhysicsState implements PhysicalStateAccess.Base {

    @Shadow
    private double xo;
    @Shadow
    private double yo;
    @Shadow
    private double zo;
    @Shadow
    private double xOld;
    @Shadow
    private double yOld;
    @Shadow
    private double zOld;
    @Shadow
    private float yRotO;
    @Shadow
    private float xRotO;
    @Shadow
    private boolean horizontalCollision;
    @Shadow
    private boolean verticalCollision;
    @Shadow
    private boolean verticalCollisionBelow;
    @Shadow
    private boolean minorHorizontalCollision;
    @Shadow
    private Vec3 stuckSpeedMultiplier;
    @Shadow
    private float moveDist;
    @Shadow
    private float flyDist;
    @Shadow
    private double fallDistance;
    @Shadow
    private float nextStep;
    @Shadow
    private boolean noPhysics;
    @Shadow
    private int tickCount;
    @Shadow
    private int remainingFireTicks;
    @Shadow
    private boolean firstTick;
    @Shadow
    private int boardingCooldown;
    @Shadow
    private long pistonDeltasGameTime;
    @Shadow
    private EntityDimensions dimensions;
    @Shadow
    private float eyeHeight;
    @Shadow
    private boolean isInPowderSnow;
    @Shadow
    private boolean wasInPowderSnow;
    @Shadow
    private Optional<BlockPos> mainSupportingBlockPos;
    @Shadow
    private boolean onGroundNoBlocks;
    @Shadow
    private Vec3 lastKnownSpeed;
    @Shadow
    private Vec3 lastKnownPosition;
    @Shadow
    private BlockState inBlockState;
    @Shadow
    private int invulnerableTime;
    @Shadow
    @Final
    private ArrayDeque<Entity.Movement> movementThisTick;
    @Shadow
    @Final
    private List<Entity.Movement> finalMovementsThisTick;
    @Shadow
    @Final
    private LongSet visitedBlocks;
    @Shadow
    private Entity vehicle;
    @Shadow
    private ImmutableList<Entity> passengers;
    @Shadow
    @Final
    private double[] pistonDeltas;
    @Shadow
    @Final
    private EntityFluidInteraction fluidInteraction;

    @Shadow
    protected abstract boolean getSharedFlag(int flag);

    @Shadow
    protected abstract void setSharedFlag(int flag, boolean value);

    @Override
    public void applyMovementFlags(final boolean sneaking, final boolean sprinting, final boolean swimming, final boolean gliding) {
        // Match a shared flags packet without modifying the sprint speed attribute.
        this.setSharedFlag(1, sneaking);
        this.setSharedFlag(3, sprinting);
        this.setSharedFlag(4, swimming);
        this.setSharedFlag(7, gliding);
    }

    @Override
    public void captureBasePhysics(final PhysicalState.Builder state) {
        final Entity entity = (Entity) (Object) this;
        state.snapshotLate(Field.INVULNERABLE_TIME, this.invulnerableTime, value -> this.invulnerableTime = value);
        state.capture(Field.AIR, entity.getAirSupply(), entity::setAirSupply);
        state.capture(Field.FROZEN, entity.getTicksFrozen(), entity::setTicksFrozen);
        state.capture(Field.MOVEMENT_TRACE, List.copyOf(this.movementThisTick), value -> {
            this.movementThisTick.clear();
            this.movementThisTick.addAll(value);
        });
        state.capture(Field.FINAL_MOVEMENTS, List.copyOf(this.finalMovementsThisTick), value -> {
            this.finalMovementsThisTick.clear();
            this.finalMovementsThisTick.addAll(value);
        });
        state.capture(Field.VISITED_BLOCKS, this.visitedBlocks, value -> {
            this.visitedBlocks.clear();
            this.visitedBlocks.addAll(value);
        }, LongOpenHashSet::new, Objects::equals);
        this.captureRelationships(state);
        state.capture(Field.POSE, entity.getPose(), entity::setPose);
        state.capture(Field.SHIFT, entity.isShiftKeyDown(), entity::setShiftKeyDown);
        state.capture(Field.SPRINT, entity.isSprinting(), entity::setSprinting);
        state.capture(Field.SWIMMING, entity.isSwimming(), entity::setSwimming);
        state.capture(Field.FALL_FLYING, this.getSharedFlag(7), value -> this.setSharedFlag(7, value));
        state.capture(Field.NO_GRAVITY, entity.isNoGravity(), entity::setNoGravity);
        state.snapshotLate(Field.POSITION, entity.position(), entity::setPos);
        state.snapshotLate(Field.MOTION, entity.getDeltaMovement(), entity::setDeltaMovement);
        state.captureLate(Field.Y_ROT, entity.getYRot(), entity::setYRot);
        state.captureLate(Field.X_ROT, entity.getXRot(), entity::setXRot);
        state.snapshotLate(Field.ON_GROUND, entity.onGround(), entity::setOnGround);
        state.snapshotLate(Field.PISTON_X, this.pistonDeltas[0], value -> this.pistonDeltas[0] = value);
        state.snapshotLate(Field.PISTON_Y, this.pistonDeltas[1], value -> this.pistonDeltas[1] = value);
        state.snapshotLate(Field.PISTON_Z, this.pistonDeltas[2], value -> this.pistonDeltas[2] = value);
        state.snapshotLate(Field.XO, this.xo, value -> this.xo = value);
        state.snapshotLate(Field.YO, this.yo, value -> this.yo = value);
        state.snapshotLate(Field.ZO, this.zo, value -> this.zo = value);
        state.snapshotLate(Field.X_OLD, this.xOld, value -> this.xOld = value);
        state.snapshotLate(Field.Y_OLD, this.yOld, value -> this.yOld = value);
        state.snapshotLate(Field.Z_OLD, this.zOld, value -> this.zOld = value);
        state.snapshotLate(Field.Y_ROT_O, this.yRotO, value -> this.yRotO = value);
        state.snapshotLate(Field.X_ROT_O, this.xRotO, value -> this.xRotO = value);
        state.snapshotLate(Field.HORIZONTAL_COLLISION, this.horizontalCollision, value -> this.horizontalCollision = value);
        state.snapshotLate(Field.VERTICAL_COLLISION, this.verticalCollision, value -> this.verticalCollision = value);
        state.snapshotLate(Field.VERTICAL_COLLISION_BELOW, this.verticalCollisionBelow, value -> this.verticalCollisionBelow = value);
        state.snapshotLate(Field.MINOR_HORIZONTAL_COLLISION, this.minorHorizontalCollision, value -> this.minorHorizontalCollision = value);
        state.snapshotLate(Field.STUCK_SPEED_MULTIPLIER, this.stuckSpeedMultiplier, value -> this.stuckSpeedMultiplier = value);
        state.snapshotLate(Field.MOVE_DIST, this.moveDist, value -> this.moveDist = value);
        state.snapshotLate(Field.FLY_DIST, this.flyDist, value -> this.flyDist = value);
        state.snapshotLate(Field.FALL_DISTANCE, this.fallDistance, value -> this.fallDistance = value);
        state.snapshotLate(Field.NEXT_STEP, this.nextStep, value -> this.nextStep = value);
        state.snapshotLate(Field.NO_PHYSICS, this.noPhysics, value -> this.noPhysics = value);
        state.snapshotLate(Field.TICK_COUNT, this.tickCount, value -> this.tickCount = value);
        state.capture(Field.REMAINING_FIRE_TICKS, this.remainingFireTicks, value -> this.remainingFireTicks = value);
        state.snapshotLate(Field.FIRST_TICK, this.firstTick, value -> this.firstTick = value);
        state.snapshotLate(Field.BOARDING_COOLDOWN, this.boardingCooldown, value -> this.boardingCooldown = value);
        state.snapshotLate(Field.PISTON_DELTAS_GAME_TIME, this.pistonDeltasGameTime, value -> this.pistonDeltasGameTime = value);
        state.captureLate(Field.DIMENSIONS, this.dimensions, value -> this.dimensions = value);
        state.captureLate(Field.EYE_HEIGHT, this.eyeHeight, value -> this.eyeHeight = value);
        state.capture(Field.IS_IN_POWDER_SNOW, this.isInPowderSnow, value -> this.isInPowderSnow = value);
        state.capture(Field.WAS_IN_POWDER_SNOW, this.wasInPowderSnow, value -> this.wasInPowderSnow = value);
        state.snapshotLate(Field.MAIN_SUPPORTING_BLOCK_POS, this.mainSupportingBlockPos, value -> this.mainSupportingBlockPos = value);
        state.snapshotLate(Field.ON_GROUND_NO_BLOCKS, this.onGroundNoBlocks, value -> this.onGroundNoBlocks = value);
        state.snapshotLate(Field.LAST_KNOWN_SPEED, this.lastKnownSpeed, value -> this.lastKnownSpeed = value);
        state.snapshotLate(Field.LAST_KNOWN_POSITION, this.lastKnownPosition, value -> this.lastKnownPosition = value);
        state.snapshotLate(Field.IN_BLOCK_STATE, this.inBlockState, value -> this.inBlockState = value);
        ((PhysicalStateAccess.Fluid) this.fluidInteraction).captureFluidPhysics(state);
        // Pose and position restoration can rebuild the box. Preserve its independently captured value last.
        state.captureLate(Field.BOX, new PhysicalBoundingBox(entity.getBoundingBox(), entity.position()),
                value -> entity.setBoundingBox(value.bounds()),
                (_, next) -> entity.setBoundingBox(next.at(entity.position())));
    }

    @Override
    public void captureRelationships(final PhysicalState.Builder state) {
        state.snapshot(Field.VEHICLE, this.vehicle, value -> this.vehicle = value);
        state.snapshot(Field.PASSENGERS, List.copyOf(this.passengers), value -> this.passengers = ImmutableList.copyOf(value));
    }

    @WrapMethod(method = "stopRiding")
    private void journalLocalDismount(final Operation<Void> original) {
        BedrockPhysicalReplay.dismount((Entity) (Object) this, original::call);
    }

    @Inject(method = "handlePortal", at = @At("HEAD"), cancellable = true)
    private void retainSinglePortalTick(final CallbackInfo ci) {
        if (PhysicalReplayContext.replaying()) {
            ci.cancel();
        }
    }

    @WrapMethod(method = "push(DDD)V")
    private void journalExternalPush(final double x, final double y, final double z, final Operation<Void> original) {
        BedrockPhysicalReplay.motion((Entity) (Object) this, () -> original.call(x, y, z));
    }

    @WrapMethod(method = "addDeltaMovement")
    private void journalExternalImpulse(final Vec3 impulse, final Operation<Void> original) {
        BedrockPhysicalReplay.motion((Entity) (Object) this, () -> original.call(impulse));
    }

    @WrapMethod(method = "lerpMotion")
    private void journalAuthoritativeMotion(final Vec3 motion, final Operation<Void> original) {
        BedrockPhysicalReplay.motion((Entity) (Object) this, () -> original.call(motion));
    }

    @WrapMethod(method = "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V")
    private void journalExplicitMotion(final Vec3 motion, final Operation<Void> original) {
        BedrockPhysicalReplay.motion((Entity) (Object) this, () -> original.call(motion));
    }

    @WrapMethod(method = "move")
    private void journalWorldMovement(final MoverType type, final Vec3 motion, final Operation<Void> original) {
        BedrockPhysicalReplay.motion((Entity) (Object) this, () -> original.call(type, motion));
    }

    private enum Field {
        INVULNERABLE_TIME, AIR, FROZEN, MOVEMENT_TRACE, FINAL_MOVEMENTS, VISITED_BLOCKS, VEHICLE, PASSENGERS, POSITION, MOTION, Y_ROT, X_ROT, ON_GROUND, NO_GRAVITY, POSE, SHIFT, SPRINT, SWIMMING, FALL_FLYING, PISTON_X, PISTON_Y, PISTON_Z, XO, YO, ZO, X_OLD, Y_OLD, Z_OLD, Y_ROT_O, X_ROT_O, HORIZONTAL_COLLISION, VERTICAL_COLLISION, VERTICAL_COLLISION_BELOW, MINOR_HORIZONTAL_COLLISION, STUCK_SPEED_MULTIPLIER, MOVE_DIST, FLY_DIST, FALL_DISTANCE, NEXT_STEP, NO_PHYSICS, TICK_COUNT, REMAINING_FIRE_TICKS, FIRST_TICK, BOARDING_COOLDOWN, PISTON_DELTAS_GAME_TIME, DIMENSIONS, EYE_HEIGHT, IS_IN_POWDER_SNOW, WAS_IN_POWDER_SNOW, MAIN_SUPPORTING_BLOCK_POS, ON_GROUND_NO_BLOCKS, LAST_KNOWN_SPEED, LAST_KNOWN_POSITION, IN_BLOCK_STATE, BOX
    }

}
