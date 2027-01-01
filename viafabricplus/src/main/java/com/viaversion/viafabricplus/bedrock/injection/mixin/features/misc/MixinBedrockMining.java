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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.misc;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockMiningInput;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MixinBedrockMining {

    @Shadow
    private boolean isDestroying;
    @Shadow
    private float destroyProgress;
    @Shadow
    private BlockPos destroyBlockPos;
    @Unique
    private int viaFabricPlusBedrock$miningPause;
    @Unique
    private BlockPos viaFabricPlusBedrock$completedTarget;
    @Unique
    private long viaFabricPlusBedrock$miningDeadline;
    @Unique
    private boolean viaFabricPlusBedrock$automaticStart;
    @Unique
    private float viaFabricPlusBedrock$miningRate;

    @Shadow
    public abstract GameType getPlayerMode();

    @ModifyReturnValue(method = "sameDestroyTarget", at = @At("RETURN"), require = 1)
    private boolean retainActiveBedrockTarget(final boolean sameTarget, final BlockPos position) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return sameTarget;
        }
        // Survival tool changes retain native progress. Other modes keep Java's item check.
        // An inactive restored target still needs a fresh Start and cannot reuse Java's old target.
        return this.isDestroying && (sameTarget || this.getPlayerMode() == GameType.SURVIVAL
                && this.destroyBlockPos.equals(position));
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"), require = 1)
    private void cancelBedrockMiningGesture(final CallbackInfo ci) {
        this.viaFabricPlusBedrock$completedTarget = null;
        this.viaFabricPlusBedrock$miningDeadline = 0;
        BedrockMiningInput.send(false);
        if (this.isDestroying) {
            BedrockMiningInput.sendProgress(this.destroyBlockPos, this.destroyProgress);
        }
    }

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), require = 1)
    private void beginFreshBedrockMining(final BlockPos position, final Direction direction,
                                        final CallbackInfoReturnable<Boolean> cir) {
        if (!this.viaFabricPlusBedrock$automaticStart) {
            this.viaFabricPlusBedrock$completedTarget = null;
            this.viaFabricPlusBedrock$miningDeadline = 0;
            BedrockMiningInput.send(false);
        }
    }

    @WrapOperation(method = "lambda$startDestroyBlock$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;destroyBlock(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean captureSurvivalBreak(final MultiPlayerGameMode mode, final BlockPos position, final Operation<Boolean> original) {
        final boolean broken = original.call(mode, position);
        // Tell ViaBedrock before Start so it can confirm air before acknowledging Java's prediction.
        if (broken && BedrockMiningInput.applies()) {
            BedrockMiningInput.sendInstantBreak();
        }
        return broken;
    }

    @Inject(method = "tick", at = @At("TAIL"), require = 1)
    private void advanceBedrockMiningPause(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$miningPause > 0) {
            this.viaFabricPlusBedrock$miningPause--;
        }
    }

    @WrapOperation(method = "continueDestroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;startDestroyBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 1)
    private boolean beginBedrockContinuation(final MultiPlayerGameMode mode, final BlockPos position,
                                             final Direction direction, final Operation<Boolean> original) {
        final boolean bedrock = BedrockInputPermissions.isBedrockConnection();
        final boolean retained = BedrockMiningInput.applies() && this.viaFabricPlusBedrock$completedTarget != null;
        if (retained && System.nanoTime() < this.viaFabricPlusBedrock$miningDeadline) {
            return false;
        }
        if (!retained && bedrock && this.viaFabricPlusBedrock$miningPause > 0) {
            return false;
        }
        final boolean newTarget = retained && !position.equals(this.viaFabricPlusBedrock$completedTarget);
        final boolean started;
        this.viaFabricPlusBedrock$automaticStart = true;
        try {
            started = original.call(mode, position, direction);
        } finally {
            this.viaFabricPlusBedrock$automaticStart = false;
        }
        if (started) {
            this.viaFabricPlusBedrock$completedTarget = null;
            this.viaFabricPlusBedrock$miningDeadline = 0;
        }
        // Retargeting initializes native progress; a fresh press already contributes in its start tick.
        return bedrock && started && this.isDestroying && !newTarget ? mode.continueDestroyBlock(position, direction) : started;
    }

    @WrapOperation(method = {"lambda$startDestroyBlock$1", "continueDestroyBlock"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"), require = 2)
    private float captureBedrockMiningRate(final BlockState state, final Player player, final BlockGetter level,
                                           final BlockPos position, final Operation<Float> original) {
        float rate = original.call(state, player, level, position);
        // Keep tool suitability, enchantments and player effects. Only the hardness divisor differs.
        if ((state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN)) && BedrockMiningInput.applies()) {
            rate *= state.getDestroySpeed(level, position) / 35F;
        }
        this.viaFabricPlusBedrock$miningRate = rate;
        return rate;
    }

    @ModifyConstant(method = "continueDestroyBlock", constant = @Constant(floatValue = 1F, ordinal = 2), require = 1)
    private float nativeBedrockCompletionThreshold(final float javaThreshold) {
        // The completion comparison follows the creative and tutorial progress constants.
        return BedrockInputPermissions.isBedrockConnection() ? 0.99999F : javaThreshold;
    }

    @ModifyConstant(method = "continueDestroyBlock", constant = @Constant(intValue = 5, ordinal = 1), require = 1)
    private int closeCompletedBedrockGesture(final int javaDelay) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return javaDelay;
        }
        if (BedrockMiningInput.applies()) {
            this.viaFabricPlusBedrock$completedTarget = this.destroyBlockPos.immutable();
            // Native applies no additional wait when one update can already break the block.
            this.viaFabricPlusBedrock$miningDeadline = System.nanoTime()
                    + (this.viaFabricPlusBedrock$miningRate >= 0.99999F ? 0 : 250_000_000L);
            this.viaFabricPlusBedrock$miningPause = 0;
        } else {
            // Old cores still require a closing input before a restored target can start again.
            this.viaFabricPlusBedrock$miningPause = 2;
        }
        return 0;
    }

}
