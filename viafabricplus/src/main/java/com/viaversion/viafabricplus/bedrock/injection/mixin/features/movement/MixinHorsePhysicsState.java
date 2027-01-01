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
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.input.BedrockHorseMovement;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;
import java.util.function.UnaryOperator;

@Mixin(AbstractHorse.class)
public abstract class MixinHorsePhysicsState implements PhysicalStateAccess.Horse {

    @Shadow
    @Final
    private static EntityDataAccessor<Byte> DATA_ID_FLAGS;

    @Shadow
    private int eatingCounter;
    @Shadow
    private int mouthCounter;
    @Shadow
    private int standCounter;
    @Shadow
    private int tailCounter;
    @Shadow
    private float playerJumpPendingScale;
    @Shadow
    private boolean allowStandSliding;
    @Shadow
    private float eatAnim;
    @Shadow
    private float eatAnimO;
    @Shadow
    private float standAnim;
    @Shadow
    private float standAnimO;
    @Shadow
    private float mouthAnim;
    @Shadow
    private float mouthAnimO;

    @Inject(method = "tick", at = @At("HEAD"))
    private void gatherRiderInputBeforeHorseMovement(final CallbackInfo ci) {
        BedrockHorseMovement.beforeTick((AbstractHorse) (Object) this);
    }

    @ModifyExpressionValue(method = "getRiddenInput", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;xxa:F"), require = 1, allow = 1)
    private float useNativeRiddenStrafe(final float strafe, @Local(argsOnly = true) final Player player) {
        return player instanceof LocalPlayer local ? BedrockHorseMovement.riddenInput((AbstractHorse) (Object) this, local, strafe, false) : strafe;
    }

    @ModifyExpressionValue(method = "getRiddenInput", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;zza:F"), require = 1, allow = 1)
    private float useNativeRiddenForward(final float forward, @Local(argsOnly = true) final Player player) {
        return player instanceof LocalPlayer local ? BedrockHorseMovement.riddenInput((AbstractHorse) (Object) this, local, forward, true) : forward;
    }

    @WrapOperation(method = "tickRidden", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/equine/AbstractHorse;getRiddenRotation(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/phys/Vec2;"), require = 1, allow = 1)
    private Vec2 easeNativeRiddenYaw(final AbstractHorse horse, final LivingEntity controller, final Operation<Vec2> original) {
        final Vec2 rotation = original.call(horse, controller);
        // Native eases a locally simulated rider's horse toward the rider yaw instead of snapping to it.
        return BedrockHorseMovement.applies(horse) ? new Vec2(rotation.x, BedrockHorseMovement.easeYaw(horse.getYRot(), rotation.y)) : rotation;
    }

    @WrapOperation(method = "executeRidersJump", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/equine/AbstractHorse;getJumpPower(F)F"), require = 1, allow = 1)
    private float reduceNativeJumpBoostOnHoney(final AbstractHorse horse, final float scale, final Operation<Float> original) {
        return BedrockHorseMovement.applies(horse) ? BedrockHorseMovement.jumpPower(horse, scale) : original.call(horse, scale);
    }

    @Override
    public void captureHorsePhysics(final PhysicalState.Builder state) {
        final var data = ((AbstractHorse) (Object) this).getEntityData();
        state.capture(Field.FLAGS, data.get(DATA_ID_FLAGS), value -> data.set(DATA_ID_FLAGS, value),
                UnaryOperator.identity(), Objects::equals, (previous, next) -> {
                    final int changed = previous ^ next;
                    data.set(DATA_ID_FLAGS, (byte) ((data.get(DATA_ID_FLAGS) & ~changed) | (next & changed)));
                });
        state.capture(Field.EATING_COUNTER, this.eatingCounter, value -> this.eatingCounter = value);
        state.capture(Field.MOUTH_COUNTER, this.mouthCounter, value -> this.mouthCounter = value);
        state.capture(Field.STAND_COUNTER, this.standCounter, value -> this.standCounter = value);
        state.capture(Field.TAIL_COUNTER, this.tailCounter, value -> this.tailCounter = value);
        state.capture(Field.PLAYER_JUMP_PENDING_SCALE, this.playerJumpPendingScale, value -> this.playerJumpPendingScale = value);
        state.capture(Field.ALLOW_STAND_SLIDING, this.allowStandSliding, value -> this.allowStandSliding = value);
        state.capture(Field.EAT_ANIM, this.eatAnim, value -> this.eatAnim = value);
        state.capture(Field.EAT_ANIM_O, this.eatAnimO, value -> this.eatAnimO = value);
        state.capture(Field.STAND_ANIM, this.standAnim, value -> this.standAnim = value);
        state.capture(Field.STAND_ANIM_O, this.standAnimO, value -> this.standAnimO = value);
        state.capture(Field.MOUTH_ANIM, this.mouthAnim, value -> this.mouthAnim = value);
        state.capture(Field.MOUTH_ANIM_O, this.mouthAnimO, value -> this.mouthAnimO = value);
    }

    private enum Field {
        FLAGS,
        EATING_COUNTER, MOUTH_COUNTER, STAND_COUNTER, TAIL_COUNTER, PLAYER_JUMP_PENDING_SCALE, ALLOW_STAND_SLIDING, EAT_ANIM, EAT_ANIM_O, STAND_ANIM, STAND_ANIM_O, MOUTH_ANIM, MOUTH_ANIM_O
    }

}
