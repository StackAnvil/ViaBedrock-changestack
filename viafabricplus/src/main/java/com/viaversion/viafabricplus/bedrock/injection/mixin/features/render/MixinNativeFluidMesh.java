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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockNativeBlocks;
import com.viaversion.viafabricplus.bedrock.render.BedrockFluidRendering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionCompiler.class)
public abstract class MixinNativeFluidMesh {

    @WrapOperation(method = "compile", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState captureNativeLayers(final RenderSectionRegion level, final BlockPos position,
                                        final Operation<BlockState> original, @Share("bedrockFluid") final LocalRef<FluidState> fluid,
                                        @Share("bedrockPlant") final LocalRef<BlockState> plant) {
        final var primary = original.call(level, position);
        fluid.set(BedrockFluidRendering.fluid(level, position, primary.getFluidState()));
        plant.set(BedrockNativeBlocks.snowloggedPlant(level, position.getX(), position.getY(), position.getZ(), primary));
        return primary;
    }

    @ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z"))
    private boolean skipEmptyCell(final boolean original,
                                  @Share("bedrockFluid") final LocalRef<FluidState> fluid) {
        return original && fluid.get().isEmpty();
    }

    @ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState nativeFluid(final FluidState original,
                                   @Share("bedrockFluid") final LocalRef<FluidState> fluid) {
        return fluid.get();
    }

    @WrapOperation(method = "compile", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
    private void renderSnowloggedPlant(final ModelBlockRenderer renderer, final BlockQuadOutput output,
                                       final float x, final float y, final float z, final BlockAndTintGetter level,
                                       final BlockPos position, final BlockState state, final BlockStateModel model,
                                       final long seed, final Operation<Void> original,
                                       @Share("bedrockPlant") final LocalRef<BlockState> plant) {
        original.call(renderer, output, x, y, z, level, position, state, model, seed);
        final var extra = plant.get();
        if (extra != null) {
            final var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
            original.call(renderer, output, x, y, z, level, position, extra, models.get(extra), extra.getSeed(position));
        }
    }

}
