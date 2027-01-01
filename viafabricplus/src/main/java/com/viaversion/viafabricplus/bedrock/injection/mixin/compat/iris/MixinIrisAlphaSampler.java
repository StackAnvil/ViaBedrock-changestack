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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisAlpha;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisSamplers;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.samplers.IrisSamplers", remap = false)
public abstract class MixinIrisAlphaSampler {

    @WrapOperation(method = "addLevelSamplers", at = @At(value = "INVOKE",
        target = "Lnet/irisshaders/iris/gl/sampler/SamplerHolder;addExternalSampler(I[Ljava/lang/String;)V"))
    private static void viaFabricPlusBedrock$source(final SamplerHolder samplers, final int unit, final String[] names,
                                      final Operation<Void> original) {
        original.call(samplers, unit, names);
        if (unit == 0) {
            // Register separately: a gtexture override must not replace the native source as well.
            samplers.addExternalSampler(0, BedrockIrisAlpha.SAMPLER);
            BedrockIrisSamplers.EXTERNAL.forEach((name, external) -> {
                if (samplers.hasSampler(name)) {
                    samplers.addExternalSampler(external, name);
                }
            });
        }
    }

}
