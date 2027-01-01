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

import com.viaversion.viafabricplus.bedrock.render.light.BedrockSodiumQuadFace;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockTerrainLight;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emits Sodium's terrain quads in the native triangle split. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class MixinSodiumTerrainQuadSplit {

    @Unique
    private Direction viaFabricPlusBedrock$splitFace;

    @Inject(method = "bufferQuad", at = @At("HEAD"))
    private void nativeSplitFace(@Coerce final Object quad, final float[] brightness, @Coerce final Object material, final CallbackInfo ci) {
        this.viaFabricPlusBedrock$splitFace = BedrockTerrainLight.active() ? ((BedrockSodiumQuadFace) quad).sodium$getLightFace() : null;
    }

    @ModifyArg(method = "bufferQuad", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/model/quad/properties/ModelQuadOrientation;getVertexIndex(I)I"))
    private int nativeVertex(final int vertex) {
        return this.viaFabricPlusBedrock$splitFace == null ? vertex : BedrockTerrainLight.quadVertex(this.viaFabricPlusBedrock$splitFace, vertex);
    }

}
