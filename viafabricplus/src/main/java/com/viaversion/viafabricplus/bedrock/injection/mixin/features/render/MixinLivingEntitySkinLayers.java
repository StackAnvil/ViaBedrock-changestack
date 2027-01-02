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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerAttachables;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.LightCoordsUtil;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class MixinLivingEntitySkinLayers {

    @WrapOperation(
            method = "submit",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private void bedrockSkinLayer(
            final RenderLayer<EntityRenderState, ?> layer,
            final PoseStack poses,
            final SubmitNodeCollector collector,
            final int light,
            final EntityRenderState state,
            final float yaw,
            final float pitch,
            final Operation<Void> original) {
        int itemLight = light;
        if (state instanceof AvatarRenderState avatar) {
            if (layer instanceof HumanoidArmorLayer<?, ?, ?>
                    && ((BedrockPlayerAttachables.State) avatar).bedrockArmorHidden()) {
                return;
            }
            final var flags = BedrockPlayerSkins.options(avatar.skin).rendering();
            final boolean attachables = flags.getOrDefault("enable_attachables", true);
            if ((layer instanceof HumanoidArmorLayer<?, ?, ?> || layer instanceof WingsLayer<?, ?>)
                    && (!attachables || flags.getOrDefault("hide_armor", false))) {
                return;
            }
            if (layer instanceof WingsLayer<?, ?>) {
                final var gui = BedrockGuiActorContext.frame(avatar);
                if (gui != null && gui.wingTransform() != null) {
                    poses.pushPose();
                    try {
                        poses.mulPose(gui.wingTransform());
                        original.call(layer, poses, collector, itemLight, state, yaw, pitch);
                    } finally {
                        poses.popPose();
                    }
                    return;
                }
            }
            if (layer instanceof ItemInHandLayer<?, ?>) {
                if (!attachables) {
                    return;
                }
                if (flags.getOrDefault("held_item_ignores_lighting", false)) {
                    itemLight = LightCoordsUtil.FULL_BRIGHT;
                }
            } else if (layer instanceof CustomHeadLayer<?, ?> && !attachables) {
                return;
            }
        }
        original.call(layer, poses, collector, itemLight, state, yaw, pitch);
    }

}
