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
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.viaversion.viafabricplus.bedrock.input.BedrockHorseMovement;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockMovementEffects;
import com.viaversion.viafabricplus.bedrock.input.BedrockPlayerModes;
import com.viaversion.viafabricplus.bedrock.input.BedrockUsedItem;
import com.viaversion.viafabricplus.bedrock.movement.BedrockGeyserPhysics;
import com.viaversion.viafabricplus.bedrock.movement.BedrockGroundState;
import com.viaversion.viafabricplus.bedrock.movement.BedrockAirMovement;
import com.viaversion.viafabricplus.bedrock.movement.BedrockBlockSlowdown;
import com.viaversion.viafabricplus.bedrock.movement.BedrockMoveRelative;
import com.viaversion.viafabricplus.bedrock.movement.BedrockClimbingPhysics;
import com.viaversion.viafabricplus.bedrock.movement.BedrockFlightPhysics;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockFlightMotion;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockTeleportTravel;
import com.viaversion.viafabricplus.bedrock.movement.BedrockTeleportTravel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.GlideMovement;
import net.pistonmaster.stackanvil.movement.WaterMovement;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class MixinLivingEntity {

    @Unique
    private ItemStack viaFabricPlusBedrock$pendingUseTick;
    @Unique
    private boolean viaFabricPlusBedrock$scaffoldingDescent;
    @Unique
    private int viaFabricPlusBedrock$useSlot = -1;

    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setXRot(F)V"), require = 1, allow = 1)
    private boolean allowJavaSleepPitchReset(final LivingEntity entity, final float pitch) {
        return !(entity instanceof LocalPlayer) || !entity.isSleeping() || !BedrockInputPermissions.isBedrockConnection();
    }

    @WrapMethod(method = "stopSleeping")
    private void retainLocalWakeRotation(final Operation<Void> original) {
        if (!((Object) this instanceof LocalPlayer player) || !BedrockInputPermissions.isBedrockConnection()) {
            original.call();
            return;
        }

        // Let Java find the exit, but keep the view instead of facing the bed.
        final float yaw = player.getYRot();
        final float pitch = player.getXRot();
        final boolean sleeping = player.isSleeping();
        final var position = player.position();
        original.call();
        // Bedrock starts just above the exit floor and settles under gravity.
        if (sleeping && !player.position().equals(position)
                && player.level().noCollision(player, player.getBoundingBox().move(0, 0.1, 0))) {
            player.setPos(player.getX(), player.getY() + 0.1, player.getZ());
            player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1));
            player.setOnGround(false);
        }
        player.setYRot(yaw);
        player.setXRot(pitch);
    }

    @ModifyArg(method = "setPosToBed(DLnet/minecraft/core/BlockPos;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setPos(DDD)V"), index = 1, require = 1, allow = 1)
    private double useBedSurfaceForLocalSleep(final double y, @Local(argsOnly = true) final double height,
                                              @Local(argsOnly = true) final BlockPos bed) {
        // Java adds clearance above the bed, which becomes a short fall in the first movement samples.
        return (Object) this instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection() ? bed.getY() + height : y;
    }

    @ModifyExpressionValue(method = "getDefaultDimensions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityType;getDimensions()Lnet/minecraft/world/entity/EntityDimensions;"), require = 1, allow = 1)
    private EntityDimensions keepNativeHorseWidth(final EntityDimensions dimensions) {
        final LivingEntity entity = (LivingEntity) (Object) this;
        return entity.level() != null && entity.level().isClientSide() && BedrockInputPermissions.isBedrockConnection()
                ? BedrockHorseMovement.nativeShape(entity.getType(), dimensions) : dimensions;
    }

    @Shadow
    protected abstract void completeUsingItem();

    @Shadow
    protected abstract void updateUsingItem(ItemStack item);

    @WrapOperation(method = "handleRelativeFrictionAndCalculateMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;handleOnClimbable(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"), require = 1, allow = 1)
    private Vec3 applyNativeClimbingBeforeMovement(final LivingEntity entity, final Vec3 requestedMotion, final Operation<Vec3> original) {
        final Vec3 javaMotion = original.call(entity, requestedMotion);
        this.viaFabricPlusBedrock$scaffoldingDescent = false;
        if (!(entity instanceof LocalPlayer player)) {
            return javaMotion;
        }
        if (BedrockClimbingPhysics.applies(player)) {
            // handleOnClimbable overwrites its argument. Capture it at the call before Java clamps X/Z and falling Y.
            return new Vec3(requestedMotion.x, BedrockClimbingPhysics.beforeMovement(requestedMotion.y,
                    player.input.keyPresses.jump(), player.isShiftKeyDown()), requestedMotion.z);
        }
        final boolean inScaffolding = BedrockClimbingPhysics.inScaffolding(player);
        final boolean overScaffolding = BedrockClimbingPhysics.overScaffolding(player);
        if (!inScaffolding && !overScaffolding) {
            return javaMotion;
        }
        final boolean jumping = player.input.keyPresses.jump();
        final boolean sneaking = player.isShiftKeyDown();
        this.viaFabricPlusBedrock$scaffoldingDescent = BedrockClimbingPhysics.descendsScaffolding(jumping, sneaking, inScaffolding, overScaffolding);
        return new Vec3(requestedMotion.x, BedrockClimbingPhysics.beforeScaffoldingMovement(requestedMotion.y,
                jumping, sneaking, inScaffolding, overScaffolding), requestedMotion.z);
    }

    @WrapOperation(method = "handleRelativeFrictionAndCalculateMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"), require = 1, allow = 1)
    private void applyNativeGroundAndAirAcceleration(final LivingEntity entity, final float speed, final Vec3 input, final Operation<Void> original) {
        if (entity instanceof LocalPlayer player && BedrockAirMovement.applies(player)) {
            player.setDeltaMovement(BedrockMoveRelative.accelerate(player.getDeltaMovement(), input,
                    BedrockBlockSlowdown.groundSpeed(player, speed), player.getYRot()));
        } else {
            original.call(entity, speed, input);
        }
    }

    @WrapOperation(method = "travelInAir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getBlockPosBelowThatAffectsMyMovement()Lnet/minecraft/core/BlockPos;"), require = 1, allow = 1)
    private BlockPos sampleNativeGroundBlock(final LivingEntity entity, final Operation<BlockPos> original) {
        return entity instanceof LocalPlayer player && BedrockAirMovement.applies(player)
                ? BedrockBlockSlowdown.groundPos(player.getX(), player.getY(), player.getZ()) : original.call(entity);
    }

    // Native has no block speed factor after the move; soul sand slows the ground impulse instead.
    @ModifyReturnValue(method = "getBlockSpeedFactor", at = @At("RETURN"), require = 1, allow = 1)
    private float removeJavaBlockSpeedFactor(final float factor) {
        return (Object) this instanceof LocalPlayer player && BedrockGroundState.applies(player) ? 1F : factor;
    }

    @WrapOperation(method = "handleRelativeFrictionAndCalculateMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;onClimbable()Z"))
    private boolean retainCollisionResolvedClimbingMotion(final LivingEntity entity, final Operation<Boolean> original) {
        // Native jump climbing precedes move. Java's later impulse would replace collision-resolved motion.
        return !(entity instanceof LocalPlayer player && (BedrockClimbingPhysics.applies(player)
                || BedrockClimbingPhysics.inScaffolding(player))) && original.call(entity);
    }

    @Inject(method = "travelInAir", at = @At("RETURN"))
    private void applyNativeWallClimbingAfterGravity(final Vec3 input, final CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && BedrockClimbingPhysics.applies(player)) {
            final Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, BedrockClimbingPhysics.afterGravity(motion.y, player.horizontalCollision), motion.z);
        }
    }

    // Java moves a client entity at -0.1 per tick in a chunk it lacks. Native falls with full gravity once its
    // Bedrock column has arrived, even while that column's subchunks and the Java chunk are still pending.
    @WrapOperation(method = "travelInAir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"), require = 1, allow = 1)
    private boolean travelInLoadedBedrockColumn(final Level level, final BlockPos pos, final Operation<Boolean> original) {
        return original.call(level, pos) || (Object) this instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()
                && BedrockTeleportTravel.hasBedrockColumn(level, SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void applyNativeTravelState(final Vec3 input, final CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && BedrockInputPermissions.isBedrockConnection()) {
            if (((IBedrockTeleportTravel) player).viaFabricPlusBedrock$teleportTravel().skipsTravel()
                    || BedrockTeleportTravel.waitsForChunk(player)) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "travel", at = @At("TAIL"))
    private void applyGeyserAfterTravel(final Vec3 input, final CallbackInfo ci) {
        // Auth input and rewind history both need the boosted velocity for the next move.
        if ((Object) this instanceof LocalPlayer player && BedrockInputPermissions.isBedrockConnection()) {
            BedrockGeyserPhysics.apply(player);
        }
    }

    @Definition(id = "abs", method = "Ljava/lang/Math;abs(D)D")
    @Definition(id = "horizontalDistanceSqr", method = "Lnet/minecraft/world/phys/Vec3;horizontalDistanceSqr()D")
    @Expression({"abs(?) < ?", "?.horizontalDistanceSqr() < ?"})
    @ModifyExpressionValue(method = "aiStep", at = @At("MIXINEXTRAS:EXPRESSION"), require = 4, allow = 4)
    private boolean deferNativeMotionCutoff(final boolean belowCutoff) {
        return belowCutoff && !((Object) this instanceof LocalPlayer player
                && (BedrockFlightPhysics.applies(player) || BedrockAirMovement.usesNativeMotionCutoff(player)));
    }

    @Inject(method = {"travelInWater", "travelInLava"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V", shift = At.Shift.AFTER), require = 2, allow = 2)
    private void cutNativeLiquidMotion(final CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && BedrockAirMovement.usesNativeMotionCutoff(player)) {
            player.setDeltaMovement(BedrockAirMovement.afterCollision(player.getDeltaMovement()));
        }
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;jumping:Z", opcode = Opcodes.GETFIELD), require = 1, allow = 1)
    private boolean allowPhysicalJump(final boolean jumping) {
        return jumping && !((Object) this instanceof LocalPlayer player && (BedrockFlightPhysics.applies(player)
                || BedrockInputPermissions.isBedrockConnection() && BedrockPlayerModes.isImmobile(player)));
    }

    @WrapOperation(method = "travelInAir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;computeModifiedFriction(FF)F", ordinal = 0))
    private float retainNativeFlightBaseFriction(final float friction, final float modifier, final Operation<Float> original) {
        return (Object) this instanceof LocalPlayer player && BedrockFlightPhysics.applies(player)
                ? friction : original.call(friction, modifier);
    }

    @WrapOperation(method = "travelInAir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;handleRelativeFrictionAndCalculateMovement(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 captureNativeCollisionMotion(final LivingEntity entity, final Vec3 input, final float friction, final Operation<Vec3> original,
                                              @Share("bedrockBounceSpeed") final LocalFloatRef bounceSpeed,
                                              @Share("bedrockBounceFallen") final LocalFloatRef bounceFallen) {
        final double fallSpeed = entity.getDeltaMovement().y;
        final double startY = entity.getY();
        final Vec3 motion = original.call(entity, input, friction);
        if (entity instanceof LocalPlayer player && BedrockFlightPhysics.applies(player)) {
            // Flying players bypass liquid travel, so this is the motion after move and before Java gravity/friction.
            ((IBedrockFlightMotion) player).viaFabricPlusBedrock$captureFlightMotion(motion, friction);
        }
        if (!(entity instanceof LocalPlayer player) || !BedrockAirMovement.applies(player)) {
            return motion;
        }
        if (player.verticalCollisionBelow && fallSpeed < 0D && motion.y > 0D) {
            // Landing clears falling motion unless the block reflected it.
            bounceSpeed.set((float) fallSpeed);
            bounceFallen.set((float) (startY - player.getY()));
        }
        return BedrockAirMovement.afterCollision(motion);
    }

    @ModifyExpressionValue(method = "travelInAir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getEffectiveGravity()D"), require = 1, allow = 1)
    private double retainNativeAirGravity(final double gravity, @Share("bedrockAirGravity") final LocalDoubleRef retained) {
        if (this.viaFabricPlusBedrock$scaffoldingDescent) {
            this.viaFabricPlusBedrock$scaffoldingDescent = false;
            retained.set(0D);
            return 0D;
        }
        final double effective = (Object) this instanceof LocalPlayer player && BedrockAirMovement.applies(player)
                ? BedrockAirMovement.effectiveGravity(player.getDeltaMovement().y, player.getGravity(), gravity) : gravity;
        retained.set(effective);
        return effective;
    }

    @Definition(id = "movementY", local = @Local(type = double.class, name = "movementY"))
    @Expression("movementY - ?")
    @ModifyExpressionValue(method = "travelInAir", at = @At("MIXINEXTRAS:EXPRESSION"), require = 1, allow = 1)
    private double roundNativeAirGravity(final double difference, @Local(name = "movementY") final double motionY,
                                         @Share("bedrockAirGravity") final LocalDoubleRef gravity,
                                         @Share("bedrockBounceSpeed") final LocalFloatRef bounceSpeed,
                                         @Share("bedrockBounceFallen") final LocalFloatRef bounceFallen) {
        if (!((Object) this instanceof LocalPlayer player) || !BedrockAirMovement.applies(player)) {
            return difference;
        }
        return bounceSpeed.get() < 0F
                ? BedrockAirMovement.afterBounceGravity(motionY, gravity.get(), bounceSpeed.get(), bounceFallen.get())
                : BedrockAirMovement.afterGravity(motionY, gravity.get());
    }

    @Definition(id = "movementY", local = @Local(type = double.class, name = "movementY"))
    @Expression("movementY * ?")
    @ModifyExpressionValue(method = "travelInAir", at = @At("MIXINEXTRAS:EXPRESSION"), require = 1, allow = 1)
    private double roundNativeAirDrag(final double result, @Local(name = "movementY") final double motionY,
                                      @Local(name = "verticalFriction") final float friction) {
        return (Object) this instanceof LocalPlayer player && BedrockAirMovement.applies(player)
                ? BedrockAirMovement.afterVerticalDrag(motionY, friction) : result;
    }

    @Shadow
    @Nullable
    public abstract MobEffectInstance getEffect(final Holder<MobEffect> effect);

    @Shadow
    protected abstract float getWaterSlowDown();

    @WrapOperation(method = "travelInWater", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"))
    private void applyNativeWaterAcceleration(final LivingEntity entity, final float speed, final Vec3 input, final Operation<Void> original) {
        if (entity instanceof LocalPlayer player && BedrockInputPermissions.isBedrockConnection()) {
            final Float underwaterSpeed = BedrockMovementEffects.underwaterSpeed(player.getId());
            if (underwaterSpeed != null) {
                final boolean boosted = BedrockMovementEffects.swimSpeedMultiplier(player.getId(), player.isSwimming()) > 1F;
                final float acceleration = WaterMovement.acceleration(underwaterSpeed, player.getSpeed(), depthStriderLevel(player), player.onGround(), boosted);
                player.setDeltaMovement(BedrockMoveRelative.accelerate(player.getDeltaMovement(), input, acceleration, player.getYRot()));
                return;
            }
        }
        original.call(entity, speed, input);
    }

    @WrapOperation(method = "travelInWater", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 applyNativeWaterDamping(final Vec3 motion, final double x, final double y, final double z, final Operation<Vec3> original) {
        if ((Object) this instanceof LocalPlayer player && BedrockInputPermissions.isBedrockConnection()
                && BedrockMovementEffects.underwaterSpeed(player.getId()) != null) {
            final boolean boosted = BedrockMovementEffects.swimSpeedMultiplier(player.getId(), player.isSwimming()) > 1F;
            final MotionVector result = WaterMovement.damp(new MotionVector((float) motion.x, (float) motion.y, (float) motion.z),
                    depthStriderLevel(player), player.onGround(), player.isSprinting(), this.getWaterSlowDown(), boosted);
            return new Vec3(result.x(), result.y(), result.z());
        }
        return original.call(motion, x, y, z);
    }

    private static int depthStriderLevel(final LocalPlayer player) {
        final var enchantment = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.DEPTH_STRIDER);
        return EnchantmentHelper.getItemEnchantmentLevel(enchantment, player.getItemBySlot(EquipmentSlot.FEET));
    }

    @Inject(method = "updateFallFlyingMovement", at = @At("HEAD"), cancellable = true)
    private void applyNativeGlideTravel(final Vec3 movement, final CallbackInfoReturnable<Vec3> cir) {
        if (!BedrockInputPermissions.isBedrockConnection() || !((Object) this instanceof LocalPlayer player)) {
            return;
        }
        if (movement.y > -0.5F) {
            player.fallDistance = 1F;
        }
        final Position3f nativeMotion = GlideMovement.calculate(new Position3f((float) movement.x, (float) movement.y, (float) movement.z),
                player.getXRot(), player.getYRot(), player.xRotO, player.yRotO, this.getEffect(MobEffects.SLOW_FALLING) != null, BedrockMovementEffects.hasGlideBoost(player.getId()));
        cir.setReturnValue(new Vec3(nativeMotion.x(), nativeMotion.y(), nativeMotion.z()));
    }

    @Inject(method = "startUsingItem", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;useItem:Lnet/minecraft/world/item/ItemStack;", opcode = Opcodes.PUTFIELD), require = 1, allow = 1)
    private void recordNativeUseSlot(final InteractionHand hand, final CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player) {
            this.viaFabricPlusBedrock$useSlot = BedrockUsedItem.slot(hand, player.getInventory().getSelectedSlot());
        }
    }

    @WrapOperation(method = {"updatingUsingItem", "releaseUsingItem"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isSameItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean retainNativeUseIdentity(final ItemStack held, final ItemStack active, final Operation<Boolean> original) {
        return (Object) this instanceof LocalPlayer player && BedrockInputPermissions.isBedrockConnection()
                ? BedrockUsedItem.continues(held, active, this.viaFabricPlusBedrock$useSlot,
                        BedrockUsedItem.slot(player.getUsedItemHand(), player.getInventory().getSelectedSlot()))
                : original.call(held, active);
    }

    @WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE", target = "Ljava/lang/Object;equals(Ljava/lang/Object;)Z"))
    private boolean retainNativeCompletionIdentity(final Object active, final Object held, final Operation<Boolean> original) {
        // An authoritative refresh can replace the stack before its completion packet in the same frame.
        return (Object) this instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()
                && active instanceof ItemStack activeItem && held instanceof ItemStack heldItem
                ? BedrockUsedItem.matches(heldItem, activeItem) : original.call(active, held);
    }

    @WrapOperation(method = "updatingUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;updateUsingItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void retainItemUseThroughMovement(final LivingEntity entity, final ItemStack item, final Operation<Void> original) {
        if (entity instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()) {
            // Identity checks still run now. Native movement uses the active state before countdown completion.
            this.viaFabricPlusBedrock$pendingUseTick = item;
        } else {
            original.call(entity, item);
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void tickNativeUseAfterMovement(final CallbackInfo ci) {
        final ItemStack item = this.viaFabricPlusBedrock$pendingUseTick;
        this.viaFabricPlusBedrock$pendingUseTick = null;
        if (item != null && (Object) this instanceof LocalPlayer player
                && player.isUsingItem() && player.getUseItem() == item) {
            this.updateUsingItem(item);
        }
    }

    @WrapOperation(method = "updateUsingItem", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;useItemRemaining:I", opcode = Opcodes.PUTFIELD))
    private void boundNativeItemUseDuration(final LivingEntity entity, final int remaining, final Operation<Void> original) {
        // Native decrements positive duration only; delayed completion never makes it negative.
        original.call(entity, entity instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()
                ? Math.max(0, remaining) : remaining);
    }

    @Inject(method = "updateUsingItem", at = @At("RETURN"))
    private void completeNativeLocalUse(final ItemStack item, final CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && BedrockInputPermissions.isBedrockConnection()
                && player.getUseItemRemainingTicks() == 0 && !item.useOnRelease()) {
            // Native Actor::tick completes at zero, before any server inventory or packet 142 arrives.
            this.completeUsingItem();
        }
    }

    @ModifyConstant(method = "updateSwimAmount", constant = @Constant(floatValue = 0.09F), require = 2)
    private float useNativeSwimmingBlendStep(final float step) {
        return BedrockInputPermissions.isBedrockConnection() ? 0.1F : step;
    }

    @Redirect(method = "getFluidFallingAdjustedMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSprinting()Z"))
    private boolean changeFluidGravityCondition(final LivingEntity instance) {
        return BedrockInputPermissions.isBedrockConnection() ? instance.isSwimming() : instance.isSprinting();
    }

    @Inject(method = "getFluidFallingAdjustedMovement", at = @At("HEAD"), cancellable = true)
    private void applyLevitationVelocity(final double baseGravity, final boolean isFalling, final Vec3 movement, final CallbackInfoReturnable<Vec3> cir) {
        final MobEffectInstance effect = this.getEffect(MobEffects.LEVITATION);
        if (BedrockInputPermissions.isBedrockConnection() && effect != null) {
            cir.setReturnValue(new Vec3(movement.x, movement.y + (((effect.getAmplifier() + 1) * 0.05) - movement.y) * 0.2, movement.z));
        }
    }

    @ModifyReturnValue(method = "maxUpStep", at = @At("RETURN"))
    private float useNativeRiddenHorseStep(final float original) {
        // Java raises a player-ridden horse to at least one block. Native selects its own ridden step height.
        return (Object) this instanceof AbstractHorse horse && BedrockHorseMovement.applies(horse)
                ? BedrockHorseMovement.maxUpStep(horse) : original;
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "CONSTANT", args = "doubleValue=0.003", ordinal = 0), require = 1, allow = 1)
    private double keepNativeRiddenHorseSpeedX(final double cutoff) {
        return BedrockHorseMovement.horizontalSpeedCutoff((LivingEntity) (Object) this, cutoff);
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "CONSTANT", args = "doubleValue=0.003", ordinal = 1), require = 1, allow = 1)
    private double keepNativeRiddenHorseSpeedZ(final double cutoff) {
        return BedrockHorseMovement.horizontalSpeedCutoff((LivingEntity) (Object) this, cutoff);
    }

}
