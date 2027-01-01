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
package com.viaversion.viafabricplus.bedrock.injection.mixin.compat.iris;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Let Iris select the matching world, hand and shadow programs for native vertex buffers. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.IrisPipelines", remap = false)
public abstract class MixinIrisPipelines {

    // Iris repeats the lookup with an explicit phase when the world pass binds the draw.
    @ModifyVariable(method = "getPipeline*", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static RenderPipeline viaFabricPlusBedrock$shaderEquivalent(final RenderPipeline pipeline) {
        return BedrockShaderPipelines.equivalent(pipeline);
    }

}
