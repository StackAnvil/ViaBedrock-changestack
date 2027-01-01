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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockMiningInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinBedrockMiningInput {

    @Shadow
    private int missTime;
    @Unique
    private int viaFabricPlusBedrock$frameTarget = -1;

    @Inject(method = "startAttack", at = @At("HEAD"), require = 1)
    private void rememberEmptyFrame(final CallbackInfoReturnable<Boolean> cir) {
        final Minecraft client = (Minecraft) (Object) this;
        this.viaFabricPlusBedrock$frameTarget = BedrockMiningInput.applies() && client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof ItemFrame frame && frame.getItem().isEmpty() ? frame.getId() : -1;
    }

    @WrapOperation(method = "startAttack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;startDestroyBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 1)
    private boolean reportDeniedAdventureClick(final MultiPlayerGameMode mode, final BlockPos position,
                                                final Direction direction, final Operation<Boolean> original) {
        final boolean started = original.call(mode, position, direction);
        if (!started) {
            BedrockMiningInput.abortRestrictedClick(position);
        }
        return started;
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true, require = 1)
    private void reportBedrockMiningInput(final boolean attacking, final CallbackInfo ci) {
        final Minecraft client = (Minecraft) (Object) this;
        final boolean held = attacking && (this.missTime <= 0 || BedrockMiningInput.applies()) && client.player != null
                && !client.player.isUsingItem() && client.level != null;
        // A bucket can target a source, but holding attack on it cannot advance a block break.
        if (held && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && client.player.getMainHandItem().is(Items.BUCKET) && BedrockMiningInput.applies()
                && client.level.getBlockState(hit.getBlockPos()).getBlock() instanceof LiquidBlock
                && client.level.getFluidState(hit.getBlockPos()).isSource()) {
            this.viaFabricPlusBedrock$frameTarget = -1;
            BedrockMiningInput.send(false, false);
            client.gameMode.stopDestroyBlock();
            ci.cancel();
            return;
        }
        final boolean holdingFrame = held && this.viaFabricPlusBedrock$frameTarget != -1 && client.hitResult instanceof EntityHitResult target
                && target.getEntity().getId() == this.viaFabricPlusBedrock$frameTarget;
        if (!holdingFrame) {
            this.viaFabricPlusBedrock$frameTarget = -1;
        }
        final boolean continuing = held && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && !client.level.getBlockState(hit.getBlockPos()).isAir();
        BedrockMiningInput.send(continuing, holdingFrame);
    }

    @ModifyExpressionValue(method = "continueAttack", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;missTime:I", opcode = Opcodes.GETFIELD), require = 1)
    private int continueBedrockMiningAfterMiss(final int missTime) {
        // A fresh press can hit air just before the server restores a block. Native resumes
        // held mining when the target returns; Java's attack miss timer must not block it.
        return BedrockMiningInput.applies() ? 0 : missTime;
    }

}
