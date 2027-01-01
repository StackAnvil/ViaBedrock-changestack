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
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPicking;
import com.viaversion.viafabricplus.bedrock.render.BedrockNameTagAnchors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class MixinBedrockNameTagRenderer {

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void extractNativeNameTag(final Entity entity, final EntityRenderState state,
                                     final float partialTicks, final CallbackInfo ci) {
        final boolean directBedrock = ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST);
        if (!BedrockNameTagAnchors.styled(directBedrock)) {
            return;
        }
        if (directBedrock) {
            final var snapshot = BedrockNameTagAnchors.get(ViaFabricPlus.api().userConnection(), entity.getId(), entity.getUUID());
            if (snapshot != null) {
                state.nameTagAttachment = snapshot.attachment(state.nameTagAttachment);
                if (state.nameTag != null && BedrockNameTagAnchors.hidesName(snapshot, entity instanceof Player,
                        BedrockNameTagAnchors.lookedAt(Minecraft.getInstance().crosshairPickEntity, BedrockActorPicking::owner) == entity,
                        state.distanceToCameraSq)) {
                    state.nameTag = null;
                }
                // Java draws a discrete name depth tested only, like the native sneaking and flag 129 tags.
                if (snapshot.depthTested()) {
                    state.isDiscrete = true;
                }
            }
        } else {
            state.nameTagAttachment = BedrockNameTagAnchors.proxyAttachment(true, entity instanceof Interaction,
                    entity instanceof ArmorStand armorStand && armorStand.isMarker(),
                    entity.getBbHeight(), state.nameTagAttachment);
        }
        if (entity instanceof Player && state.scoreText != null && state.nameTag != null) {
            // Share the multiline background and keep the name's formatting out of the score.
            state.nameTag = Component.empty().append(state.nameTag).append("\n").append(state.scoreText);
            state.scoreText = null;
        }
    }

    @WrapOperation(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitNameTag(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/phys/Vec3;ILnet/minecraft/network/chat/Component;ZILnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void submitNativeNameTag(final SubmitNodeCollector collector, final PoseStack poses,
                                    final @Nullable Vec3 attachment, final int offset, final Component name,
                                    final boolean seeThrough, final int light, final CameraRenderState camera,
                                    final Operation<Void> original) {
        final boolean bedrock = BedrockNameTagAnchors.styled(ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST));
        original.call(collector, poses, attachment, offset, name, seeThrough,
                bedrock ? BedrockNameTagAnchors.light(!seeThrough, light) : light, camera);
    }

}
