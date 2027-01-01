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
import com.viaversion.viafabricplus.bedrock.render.light.BedrockTerrainLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sodium meshes terrain and fluids with its own smooth light blend instead of {@code BlockModelLighter}, so it needs
 * the same native vertex rule. Its cache keeps emissive cells at their stored light and flags them separately.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.model.light.smooth.AoFaceData", remap = false)
public abstract class MixinSodiumTerrainVertexLight {

    @WrapOperation(method = "initLightData", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/model/light/smooth/AoFaceData;calculateCornerBrightness(IIIIZZZZ)I"))
    private int nativeVertexLight(final int first, final int second, final int third, final int fourth, final boolean firstEmissive,
                                  final boolean secondEmissive, final boolean thirdEmissive, final boolean fourthEmissive,
                                  final Operation<Integer> original) {
        if (!BedrockTerrainLight.active()) {
            return original.call(first, second, third, fourth, firstEmissive, secondEmissive, thirdEmissive, fourthEmissive);
        }
        return BedrockTerrainLight.vertexLight(first, second, third, fourth, firstEmissive, secondEmissive, thirdEmissive, fourthEmissive);
    }

}
