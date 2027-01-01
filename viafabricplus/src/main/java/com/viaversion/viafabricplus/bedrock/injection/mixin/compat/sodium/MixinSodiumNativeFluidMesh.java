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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockNativeBlocks;
import com.viaversion.viafabricplus.bedrock.render.BedrockFluidRendering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
public abstract class MixinSodiumNativeFluidMesh {

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState captureNativeLayers(@Coerce final Object level, final int x, final int y, final int z,
                                        final Operation<BlockState> original, @Share("bedrockFluid") final LocalRef<FluidState> fluid,
                                        @Share("bedrockPlant") final LocalRef<BlockState> plant) {
        final var primary = original.call(level, x, y, z);
        fluid.set(BedrockFluidRendering.fluid((BlockGetter) level, x, y, z, primary.getFluidState()));
        plant.set(BedrockNativeBlocks.snowloggedPlant((BlockGetter) level, x, y, z, primary));
        return primary;
    }

    @ModifyExpressionValue(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z"))
    private boolean skipEmptyCell(final boolean original,
                                  @Share("bedrockFluid") final LocalRef<FluidState> fluid) {
        return original && fluid.get().isEmpty();
    }

    @ModifyExpressionValue(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState nativeFluid(final FluidState original,
                                   @Share("bedrockFluid") final LocalRef<FluidState> fluid) {
        return fluid.get();
    }

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"))
    private void renderSnowloggedPlant(@Coerce final Object renderer, final BlockStateModel model, final BlockState state,
                                       final BlockPos position, final BlockPos origin, final Operation<Void> original,
                                       @Share("bedrockPlant") final LocalRef<BlockState> plant) {
        original.call(renderer, model, state, position, origin);
        final var extra = plant.get();
        if (extra != null) {
            final var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
            original.call(renderer, models.get(extra), extra, position, origin);
        }
    }

}
