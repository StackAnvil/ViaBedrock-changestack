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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class MixinBedrockFirstPersonVisibility {

    @WrapMethod(method = "submitHandsWithItems")
    private void nativeVisibility(final float partialTick, final PoseStack poses, final SubmitNodeCollector collector,
                                  final PlayerRenderState player, final FirstPersonHandsAndItemsRenderState items,
                                  final Operation<Void> original) {
        BedrockPlayerSkins.submitFirstPerson(partialTick, player.avatarRenderState, items,
                () -> original.call(partialTick, poses, collector, player, items));
    }

    @WrapOperation(method = "submitHandsWithItems", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V", ordinal = 0))
    private void nativePitch(final PoseStack poses, final Axis axis, final float angle, final Operation<Void> original) {
        original.call(poses, axis, BedrockPlayerSkins.firstPersonRotation(true, angle));
    }

    @WrapOperation(method = "submitHandsWithItems", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V", ordinal = 1))
    private void nativeYaw(final PoseStack poses, final Axis axis, final float angle, final Operation<Void> original) {
        original.call(poses, axis, BedrockPlayerSkins.firstPersonRotation(false, angle));
    }

    @Inject(method = "submitHandsWithItems", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V", ordinal = 1,
            shift = At.Shift.AFTER))
    private void nativeActor(final float partialTick, final PoseStack poses, final SubmitNodeCollector collector,
                             final PlayerRenderState player, final FirstPersonHandsAndItemsRenderState items,
                             final CallbackInfo callback) {
        BedrockPlayerSkins.submitFirstPersonActor(poses, collector, player.avatarRenderState.lightCoords);
    }

    // The Bedrock shield has a separate blocking pose and no offhand attack transform.
    @ModifyExpressionValue(method = "submitHandsWithItems", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;swingAnimation:F"))
    private float offhandShieldSwing(final float swing, @Local(argsOnly = true) final FirstPersonHandsAndItemsRenderState items) {
        if (swing != 0F && items.attackHand == InteractionHand.OFF_HAND && items.offHandItem.is(Items.SHIELD)
                && BedrockInputPermissions.isBedrockConnection() && FeelFeature.NATIVE_PLAYER_ANIMATIONS.enabled()) {
            return 0F;
        }
        return swing;
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void nativeItem(final PlayerRenderState player, final FirstPersonHandsAndItemsRenderState items,
                            final float partialTick, final float pitch, final InteractionHand hand,
                            final float swing, final ItemStack stack, final float height,
                            final PoseStack poses, final SubmitNodeCollector collector, final int light, final CallbackInfo callback) {
        if (BedrockPlayerSkins.firstPersonItemSubmitted(hand)) {
            callback.cancel();
        }
    }

    @Inject(method = "submitPlayerHand", at = @At("HEAD"), cancellable = true)
    private void nativeHand(final CallbackInfo callback) {
        if (BedrockPlayerSkins.firstPersonActorSubmitted()) {
            callback.cancel();
        }
    }

}
