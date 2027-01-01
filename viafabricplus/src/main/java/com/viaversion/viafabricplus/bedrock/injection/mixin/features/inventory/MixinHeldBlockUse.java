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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.inventory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockItemUse;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
public abstract class MixinHeldBlockUse {

    @WrapOperation(method = "performUseItemOn", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;isSecondaryUseActive()Z"))
    private boolean suppressBlockInteraction(final LocalPlayer player, final Operation<Boolean> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return original.call(player);
        }
        return BedrockItemUse.suppressInteraction() || original.call(player);
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void restrictSnappedTargets(final LocalPlayer player, final InteractionHand hand, final BlockHitResult hit,
                                       final CallbackInfoReturnable<InteractionResult> cir) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        if (!BedrockItemUse.allows(hit.getBlockPos(), player.level().getBlockState(hit.getBlockPos()))) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(method = "performUseItemOn", at = @At("HEAD"))
    private void beginLocalPrediction(final LocalPlayer player, final InteractionHand hand, final BlockHitResult hit,
                                      final CallbackInfoReturnable<InteractionResult> cir) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        BedrockItemUse.beginPrediction(hit);
    }

    @Inject(method = "performUseItemOn", at = @At("RETURN"), cancellable = true)
    private void retainLocalResult(final LocalPlayer player, final InteractionHand hand, final BlockHitResult hit,
                                  final CallbackInfoReturnable<InteractionResult> cir) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        // Bedrock consumes a bucket pickup on the source block. Java would retry it as an air use.
        if (cir.getReturnValue() == InteractionResult.PASS && hand == InteractionHand.MAIN_HAND
                && player.getMainHandItem().is(Items.BUCKET)
                && player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof LiquidBlock
                && player.level().getFluidState(hit.getBlockPos()).isSource()) {
            if (player.getAbilities().mayBuild) {
                cir.setReturnValue(InteractionResult.SUCCESS);
            } else {
                BedrockItemUse.denyBucketPickup();
            }
        }
        BedrockItemUse.predicted(cir.getReturnValue().consumesAction());
    }

    @WrapOperation(method = "startPrediction", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void sendLocalItemPrediction(final ClientPacketListener connection, final Packet<?> packet, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(connection, packet);
            return;
        }
        if (packet instanceof ServerboundUseItemOnPacket use) {
            BedrockItemUse.sendPrediction(use.sequence());
        } else if (packet instanceof ServerboundUseItemPacket use) {
            // Local item prediction has finished; send its result before the concluding use packet.
            BedrockItemUse.sendItemPrediction(use.sequence(), use.hand());
        }
        original.call(connection, packet);
    }

}
