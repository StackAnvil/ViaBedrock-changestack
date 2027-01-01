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

import com.viaversion.viafabricplus.bedrock.block.BedrockBlockFace;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.CuboidRotation;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FaceBakery.class)
public abstract class MixinBlockFaceBakery {

    @Inject(method = "bakeQuad(Lnet/minecraft/client/resources/model/ModelBaker;Lorg/joml/Vector3fc;Lorg/joml/Vector3fc;Lnet/minecraft/client/resources/model/cuboid/CuboidFace;Lnet/minecraft/client/resources/model/sprite/Material$Baked;Lnet/minecraft/core/Direction;Lnet/minecraft/client/renderer/block/dispatch/ModelState;Lnet/minecraft/client/resources/model/cuboid/CuboidRotation;Lnet/minecraft/core/Direction;I)Lnet/minecraft/client/resources/model/geometry/BakedQuad;", at = @At("RETURN"), cancellable = true)
    private static void retainNativeFace(final ModelBaker baker, final Vector3fc from, final Vector3fc to, final CuboidFace face,
                                           final Material.Baked material, final Direction direction, final ModelState state,
                                           final CuboidRotation rotation, final Direction shade, final int emission,
                                           final CallbackInfoReturnable<BakedQuad> cir) {
        final var rules = ((BedrockBlockFace) (Object) face).viaFabricPlusBedrock$cullingRules();
        final var lighting = ((BedrockBlockFace) (Object) face).viaFabricPlusBedrock$lighting();
        if (rules.isEmpty() && lighting == null) {
            return;
        }
        final BakedQuad original = cir.getReturnValue();
        // Keep native face identity separate from Java's interned geometry and materials.
        final BakedQuad quad = new BakedQuad(original.position0(), original.position1(), original.position2(), original.position3(),
            original.packedUV0(), original.packedUV1(), original.packedUV2(), original.packedUV3(), original.direction(), original.materialInfo());
        ((BedrockBlockFace) (Object) quad).viaFabricPlusBedrock$cullingRules(rules);
        ((BedrockBlockFace) (Object) quad).viaFabricPlusBedrock$lighting(lighting);
        cir.setReturnValue(quad);
    }

}
