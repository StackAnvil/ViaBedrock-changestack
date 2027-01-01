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

import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockTerrainLight;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockWaterSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(FluidRenderer.class)
public abstract class MixinBedrockWaterSurface {

    @ModifyArgs(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/FluidRenderer;addFace(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;Lnet/minecraft/client/renderer/block/FluidRenderer$Output;FFFLorg/joml/Vector3fc;FFLorg/joml/Vector3fc;FFLorg/joml/Vector3fc;FFLorg/joml/Vector3fc;FFIIILnet/minecraft/core/Direction;Z)V"), require = 3)
    private void nativeWaterFace(final Args args, @Local(argsOnly = true) final BlockAndTintGetter level,
                                 @Local(argsOnly = true) final BlockPos position, @Local(argsOnly = true) final FluidState fluid) {
        if (!BedrockTerrainLight.active() || !fluid.is(FluidTags.WATER)) {
            return;
        }
        final Direction face = args.get(20);
        final boolean top = face == Direction.UP;
        final boolean side = face.getAxis().isHorizontal();
        final Vec3 flow = top ? fluid.getFlow(level, position) : Vec3.ZERO;
        final boolean still = !side && flow.x == 0.0 && flow.z == 0.0;
        // Keep a scalar fallback for renderers that consume the fluid output directly.
        float transparency = 0;
        int block = 0;
        int sky = 0;
        long corners = 0;
        for (int i = 0; i < 4; i++) {
            final int x = face == Direction.WEST ? 0 : face == Direction.EAST ? 1 : i & 1;
            final int z = face == Direction.NORTH ? 0 : face == Direction.SOUTH ? 1 : i >> 1;
            transparency += viaFabricPlusBedrock$transparency(position, x, z, side ? BedrockWaterSurface.SIDE_TRANSPARENCY : 1F);
            if (top) {
                final int light = BedrockWaterSurface.topVertexLight(level, position.getX() + x, position.getY() + 1, position.getZ() + z);
                corners |= BedrockWaterSurface.cornerLight(i, light);
                block += LightCoordsUtil.block(light);
                sky += LightCoordsUtil.sky(light);
            }
        }
        args.set(17, BedrockWaterSurface.color(args.get(17), still, transparency * 0.25F));
        if (top) {
            args.set(19, LightCoordsUtil.pack(block + 2 >> 2, sky + 2 >> 2));
            if (corners != (corners & 0xFFFFL) * 0x0001000100010001L) {
                args.set(1, BedrockWaterSurface.litOutput(args.get(1), corners));
            }
            args.set(21, BedrockWaterSurface.drawsTopUnderside(level.getBlockState(position.above())));
        } else {
            args.set(18, Math.round(255F * (side ? BedrockWaterSurface.SIDE_SHADE : BedrockWaterSurface.BOTTOM_SHADE)));
            args.set(19, LightCoordsUtil.getLightCoords(level, position.relative(face)));
        }
    }

    private static float viaFabricPlusBedrock$transparency(final BlockPos position, final int cornerX, final int cornerZ, final float share) {
        final ClientLevel biomes = Minecraft.getInstance().level;
        return share * BedrockWaterSurface.vertexTransparency(biomes == null ? null : biomes::getUncachedBiome, position.getX() + cornerX, position.getY(), position.getZ() + cornerZ);
    }

}
