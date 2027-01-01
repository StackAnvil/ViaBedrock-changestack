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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.block;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.viaversion.viafabricplus.bedrock.block.BedrockBlockFace;
import com.viaversion.viafabricplus.bedrock.block.BedrockCustomBlocks;
import com.viaversion.viafabricplus.bedrock.block.BedrockTerrainLighting;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.pistonmaster.stackanvil.blocks.CustomBlockLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockModelLighter.class)
public abstract class MixinCustomBlockLighting {

    @Inject(method = "prepareQuadAmbientOcclusion", at = @At("HEAD"), cancellable = true)
    private void nativeAmbientCorners(final BlockAndTintGetter level, final BlockState state, final BlockPos pos,
                                       final BakedQuad quad, final QuadInstance instance, final CallbackInfo ci) {
        final CustomBlockLighting material = lighting(state, quad);
        if (material != null) {
            prepareNativeFace(level, state, pos, quad, instance, material);
            ci.cancel();
        }
    }

    @Inject(method = "prepareQuadFlat", at = @At("HEAD"), cancellable = true)
    private void nativeFlatCorners(final BlockAndTintGetter level, final BlockState state, final BlockPos pos,
                                         final int lightCoords, final BakedQuad quad, final QuadInstance instance, final CallbackInfo ci) {
        final CustomBlockLighting material = lighting(state, quad);
        if (material != null) {
            // Use the authored material's corner inputs when Java selects flat lighting.
            prepareNativeFace(level, state, pos, quad, instance, material);
            ci.cancel();
        }
    }

    @Unique
    private static void prepareNativeFace(final BlockAndTintGetter level, final BlockState state, final BlockPos pos,
                                          final BakedQuad quad, final QuadInstance instance, final CustomBlockLighting material) {
        BedrockTerrainLighting.prepare(level, state, pos, material, quad.direction(), quad.materialInfo().shadeDirectionOverride(),
                (vertex, axis) -> quad.position(vertex).get(axis), (vertex, light, shade) -> {
                    instance.setLightCoords(vertex, light);
                    instance.setBrightness(vertex, (short) Math.round(shade * 255F));
                });
    }

    @Unique
    private static CustomBlockLighting lighting(final BlockState state, final BakedQuad quad) {
        return BedrockCustomBlocks.current(state) == null ? null : ((BedrockBlockFace) (Object) quad).viaFabricPlusBedrock$lighting();
    }

}
