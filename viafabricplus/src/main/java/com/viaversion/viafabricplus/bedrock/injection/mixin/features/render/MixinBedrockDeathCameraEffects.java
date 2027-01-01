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

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraPosition;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class MixinBedrockDeathCameraEffects {

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void retainNativeDeathOrientation(final CameraRenderState camera, final PoseStack poses, final CallbackInfo ci) {
        if (BedrockCameraPosition.defaultDeathActive()) {
            ci.cancel();
        }
    }

    /**
     * Java rolls the view up to 40 degrees while the camera's player dies. Native has no death roll: with a server free
     * camera set, a native 1.26.60.5 death keeps the same level view.
     */
    @WrapWithCondition(method = "bobHurt", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V", ordinal = 0), require = 1, allow = 1)
    private boolean skipJavaDeathRoll(final PoseStack poses, final Axis axis, final float degrees) {
        return !BedrockCameraPosition.usesBedrockCamera();
    }

}
