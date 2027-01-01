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

import com.viaversion.viafabricplus.bedrock.movement.replay.AttributePhysicsState;
import com.viaversion.viafabricplus.bedrock.movement.replay.EffectPhysicsState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.ElytraAnimationState;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.Entity;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

@Mixin(LivingEntity.class)
public abstract class MixinLivingPhysicsState implements PhysicalStateAccess.Living {

    @Shadow
    @Final
    protected static EntityDataAccessor<Byte> DATA_LIVING_ENTITY_FLAGS;

    @Shadow
    private boolean discardFriction;
    @Shadow
    private int hurtTime;
    @Shadow
    private int hurtDuration;
    @Shadow
    private int deathTime;
    @Shadow
    private int damageCooldownTime;
    @Shadow
    private boolean dead;
    @Shadow
    private int noActionTime;
    @Shadow
    private float lastHurt;
    @Shadow
    private boolean jumping;
    @Shadow
    private float xxa;
    @Shadow
    private float yya;
    @Shadow
    private float zza;
    @Shadow
    private double lerpYHeadRot;
    @Shadow
    private int lerpHeadSteps;
    @Shadow
    private float speed;
    @Shadow
    private int noJumpDelay;
    @Shadow
    private int fallFlyTicks;
    @Shadow
    private Optional<BlockPos> lastClimbablePos;
    @Shadow
    private int autoSpinAttackTicks;
    @Shadow
    private float swimAmount;
    @Shadow
    private float swimAmountO;
    @Shadow
    private float yBodyRot;
    @Shadow
    private float yBodyRotO;
    @Shadow
    private float yHeadRot;
    @Shadow
    private float yHeadRotO;
    @Shadow
    @Final
    private Map<Holder<MobEffect>, MobEffectInstance> activeEffects;
    @Shadow
    @Final
    private LivingEntity.SwingState swingState;
    @Shadow
    @Final
    public WalkAnimationState walkAnimation;
    @Shadow
    @Final
    public ElytraAnimationState elytraAnimationState;

    @Override
    public void captureLivingPhysics(final PhysicalState.Builder state) {
        final LivingEntity entity = (LivingEntity) (Object) this;
        ((PhysicalStateAccess.MotionAnimation) this.swingState).captureMotionAnimation(state);
        ((PhysicalStateAccess.MotionAnimation) this.walkAnimation).captureMotionAnimation(state);
        ((PhysicalStateAccess.MotionAnimation) this.elytraAnimationState).captureMotionAnimation(state);
        state.capture(Field.ATTRIBUTES, AttributePhysicsState.capture(entity.getAttributes()),
                value -> value.restore(entity.getAttributes()), UnaryOperator.identity(), Objects::equals,
                (previous, next) -> next.applyChanges(previous, entity.getAttributes()));
        state.capture(Field.EFFECTS, EffectPhysicsState.capture(this.activeEffects),
                value -> value.restore(this.activeEffects), UnaryOperator.identity(), Objects::equals,
                (previous, next) -> next.applyChanges(previous, this.activeEffects));
        // Item-use bits belong to the live consumption cycle. Only spin state belongs to physical replay.
        state.capture(Field.SPIN_FLAG, (byte) (entity.getEntityData().get(DATA_LIVING_ENTITY_FLAGS) & 4),
                value -> entity.getEntityData().set(DATA_LIVING_ENTITY_FLAGS,
                        (byte) ((entity.getEntityData().get(DATA_LIVING_ENTITY_FLAGS) & ~4) | value)));
        state.capture(Field.SLEEPING_POSITION, entity.getSleepingPos().map(BlockPos::immutable), value -> {
            if (value.isPresent()) {
                entity.setSleepingPos(value.get());
            } else {
                entity.clearSleepingPos();
            }
        });
        state.capture(Field.HEALTH, entity.getHealth(), entity::setHealth);
        state.capture(Field.DISCARD_FRICTION, this.discardFriction, value -> this.discardFriction = value);
        state.capture(Field.HURT_TIME, this.hurtTime, value -> this.hurtTime = value);
        state.capture(Field.HURT_DURATION, this.hurtDuration, value -> this.hurtDuration = value);
        state.capture(Field.DEATH_TIME, this.deathTime, value -> this.deathTime = value);
        state.capture(Field.DAMAGE_COOLDOWN_TIME, this.damageCooldownTime, value -> this.damageCooldownTime = value);
        state.capture(Field.DEAD, this.dead, value -> this.dead = value);
        state.capture(Field.NO_ACTION_TIME, this.noActionTime, value -> this.noActionTime = value);
        state.capture(Field.LAST_HURT, this.lastHurt, value -> this.lastHurt = value);
        state.capture(Field.JUMPING, this.jumping, value -> this.jumping = value);
        state.capture(Field.XXA, this.xxa, value -> this.xxa = value);
        state.capture(Field.YYA, this.yya, value -> this.yya = value);
        state.capture(Field.ZZA, this.zza, value -> this.zza = value);
        state.capture(Field.LERP_Y_HEAD_ROT, this.lerpYHeadRot, value -> this.lerpYHeadRot = value);
        state.capture(Field.LERP_HEAD_STEPS, this.lerpHeadSteps, value -> this.lerpHeadSteps = value);
        state.capture(Field.SPEED, this.speed, value -> this.speed = value);
        state.capture(Field.NO_JUMP_DELAY, this.noJumpDelay, value -> this.noJumpDelay = value);
        state.capture(Field.FALL_FLY_TICKS, this.fallFlyTicks, value -> this.fallFlyTicks = value);
        state.capture(Field.LAST_CLIMBABLE_POS, this.lastClimbablePos, value -> this.lastClimbablePos = value);
        state.capture(Field.AUTO_SPIN_ATTACK_TICKS, this.autoSpinAttackTicks, value -> this.autoSpinAttackTicks = value);
        state.capture(Field.SWIM_AMOUNT, this.swimAmount, value -> this.swimAmount = value);
        state.capture(Field.SWIM_AMOUNT_O, this.swimAmountO, value -> this.swimAmountO = value);
        state.capture(Field.Y_BODY_ROT, this.yBodyRot, value -> this.yBodyRot = value);
        state.capture(Field.Y_BODY_ROT_O, this.yBodyRotO, value -> this.yBodyRotO = value);
        state.capture(Field.Y_HEAD_ROT, this.yHeadRot, value -> this.yHeadRot = value);
        state.capture(Field.Y_HEAD_ROT_O, this.yHeadRotO, value -> this.yHeadRotO = value);
    }

    @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityEquipment;tick(Lnet/minecraft/world/entity/Entity;)V"))
    private boolean retainSingleEquipmentTick(final EntityEquipment equipment, final Entity entity) {
        return !PhysicalReplayContext.replaying();
    }

    @Inject(method = "updatingUsingItem", at = @At("HEAD"), cancellable = true)
    private void retainSingleItemUseTick(final CallbackInfo ci) {
        if (PhysicalReplayContext.replaying()) {
            ci.cancel();
        }
    }

    @Inject(method = "getItemBySlot", at = @At("HEAD"), cancellable = true)
    private void readOwnedPhysicalEquipment(final EquipmentSlot slot, final CallbackInfoReturnable<ItemStack> cir) {
        final ItemStack item = PhysicalReplayContext.equipment((LivingEntity) (Object) this, slot);
        if (item != null) {
            cir.setReturnValue(item);
        }
    }

    @WrapWithCondition(method = "checkAutoSpinAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;doAutoAttackOnTouch(Lnet/minecraft/world/entity/LivingEntity;)V"))
    private boolean retainSingleSpinAttackDamage(final LivingEntity attacker, final LivingEntity target) {
        return !PhysicalReplayContext.replaying();
    }

    private enum Field {
        ATTRIBUTES, EFFECTS, SPIN_FLAG, SLEEPING_POSITION, HEALTH,
        DISCARD_FRICTION, HURT_TIME, HURT_DURATION, DEATH_TIME, DAMAGE_COOLDOWN_TIME, DEAD, NO_ACTION_TIME, LAST_HURT, JUMPING, XXA, YYA, ZZA, LERP_Y_HEAD_ROT, LERP_HEAD_STEPS, SPEED, NO_JUMP_DELAY, FALL_FLY_TICKS, LAST_CLIMBABLE_POS, AUTO_SPIN_ATTACK_TICKS, SWIM_AMOUNT, SWIM_AMOUNT_O, Y_BODY_ROT, Y_BODY_ROT_O, Y_HEAD_ROT, Y_HEAD_ROT_O
    }

}
