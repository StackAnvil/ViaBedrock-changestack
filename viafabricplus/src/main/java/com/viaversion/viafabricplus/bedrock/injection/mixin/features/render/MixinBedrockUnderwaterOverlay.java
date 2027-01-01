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

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.render.fog.BedrockFog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The 1.26.60.5 client has no underwater screen texture. Its vanilla textures/misc holds no underwater image and the
 * executable references none, and blind frames under water are black. Java's tinted textures/misc/underwater.png quad
 * would lift them to about (1, 2, 4) at noon.
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class MixinBedrockUnderwaterOverlay {

    @Inject(method = "submitWater", at = @At("HEAD"), cancellable = true, require = 1)
    private static void hideUnderNativeWaterFog(final PlayerRenderState.WaterOverlay overlay, final PoseStack poseStack,
                                                final SubmitNodeCollector collector, final CallbackInfo ci) {
        if (BedrockFog.nativeWater(Minecraft.getInstance().gameRenderer.mainCamera())) {
            ci.cancel();
        }
    }

}
