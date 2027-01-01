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
package com.viaversion.viafabricplus.bedrock.injection.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.block.BedrockCustomBlocks;
import com.viaversion.viafabricplus.bedrock.block.BedrockSodiumLightData;
import com.viaversion.viafabricplus.bedrock.block.BedrockSodiumQuad;
import com.viaversion.viafabricplus.bedrock.block.BedrockTerrainLighting;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext", remap = false)
public abstract class MixinSodiumBlockLighting {

    @Shadow
    protected BlockAndTintGetter level;
    @Shadow
    protected BlockState state;

    @WrapOperation(method = "shadeQuad", at = @At(value = "INVOKE", target =
            "Lnet/caffeinemc/mods/sodium/client/model/light/LightPipeline;calculate(Lnet/caffeinemc/mods/sodium/client/model/quad/ModelQuadView;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/model/light/data/QuadLightData;Lnet/minecraft/core/Direction;Lnet/minecraft/core/Direction;Lnet/minecraft/core/Direction;Z)V"))
    private void nativeMaterialLight(@Coerce final Object pipeline, @Coerce final Object input, final BlockPos pos,
                                     @Coerce final Object output, final Direction cullFace, final Direction lightFace,
                                     final Direction shadeDirection, final boolean enhanced, final Operation<Void> original) {
        final BedrockSodiumQuad quad = (BedrockSodiumQuad) input;
        final var material = quad.viaFabricPlusBedrock$lighting();
        if (material == null || BedrockCustomBlocks.current(this.state) == null) {
            original.call(pipeline, input, pos, output, cullFace, lightFace, shadeDirection, enhanced);
            return;
        }
        final BedrockSodiumLightData corners = (BedrockSodiumLightData) output;
        BedrockTerrainLighting.prepare(this.level, this.state, pos, material, lightFace, shadeDirection,
                quad::posByIndex, (vertex, light, shade) -> {
                    corners.viaFabricPlusBedrock$light()[vertex] = light;
                    corners.viaFabricPlusBedrock$brightness()[vertex] = shade;
                });
    }

}
