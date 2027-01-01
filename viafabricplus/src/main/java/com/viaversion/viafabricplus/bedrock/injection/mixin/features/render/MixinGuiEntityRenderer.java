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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeStructurePreview;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeEquipmentPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Corrects only native GUI actor frames inside Minecraft's ordinary entity submission. */
@Mixin(GuiEntityRenderer.class)
public abstract class MixinGuiEntityRenderer {

    @WrapOperation(method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void playerModel(final EntityRenderDispatcher dispatcher, final EntityRenderState state,
                             final CameraRenderState camera, final double x, final double y, final double z,
                             final PoseStack pose, final SubmitNodeCollector collector, final Operation<Void> original) {
        if (state instanceof NativeStructurePreview.Frame frame) {
            frame.submit(dispatcher, camera, pose, collector);
            return;
        }
        final var context = BedrockGuiActorContext.frame(state);
        if (context == null) {
            original.call(dispatcher, state, camera, x, y, z, pose, collector);
            return;
        }
        pose.pushPose();
        try {
            context.transform(pose);
            original.call(dispatcher, state, camera, x, y, z, pose, collector);
        } finally {
            pose.popPose();
        }
    }

    @WrapMethod(method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V")
    private void nativePerspective(final GuiEntityRenderState state, final PoseStack pose,
                                   final SubmitNodeCollector collector, final Operation<Void> original) {
        final var context = BedrockGuiActorContext.frame(state.renderState());
        if (context == null) {
            original.call(state, pose, collector);
            return;
        }
        pose.pushPose();
        try {
            // PIP starts with (width,width,-width); native uses (width,-width,1).
            BedrockGuiActorContext.correctPose(pose, state.scale(), Minecraft.getInstance().getWindow().getGuiScale());
            context.scoped(() -> {
                original.call(state, pose, collector);
                return null;
            });
        } finally {
            pose.popPose();
        }
    }

    @WrapOperation(method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Lighting;setupFor(Lcom/mojang/blaze3d/platform/Lighting$Entry;)V"))
    private void nativePreviewLighting(final Lighting lighting, final Lighting.Entry entry, final Operation<Void> original,
                                       @Local(argsOnly = true) final GuiEntityRenderState state) {
        original.call(lighting, NativeEquipmentPreview.lighting(state.renderState(), entry));
    }

}
