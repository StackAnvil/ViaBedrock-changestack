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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.particle;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.viaversion.viafabricplus.ViaFabricPlus;
import net.minecraft.client.renderer.entity.ElderGuardianRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "net.minecraft.client.particle.ElderGuardianParticleGroup$ElderGuardianParticleRenderState")
public abstract class MixinElderGuardianParticleRenderState {

    @WrapOperation(method = "fromParticle", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V"))
    private static void positionApparition(final PoseStack pose, final Axis axis, final float angle, final Operation<Void> original,
                                           @Local(ordinal = 1) final float progress) {
        if (!BedrockProtocolVersion.BEDROCK_LATEST.equals(ViaFabricPlus.api().targetVersion())) {
            original.call(pose, axis, angle);
            return;
        }

        final float phase = progress * 2F - 1F;
        final float pitch = phase * phase * phase;
        final float wobble = 1F - Math.abs(pitch);
        original.call(pose, axis, 90F * pitch);
        // Bedrock positions the apparition in camera space before Java scales the model.
        pose.translate(0F, 0.5F, -3F);
        pose.rotateDegrees(Axis.ZP, 2F * wobble * wobble * Mth.sin(progress * 50F));
    }

    @WrapOperation(method = "fromParticle", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private static void scaleApparition(final PoseStack pose, final float x, final float y, final float z, final Operation<Void> original) {
        if (!BedrockProtocolVersion.BEDROCK_LATEST.equals(ViaFabricPlus.api().targetVersion())) {
            original.call(pose, x, y, z);
            return;
        }

        // Java bakes the elder scale around the feet. Align its head center with Bedrock's half-block pivot.
        final float headCenter = (16F * 2.35F + 24.016F * (1F - 2.35F)) / 16F;
        pose.translate(0F, headCenter - 0.5F, 0F);
        original.call(pose, 1F, -1F, -1F);
    }

    @ModifyArg(method = "fromParticle", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;colorFromFloat(FFFF)I"), index = 0)
    private static float apparitionOpacity(final float alpha) {
        return BedrockProtocolVersion.BEDROCK_LATEST.equals(ViaFabricPlus.api().targetVersion()) ? 0.3F : alpha;
    }

    @ModifyExpressionValue(method = "fromParticle", at = @At(value = "FIELD", target = "Lnet/minecraft/client/particle/ElderGuardianParticle;renderType:Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private static RenderType apparitionFaces(final RenderType original) {
        // Drawing both sides compounds the ghost opacity.
        return BedrockProtocolVersion.BEDROCK_LATEST.equals(ViaFabricPlus.api().targetVersion())
                ? RenderTypes.entityTranslucentCull(ElderGuardianRenderer.GUARDIAN_ELDER_LOCATION) : original;
    }

    @WrapWithCondition(method = "fromParticle", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private static boolean useJavaOffset(final PoseStack pose, final float x, final float y, final float z) {
        return !BedrockProtocolVersion.BEDROCK_LATEST.equals(ViaFabricPlus.api().targetVersion());
    }

}
