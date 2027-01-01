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

import com.viaversion.viafabricplus.bedrock.block.BedrockBlockFace;
import com.viaversion.viafabricplus.bedrock.block.BedrockSodiumQuad;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl", remap = false)
public abstract class MixinSodiumMutableQuad {

    @Inject(method = "clear", at = @At("RETURN"))
    private void clearNativeMaterial(final CallbackInfo ci) {
        ((BedrockSodiumQuad) this).viaFabricPlusBedrock$lighting(null);
    }

    @Inject(method = "fromBakedQuad", at = @At("RETURN"))
    private void retainNativeMaterial(final BakedQuad source, final CallbackInfoReturnable<?> cir) {
        ((BedrockSodiumQuad) this).viaFabricPlusBedrock$lighting(((BedrockBlockFace) (Object) source).viaFabricPlusBedrock$lighting());
    }

    @Inject(method = "copyFrom", at = @At("RETURN"))
    private void copyNativeMaterial(@Coerce final Object source, final CallbackInfoReturnable<?> cir) {
        ((BedrockSodiumQuad) this).viaFabricPlusBedrock$lighting(((BedrockSodiumQuad) source).viaFabricPlusBedrock$lighting());
    }

}
