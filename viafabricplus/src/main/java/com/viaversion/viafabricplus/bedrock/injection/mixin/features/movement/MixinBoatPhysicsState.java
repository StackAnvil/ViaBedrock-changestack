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
import com.viaversion.viafabricplus.bedrock.input.BedrockBoatInput;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
public abstract class MixinBoatPhysicsState implements PhysicalStateAccess.Boat {

    @Shadow
    @Final
    private static EntityDataAccessor<Boolean> DATA_ID_PADDLE_LEFT;
    @Shadow
    @Final
    private static EntityDataAccessor<Boolean> DATA_ID_PADDLE_RIGHT;
    @Shadow
    @Final
    private static EntityDataAccessor<Integer> DATA_ID_BUBBLE_TIME;

    @Shadow
    private float outOfControlTicks;
    @Shadow
    private float deltaRotation;
    @Shadow
    private boolean inputLeft;
    @Shadow
    private boolean inputRight;
    @Shadow
    private boolean inputUp;
    @Shadow
    private boolean inputDown;
    @Shadow
    private double waterLevel;
    @Shadow
    private float landFriction;
    @Shadow
    private AbstractBoat.Status status;
    @Shadow
    private AbstractBoat.Status oldStatus;
    @Shadow
    private double lastYd;
    @Shadow
    private boolean isAboveBubbleColumn;
    @Shadow
    private boolean bubbleColumnDirectionIsDown;
    @Shadow
    private float bubbleMultiplier;
    @Shadow
    private float bubbleAngle;
    @Shadow
    private float bubbleAngleO;
    @Shadow
    @Final
    private float[] paddlePositions;
    @Unique
    private float viaFabricPlusBedrock$javaSlip;
    /** The native slip for this tick, 1 without ground contact, or NaN while Java boat physics apply. */
    @Unique
    private float viaFabricPlusBedrock$landSlip = Float.NaN;
    @Unique
    private boolean viaFabricPlusBedrock$airborne;
    @Unique
    private int viaFabricPlusBedrock$strokeTick = -1;

    @Inject(method = "tick", at = @At("HEAD"))
    private void gatherPassengerInputBeforeVehicleMovement(final CallbackInfo ci) {
        BedrockBoatInput.beforeTick((AbstractBoat) (Object) this);
    }

    @ModifyExpressionValue(method = "floatBoat", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;landFriction:F", ordinal = 0))
    private float rememberJavaSlip(final float slip) {
        this.viaFabricPlusBedrock$javaSlip = slip;
        return slip;
    }

    @Inject(method = "floatBoat", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;setDeltaMovement(DDD)V", ordinal = 0, shift = At.Shift.AFTER))
    private void applyNativeFriction(final CallbackInfo ci) {
        final AbstractBoat boat = (AbstractBoat) (Object) this;
        final boolean land = this.status == AbstractBoat.Status.ON_LAND;
        final boolean water = this.status == AbstractBoat.Status.IN_WATER;
        if (!land && !water && this.status != AbstractBoat.Status.IN_AIR || !BedrockBoatInput.nativeLandPhysics(boat)) {
            this.viaFabricPlusBedrock$landSlip = Float.NaN;
            return;
        }
        this.viaFabricPlusBedrock$airborne = !water && !boat.onGround();
        if (water) {
            this.viaFabricPlusBedrock$landSlip = BedrockBoatInput.NATIVE_WATER_SLIP;
        } else {
            this.viaFabricPlusBedrock$landSlip = this.viaFabricPlusBedrock$airborne ? 1F : BedrockBoatInput.nativeSlip(boat.level().getBlockState(BedrockBoatInput.below(boat)));
        }
        final float friction = BedrockBoatInput.nativeFriction(land ? this.viaFabricPlusBedrock$javaSlip : BedrockBoatInput.JAVA_AIR_FRICTION, this.viaFabricPlusBedrock$landSlip);
        final var motion = boat.getDeltaMovement();
        // Java's buoyancy keeps the vertical motion on water.
        boat.setDeltaMovement(motion.x * friction, water ? motion.y : BedrockBoatInput.nativeFall(motion.y), motion.z * friction);
        this.deltaRotation *= friction;
    }

    @Inject(method = "controlBoat", at = @At("HEAD"))
    private void countNativeStrokes(final CallbackInfo ci) {
        this.viaFabricPlusBedrock$strokeTick = this.inputUp || this.inputLeft != this.inputRight ? this.viaFabricPlusBedrock$strokeTick + 1 : -1;
    }

    @ModifyConstant(method = "controlBoat", constant = @Constant(floatValue = 0.04F))
    private float nativeLandForwardForce(final float force) {
        return this.viaFabricPlusBedrock$nativeLand() ? this.viaFabricPlusBedrock$airborne ? 0F : BedrockBoatInput.landForwardForce(this.viaFabricPlusBedrock$landSlip, this.viaFabricPlusBedrock$tick(),
                this.inputLeft != this.inputRight && this.viaFabricPlusBedrock$slow()) : force;
    }

    @ModifyConstant(method = "controlBoat", constant = @Constant(floatValue = 0.005F, ordinal = 0))
    private float nativeLandTurnForce(final float force) {
        return this.viaFabricPlusBedrock$nativeLand() ? this.viaFabricPlusBedrock$airborne ? 0F : BedrockBoatInput.landTurnForce(this.viaFabricPlusBedrock$landSlip, this.viaFabricPlusBedrock$tick(), this.viaFabricPlusBedrock$slow()) : force;
    }

    @ModifyConstant(method = "controlBoat", constant = @Constant(floatValue = 0.005F, ordinal = 1))
    private float nativeLandReverseForce(final float force) {
        return this.viaFabricPlusBedrock$nativeLand() ? this.viaFabricPlusBedrock$airborne ? 0F : BedrockBoatInput.landReverseForce(this.viaFabricPlusBedrock$landSlip) : force;
    }

    @ModifyConstant(method = "controlBoat", constant = @Constant(floatValue = 1.0F))
    private float nativeLandTurnRate(final float rate) {
        return this.viaFabricPlusBedrock$nativeLand() ? this.viaFabricPlusBedrock$airborne ? 0F : BedrockBoatInput.landTurnRate(this.viaFabricPlusBedrock$landSlip, this.viaFabricPlusBedrock$tick(), this.viaFabricPlusBedrock$slow()) : rate;
    }

    @Unique
    private int viaFabricPlusBedrock$tick() {
        return Math.max(this.viaFabricPlusBedrock$strokeTick, 0);
    }

    @Unique
    private boolean viaFabricPlusBedrock$slow() {
        return BedrockBoatInput.slow(((AbstractBoat) (Object) this).getDeltaMovement().horizontalDistance(), this.viaFabricPlusBedrock$landSlip);
    }

    @Unique
    private boolean viaFabricPlusBedrock$nativeLand() {
        return !Float.isNaN(this.viaFabricPlusBedrock$landSlip) && BedrockBoatInput.nativeLandPhysics((AbstractBoat) (Object) this);
    }

    @ModifyArg(method = "getPassengerAttachmentPoint", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;rideHeight(Lnet/minecraft/world/entity/EntityDimensions;)D"))
    private EntityDimensions keepTheJavaSeatHeight(final EntityDimensions dimensions) {
        // The native collision box is lower; riders keep the seat that ViaBedrock's rider offsets expect.
        return BedrockInputPermissions.isBedrockConnection() ? ((AbstractBoat) (Object) this).getType().getDimensions() : dimensions;
    }

    @Override
    public void captureBoatPhysics(final PhysicalState.Builder state) {
        final var data = ((AbstractBoat) (Object) this).getEntityData();
        state.capture(Field.PADDLE_LEFT, data.get(DATA_ID_PADDLE_LEFT), value -> data.set(DATA_ID_PADDLE_LEFT, value));
        state.capture(Field.PADDLE_RIGHT, data.get(DATA_ID_PADDLE_RIGHT), value -> data.set(DATA_ID_PADDLE_RIGHT, value));
        state.capture(Field.BUBBLE_TIME, data.get(DATA_ID_BUBBLE_TIME), value -> data.set(DATA_ID_BUBBLE_TIME, value));
        state.capture(Field.PADDLE_POSITION_LEFT, this.paddlePositions[0], value -> this.paddlePositions[0] = value);
        state.capture(Field.PADDLE_POSITION_RIGHT, this.paddlePositions[1], value -> this.paddlePositions[1] = value);
        state.capture(Field.OUT_OF_CONTROL_TICKS, this.outOfControlTicks, value -> this.outOfControlTicks = value);
        state.capture(Field.DELTA_ROTATION, this.deltaRotation, value -> this.deltaRotation = value);
        state.capture(Field.INPUT_LEFT, this.inputLeft, value -> this.inputLeft = value);
        state.capture(Field.INPUT_RIGHT, this.inputRight, value -> this.inputRight = value);
        state.capture(Field.INPUT_UP, this.inputUp, value -> this.inputUp = value);
        state.capture(Field.INPUT_DOWN, this.inputDown, value -> this.inputDown = value);
        state.capture(Field.WATER_LEVEL, this.waterLevel, value -> this.waterLevel = value);
        state.capture(Field.LAND_FRICTION, this.landFriction, value -> this.landFriction = value);
        state.capture(Field.STATUS, this.status, value -> this.status = value);
        state.capture(Field.OLD_STATUS, this.oldStatus, value -> this.oldStatus = value);
        state.capture(Field.LAST_YD, this.lastYd, value -> this.lastYd = value);
        state.capture(Field.IS_ABOVE_BUBBLE_COLUMN, this.isAboveBubbleColumn, value -> this.isAboveBubbleColumn = value);
        state.capture(Field.BUBBLE_COLUMN_DIRECTION_IS_DOWN, this.bubbleColumnDirectionIsDown, value -> this.bubbleColumnDirectionIsDown = value);
        state.capture(Field.BUBBLE_MULTIPLIER, this.bubbleMultiplier, value -> this.bubbleMultiplier = value);
        state.capture(Field.BUBBLE_ANGLE, this.bubbleAngle, value -> this.bubbleAngle = value);
        state.capture(Field.BUBBLE_ANGLE_O, this.bubbleAngleO, value -> this.bubbleAngleO = value);
        state.capture(Field.STROKE_TICK, this.viaFabricPlusBedrock$strokeTick, value -> this.viaFabricPlusBedrock$strokeTick = value);
        state.capture(Field.LAND_SLIP, this.viaFabricPlusBedrock$landSlip, value -> this.viaFabricPlusBedrock$landSlip = value);
        state.capture(Field.AIRBORNE, this.viaFabricPlusBedrock$airborne, value -> this.viaFabricPlusBedrock$airborne = value);
    }

    @Override
    public float angularVelocity() {
        return this.deltaRotation;
    }

    @Override
    public void correctAngularVelocity(final float value) {
        this.deltaRotation = value;
    }

    private enum Field {
        PADDLE_LEFT, PADDLE_RIGHT, BUBBLE_TIME, PADDLE_POSITION_LEFT, PADDLE_POSITION_RIGHT,
        OUT_OF_CONTROL_TICKS, DELTA_ROTATION, INPUT_LEFT, INPUT_RIGHT, INPUT_UP, INPUT_DOWN, WATER_LEVEL, LAND_FRICTION, STATUS, OLD_STATUS, LAST_YD, IS_ABOVE_BUBBLE_COLUMN, BUBBLE_COLUMN_DIRECTION_IS_DOWN, BUBBLE_MULTIPLIER, BUBBLE_ANGLE, BUBBLE_ANGLE_O,
        STROKE_TICK, LAND_SLIP, AIRBORNE
    }

}
