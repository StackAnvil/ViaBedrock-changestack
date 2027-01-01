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

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockBoatInput;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockVehicleAuthority;
import com.viaversion.viafabricplus.bedrock.movement.BedrockAirMovement;
import com.viaversion.viafabricplus.bedrock.movement.BedrockFluidPhysics;
import com.viaversion.viafabricplus.bedrock.movement.BedrockGroundState;
import com.viaversion.viafabricplus.bedrock.movement.BedrockMovementPosition;
import com.viaversion.viafabricplus.bedrock.input.BedrockHorseMovement;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
public abstract class MixinEntity {

    @Shadow
    protected Vec3 stuckSpeedMultiplier;

    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityType;getDimensions()Lnet/minecraft/world/entity/EntityDimensions;"))
    private EntityDimensions createNativeBoatShape(final EntityDimensions dimensions, @Local(argsOnly = true) final Level level) {
        return this.viaFabricPlusBedrock$nativeShape(dimensions, level);
    }

    @ModifyExpressionValue(method = "getDimensions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityType;getDimensions()Lnet/minecraft/world/entity/EntityDimensions;"))
    private EntityDimensions keepNativeBoatShape(final EntityDimensions dimensions) {
        return this.viaFabricPlusBedrock$nativeShape(dimensions, ((Entity) (Object) this).level());
    }

    @Unique
    private EntityDimensions viaFabricPlusBedrock$nativeShape(final EntityDimensions dimensions, final Level level) {
        if (level == null || !level.isClientSide() || !BedrockInputPermissions.isBedrockConnection()) {
            return dimensions;
        }
        return (Object) this instanceof AbstractBoat ? BedrockBoatInput.nativeShape(dimensions)
                : BedrockHorseMovement.nativeShape(((Entity) (Object) this).getType(), dimensions);
    }

    @Definition(id = "movementLength", local = @Local(type = double.class, ordinal = 0))
    @Expression("movementLength > ?")
    @ModifyExpressionValue(method = "move", at = @At("MIXINEXTRAS:EXPRESSION"), require = 1, allow = 1)
    private boolean finalizeNativeDisplacement(final boolean aboveCutoff, @Local(ordinal = 0) final double movementLength) {
        // Native finalizes the stored box even when collision resolves to zero displacement.
        if ((Object) this instanceof LocalPlayer player && BedrockMovementPosition.applies(player)) {
            return aboveCutoff || Double.isFinite(movementLength);
        }
        // A native predicted horse keeps coasting in steps far below Java's 1.0E-7 squared cutoff.
        return aboveCutoff || (Object) this instanceof AbstractHorse horse && BedrockHorseMovement.applies(horse) && movementLength > 0D;
    }

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal = 0), require = 1, allow = 1)
    private Vec3 advanceNativeBounds(final Vec3 position, final Vec3 resolved, final Operation<Vec3> original,
                                     @Share("nativeMovedBox") final LocalRef<AABB> bounds) {
        if ((Object) this instanceof LocalPlayer player && BedrockMovementPosition.applies(player)) {
            final var result = BedrockMovementPosition.advance(player.getBoundingBox(), resolved);
            bounds.set(result.bounds());
            return result.position();
        }
        return original.call(position, resolved);
    }

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setPos(Lnet/minecraft/world/phys/Vec3;)V"), require = 1, allow = 1)
    private void retainNativeBounds(final Entity entity, final Vec3 position, final Operation<Void> original,
                                     @Share("nativeMovedBox") final LocalRef<AABB> bounds) {
        original.call(entity, position);
        // setPos rebuilds Java's box from dimensions. Keep the independently rounded native endpoints.
        if (bounds.get() != null) {
            entity.setBoundingBox(bounds.get());
        }
    }

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;equal(DD)Z"), require = 2, allow = 2)
    private boolean finalizeNativeHorizontalContact(final double requested, final double resolved, final Operation<Boolean> original) {
        // Java ignores differences below 1.0E-5, so a native snap onto a face would keep the motion it stopped.
        if ((Object) this instanceof LocalPlayer player && BedrockGroundState.applies(player)) {
            return !BedrockGroundState.contact((float) requested, (float) resolved);
        }
        return original.call(requested, resolved);
    }

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setOnGroundWithMovement(ZZLnet/minecraft/world/phys/Vec3;)V"))
    private void finalizeNativeGround(final Entity entity, final boolean ground, final boolean horizontalCollision, final Vec3 movement,
                                      final Operation<Void> original, @Local(argsOnly = true) final Vec3 requested) {
        final boolean nativeGround = entity instanceof LocalPlayer player && BedrockGroundState.applies(player)
                ? BedrockGroundState.ground(entity.onGround(), (float) requested.y, (float) movement.y) : ground;
        original.call(entity, nativeGround, horizontalCollision, movement);
    }

    // Native ComputeRestitution bounces a fall of at least 0.08 per tick and reflects only the fall speed. The
    // gravity of the bounce tick follows in travelInAir, as ApplyGravityWithBounceCorrection does.
    @ModifyExpressionValue(method = "restituteMovementAfterCollisions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getEffectiveGravity()D", ordinal = 0), require = 1, allow = 1)
    private double useNativeBounceSpeed(final double gravity) {
        return this.viaFabricPlusBedrock$nativeBounce() ? Math.nextDown((double) BedrockAirMovement.BOUNCE_SPEED) : gravity;
    }

    @ModifyExpressionValue(method = "restituteMovementAfterCollisions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getEffectiveGravity()D", ordinal = 1), require = 1, allow = 1)
    private double reflectNativeFallSpeedWithoutGravity(final double gravity) {
        return this.viaFabricPlusBedrock$nativeBounce() ? 0D : gravity;
    }

    @ModifyExpressionValue(method = "restituteMovementAfterCollisions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;lerp(DDD)D"), require = 1, allow = 1)
    private double reflectNativeFallSpeedWithoutDrag(final double drag) {
        return this.viaFabricPlusBedrock$nativeBounce() ? 1D : drag;
    }

    @Unique
    private boolean viaFabricPlusBedrock$nativeBounce() {
        return (Object) this instanceof LocalPlayer player && BedrockAirMovement.applies(player);
    }

    @WrapOperation(method = "handleOnAboveBubbleColumn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(DDD)V"), require = 1, allow = 1)
    private static void roundNativeSurfaceBubbleImpulse(final Entity entity, final double x, final double y, final double z,
                                                        final Operation<Void> original, @Local(argsOnly = true) final boolean descending,
                                                        @Local final Vec3 motion) {
        original.call(entity, x, nativeBubbleColumnY(entity, motion.y, y, descending, true), z);
    }

    @WrapOperation(method = "handleOnInsideBubbleColumn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(DDD)V"), require = 1, allow = 1)
    private static void roundNativeInsideBubbleImpulse(final Entity entity, final double x, final double y, final double z,
                                                       final Operation<Void> original, @Local(argsOnly = true) final boolean descending,
                                                       @Local final Vec3 motion) {
        original.call(entity, x, nativeBubbleColumnY(entity, motion.y, y, descending, false), z);
    }

    private static double nativeBubbleColumnY(final Entity entity, final double motionY, final double vanillaY,
                                              final boolean descending, final boolean surface) {
        return entity instanceof LocalPlayer player && BedrockGroundState.applies(player) && !player.getAbilities().flying
                ? BedrockFluidPhysics.bubbleColumnY(motionY, descending, surface) : vanillaY;
    }

    @WrapOperation(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"), require = 1, allow = 1)
    private boolean useCurrentNativeSwimmingHead(final Entity entity, final TagKey<Fluid> tag, final Operation<Boolean> original) {
        // The native trigger sees this frame's breathing point before travel. Java's cached eye flag is one move old.
        return entity instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()
                ? BedrockFluidPhysics.isHeadInWater(entity.level(), entity.getEyePosition()) : original.call(entity, tag);
    }

    @ModifyReturnValue(method = "isInLava", at = @At("RETURN"), require = 1)
    private boolean useNativeLavaTravelContact(final boolean javaContact) {
        return (Object) this instanceof LocalPlayer player && BedrockGroundState.applies(player)
                ? BedrockFluidPhysics.isInLava(player.level(), player.getBoundingBox()) : javaContact;
    }

    @Redirect(method = "makeStuckInBlock", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;stuckSpeedMultiplier:Lnet/minecraft/world/phys/Vec3;", opcode = Opcodes.PUTFIELD))
    private void prioritySlowestMovementMultiplier(final Entity instance, final Vec3 value) {
        if (BedrockInputPermissions.isBedrockConnection() && this.stuckSpeedMultiplier != Vec3.ZERO) {
            this.stuckSpeedMultiplier = new Vec3(Math.min(this.stuckSpeedMultiplier.x, value.x), Math.min(this.stuckSpeedMultiplier.y, value.y), Math.min(this.stuckSpeedMultiplier.z, value.z));
        } else {
            this.stuckSpeedMultiplier = value;
        }
    }

    // Bedrock ignores the box a vehicle would apply to its passengers
    @ModifyExpressionValue(method = "getFluidInteractionBox", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getVehicle()Lnet/minecraft/world/entity/Entity;"))
    private Entity skipPassengerChanges(final Entity vehicle) {
        return BedrockInputPermissions.isBedrockConnection() ? null : vehicle;
    }

    // Keep the vertical inset symmetric without inverting short swimming boxes.
    @ModifyReturnValue(method = "getFluidInteractionBox", at = @At("RETURN"))
    @Nullable
    private AABB inflateFluidInteractionBox(final @Nullable AABB box) {
        if (box != null && BedrockInputPermissions.isBedrockConnection()) {
            return BedrockFluidPhysics.interactionBox(box);
        } else {
            return box;
        }
    }

    // A controlled vehicle that native Bedrock does not predict follows server positions instead of local physics.
    @ModifyReturnValue(method = "isLocalClientAuthoritative", at = @At("RETURN"), require = 1, allow = 1)
    private boolean leaveServerMovedVehicleToServer(final boolean controlledHere) {
        return controlledHere && !(BedrockInputPermissions.isBedrockConnection() && BedrockVehicleAuthority.serverMoves((Entity) (Object) this));
    }

}
