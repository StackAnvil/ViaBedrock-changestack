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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.input;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockActorUse;
import com.viaversion.viafabricplus.bedrock.input.BedrockItemUse;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinItemUseControl {

    @Unique
    private boolean viaFabricPlusBedrock$frameRepeat;
    @Unique
    private boolean viaFabricPlusBedrock$freshPress;

    @Shadow
    protected abstract void pick(float partialTick);

    @Shadow
    protected abstract void startUseItem();

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void keepLoadedCrossbowUntilPress(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        if (!BedrockItemUse.admitsUse(this.viaFabricPlusBedrock$freshPress)) {
            ci.cancel();
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void beginItemUse(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        BedrockItemUse.begin(this.viaFabricPlusBedrock$freshPress);
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 0))
    private void beginFreshPress(final Minecraft client, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(client);
            return;
        }
        final HitResult visible = client.hitResult;
        client.hitResult = BedrockItemUse.ledgeHit(visible);
        this.viaFabricPlusBedrock$freshPress = true;
        try {
            original.call(client);
        } finally {
            this.viaFabricPlusBedrock$freshPress = false;
            client.hitResult = visible;
        }
    }

    @ModifyExpressionValue(method = "startUseItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/HitResult;getType()Lnet/minecraft/world/phys/HitResult$Type;"))
    private HitResult.Type retainHeldUseRoute(final HitResult.Type original, @Local final InteractionHand hand) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return original;
        }
        return BedrockItemUse.hitType(original, hand);
    }

    @WrapOperation(method = "startUseItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult retainBuildPath(final MultiPlayerGameMode gameMode, final LocalPlayer player,
                                               final InteractionHand hand, final BlockHitResult hit,
                                               final Operation<InteractionResult> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return original.call(gameMode, player, hand, hit);
        }
        final BlockHitResult selected = BedrockItemUse.blockHit(hit, this.viaFabricPlusBedrock$frameRepeat);
        return selected == null ? InteractionResult.FAIL
            : BedrockItemUse.blockResult(original.call(gameMode, player, hand, selected), hand);
    }

    @WrapOperation(method = "startUseItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult admitAirUse(final MultiPlayerGameMode gameMode, final Player player,
                                          final InteractionHand hand, final Operation<InteractionResult> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return original.call(gameMode, player, hand);
        }
        if (!BedrockItemUse.beginAirUse(hand, player.getItemInHand(hand))) {
            return InteractionResult.PASS;
        }
        BedrockItemUse.beginItemPrediction(hand, player.getItemInHand(hand));
        final InteractionResult result = original.call(gameMode, player, hand);
        BedrockItemUse.airResult(hand);
        return result;
    }

    @Inject(method = "tick", at = @At(value = "FIELD",
        target = "Lnet/minecraft/network/protocol/game/ServerboundClientTickEndPacket;INSTANCE:Lnet/minecraft/network/protocol/game/ServerboundClientTickEndPacket;"))
    private void reportHoveredActorBeforeTickEnd(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        BedrockActorUse.reportHoveredActor((Minecraft) (Object) this);
    }

    @WrapOperation(method = "startUseItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/EntityHitResult;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult continueUnansweredActorUse(final MultiPlayerGameMode gameMode, final Player player, final Entity entity,
                                                         final EntityHitResult hit, final InteractionHand hand,
                                                         final Operation<InteractionResult> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return original.call(gameMode, player, entity, hit, hand);
        }
        BedrockActorUse.reportHoveredActor((Minecraft) (Object) this);
        return BedrockActorUse.result(entity, hand, player.getItemInHand(hand), original.call(gameMode, player, entity, hit, hand));
    }

    @Inject(method = "startUseItem", at = @At("RETURN"))
    private void retainNativeRepeatDelay(final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        BedrockItemUse.attempted();
    }

    @ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/Minecraft;rightClickDelay:I"))
    private int repeatHeldUseFromFrames(final int original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return original;
        }
        return BedrockItemUse.repeatsFromFrames() ? 1 : original;
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/MouseHandler;handleAccumulatedMovement()V", shift = At.Shift.AFTER))
    private void repeatAfterCameraInput(final boolean renderLevel, final CallbackInfo ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        BedrockItemUse.refresh();
        final var client = (Minecraft) (Object) this;
        final var player = client.player;
        if (player != null && !player.isUsingItem() && BedrockItemUse.frameReady()) {
            this.pick(1F);
            // Use a line target for this repeat only; the crosshair keeps showing the air or entity hit.
            final HitResult visible = client.hitResult;
            client.hitResult = BedrockItemUse.repeatHit(visible);
            this.viaFabricPlusBedrock$frameRepeat = true;
            try {
                this.startUseItem();
            } finally {
                this.viaFabricPlusBedrock$frameRepeat = false;
                client.hitResult = visible;
            }
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void releaseBeforeDisconnect(final Screen screen, final boolean transferring, final boolean skipSaving, final CallbackInfo ci) {
        BedrockItemUse.release();
    }

}
