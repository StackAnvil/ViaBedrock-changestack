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
import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.render.BedrockFluidRendering;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FluidRenderer.class)
public abstract class MixinNativeFluidNeighbors {

    @ModifyExpressionValue(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", ordinal = 0))
    private FluidState nativeDown(final FluidState original,
                                  @Local(argsOnly = true) final BlockAndTintGetter level,
                                  @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position.getX(), position.getY() - 1, position.getZ(), original);
    }

    @ModifyExpressionValue(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", ordinal = 1))
    private FluidState nativeUp(final FluidState original,
                                @Local(argsOnly = true) final BlockAndTintGetter level,
                                @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position.getX(), position.getY() + 1, position.getZ(), original);
    }

    @ModifyExpressionValue(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", ordinal = 2))
    private FluidState nativeNorth(final FluidState original,
                                   @Local(argsOnly = true) final BlockAndTintGetter level,
                                   @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position.getX(), position.getY(), position.getZ() - 1, original);
    }

    @ModifyExpressionValue(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", ordinal = 3))
    private FluidState nativeSouth(final FluidState original,
                                   @Local(argsOnly = true) final BlockAndTintGetter level,
                                   @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position.getX(), position.getY(), position.getZ() + 1, original);
    }

    @ModifyExpressionValue(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", ordinal = 4))
    private FluidState nativeWest(final FluidState original,
                                  @Local(argsOnly = true) final BlockAndTintGetter level,
                                  @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position.getX() - 1, position.getY(), position.getZ(), original);
    }

    @ModifyExpressionValue(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", ordinal = 5))
    private FluidState nativeEast(final FluidState original,
                                  @Local(argsOnly = true) final BlockAndTintGetter level,
                                  @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position.getX() + 1, position.getY(), position.getZ(), original);
    }

    @ModifyExpressionValue(method = "getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;)F",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState nativeHeight(final FluidState original,
                                    @Local(argsOnly = true) final BlockAndTintGetter level,
                                    @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position, original);
    }

    @ModifyExpressionValue(method = "getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)F",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState nativeAboveHeight(final FluidState original,
                                         @Local(argsOnly = true) final BlockAndTintGetter level,
                                         @Local(argsOnly = true) final BlockPos position) {
        return BedrockFluidRendering.fluid(level, position.getX(), position.getY() + 1, position.getZ(), original);
    }

}
