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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockItemUse;
import com.viaversion.viafabricplus.bedrock.inventory.BedrockBucketInteraction;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MixinBucketInteraction {

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void collectBedrockFluid(final Player player, final InteractionHand hand,
                                    final CallbackInfoReturnable<InteractionResult> cir) {
        if (!BedrockInputPermissions.isBedrockConnection()
                || hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).is(Items.BUCKET)
                || !(player instanceof LocalPlayer localPlayer) || player.isSpectator()) {
            return;
        }
        final Vec3 eye = player.getEyePosition();
        final Vec3 end = eye.add(player.getViewVector(1F).scale(player.blockInteractionRange()));
        final var hit = BedrockBucketInteraction.sourceHit(player.level(), eye, end, CollisionContext.of(player));
        if (hit == null) {
            return;
        }
        // Java sends fluid pickup as use-in-air. Bedrock requires the source block hit.
        ((MultiPlayerGameMode) (Object) this).useItemOn(localPlayer, hand, hit);
        BedrockItemUse.pickedUpFluid();
        cir.setReturnValue(InteractionResult.SUCCESS);
    }

}
