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

import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderEmission;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisEmission;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.programs.ShaderMap", remap = false)
public abstract class MixinIrisEmissionLookup {

    @Inject(method = "getShader", at = @At("HEAD"), cancellable = true)
    private void viaFabricPlusBedrock$bodyVertexStages(final ShaderKey key, final CallbackInfoReturnable<ExtendedShader> callback) {
        final var body = BedrockShaderEmission.bodyPipeline(BedrockShaderPipelines.compiling());
        if (body == null || ShadowRenderingState.areShadowsCurrentlyBeingRendered()
                || !(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline world)) {
            return;
        }
        final var bodyKey = IrisPipelines.getPipeline(world, body);
        if (bodyKey == null) {
            return;
        }
        final ExtendedShader program = ((BedrockIrisEmission) world).viaFabricPlusBedrock$emissionProgram(bodyKey, key);
        if (program != null) {
            callback.setReturnValue(program);
        }
    }

}
