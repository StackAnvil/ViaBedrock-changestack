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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.render.BedrockAvatarFrames;
import com.viaversion.viafabricplus.bedrock.render.BedrockEquippedAttachableLayer;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerAnimationState;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerAttachables;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.render.BlockSeatPayload;
import com.viaversion.viafabricplus.bedrock.render.BedrockShoulderParrots;

import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class MixinAvatarAnimationRenderer extends LivingEntityRenderer<Avatar, AvatarRenderState, PlayerModel> {

    protected MixinAvatarAnimationRenderer(final EntityRendererProvider.Context context,
                                          final PlayerModel model, final float shadowRadius) {
        super(context, model, shadowRadius);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void equippedLayer(final CallbackInfo ci) {
        this.addLayer(new BedrockEquippedAttachableLayer((AvatarRenderer<?>) (Object) this));
    }

    @Inject(
            method =
                    "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void animationPose(
            final Avatar entity,
            final AvatarRenderState state,
            final float partialTick,
            final CallbackInfo ci) {
        // Use the translucent head without a shadow, including the local player under a server camera.
        if (state.isSpectator && entity instanceof AbstractClientPlayer && BedrockInputPermissions.isBedrockConnection()) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = false;
        }
        // Client skin mods can override getSkin() after this add-on. Restore the installed Bedrock skin by UUID
        // so the renderer, first-person hand and texture lookups all read the same identity.
        if (BlockSeatPayload.riding(entity)) {
            state.isPassenger = true;
        }
        state.skin = BedrockPlayerSkins.skin(entity.getUUID(), state.skin);
        ((BedrockPlayerAttachables.State) state).bedrockArmorHidden(BedrockPlayerAttachables.armorHidden(entity));
        BedrockShoulderParrots.extract(entity, state);
        BedrockPlayerSkins.extractPitch(entity, state, partialTick);
        BedrockGuiActorContext.extracted(state);
        // The pose and every attachable read the same actor queries, so extract them once per avatar frame.
        final var queries = BedrockPlayerSkins.actorQueries(entity, state, partialTick);
        // World avatars sample together after extraction; avatars outside a world pass finish here.
        BedrockAvatarFrames.pose(entity.getUUID(), () -> BedrockPlayerSkins.preparePose(entity, state, partialTick, queries), pose -> {
            ((BedrockPlayerAnimationState) state).bedrockAnimationPose(pose);
            ((BedrockPlayerAnimationState) state).bedrockBodyVisibility(BedrockPlayerSkins.bodyVisibility(entity.getUUID()));
            ((BedrockPlayerAttachables.State) state).bedrockAttachables(BedrockPlayerAttachables.extract(entity, state, partialTick, queries));
        });
    }

}
