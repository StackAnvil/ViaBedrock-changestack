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
import com.viaversion.viafabricplus.bedrock.block.BedrockSodiumLightData;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockSodiumFluidQuad;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockTerrainLight;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockWaterSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/** Sodium's fluid quads with the same native water faces as {@code MixinBedrockWaterSurface}. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
public abstract class MixinSodiumWaterSurface {

    @Shadow
    @Final
    private int[] quadColors;
    @Shadow
    @Final
    private float[] brightness;
    /** Whether the top face that updateQuad prepared last may draw its underside. */
    @Unique
    private boolean viaFabricPlusBedrock$topUnderside = true;

    // Sodium converts the colors to ABGR before this point; the change scales all three color channels alike and
    // replaces only the alpha byte, which is the top byte in both layouts.
    @Inject(method = "updateQuad", at = @At("TAIL"), locals = LocalCapture.CAPTURE_FAILHARD)
    private void nativeWaterSurface(@Coerce final Object quad, @Coerce final BlockAndTintGetter level, final BlockPos position,
                                    @Coerce final Object lighter, final Direction direction, @Coerce final Object facing,
                                    final float faceBrightness, @Coerce final Object colorProvider, final FluidState fluid,
                                    final CallbackInfo ci, final int normal, @Coerce final Object lightData) {
        final boolean nativeWater = BedrockTerrainLight.active() && fluid.is(FluidTags.WATER);
        if (direction == Direction.UP) {
            this.viaFabricPlusBedrock$topUnderside = !nativeWater || BedrockWaterSurface.drawsTopUnderside(level.getBlockState(position.above()));
        }
        if (!nativeWater) {
            return;
        }
        final boolean still;
        if (direction == Direction.UP) {
            final Vec3 flow = fluid.getFlow(level, position);
            still = flow.x == 0.0 && flow.z == 0.0;
        } else {
            still = direction == Direction.DOWN;
        }
        final BedrockSodiumFluidQuad vertices = (BedrockSodiumFluidQuad) quad;
        final int[] light = ((BedrockSodiumLightData) lightData).viaFabricPlusBedrock$light();
        final ClientLevel biomes = Minecraft.getInstance().level;
        final float share = direction.getAxis().isHorizontal() ? BedrockWaterSurface.SIDE_TRANSPARENCY : 1F;
        for (int i = 0; i < 4; i++) {
            final int cornerX = Math.round(vertices.sodium$getX(i));
            final int cornerZ = Math.round(vertices.sodium$getZ(i));
            final float transparency = share * BedrockWaterSurface.vertexTransparency(biomes == null ? null : biomes::getUncachedBiome, position.getX() + cornerX, position.getY(), position.getZ() + cornerZ);
            this.quadColors[i] = BedrockWaterSurface.color(this.quadColors[i], still, transparency);
        }
        if (direction != Direction.UP) {
            // Native side and bottom faces take the flat light of the cell they face and a fixed shade, without AO.
            final int faceLight = LightCoordsUtil.getLightCoords(level, position.relative(direction));
            final float shade = direction == Direction.DOWN ? BedrockWaterSurface.BOTTOM_SHADE : BedrockWaterSurface.SIDE_SHADE;
            for (int i = 0; i < 4; i++) {
                light[i] = faceLight;
                this.brightness[i] = shade;
            }
            return;
        }
        // Native top faces take the averaged light of the cells above and no corner shading.
        for (int i = 0; i < 4; i++) {
            light[i] = BedrockWaterSurface.topVertexLight(level, position.getX() + Math.round(vertices.sodium$getX(i)), position.getY() + 1,
                position.getZ() + Math.round(vertices.sodium$getZ(i)));
            this.brightness[i] = faceBrightness;
        }
    }

    // Sodium draws a source block's underside only when a flood fill through its neighbours reaches open space from both
    // sides (exposure 3). Native draws it whenever the block above does not hide it, for example under glass.
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;getUpFaceExposureByNeighbors(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/FluidState;)I"))
    private int nativeTopExposure(@Coerce final Object renderer, final BlockAndTintGetter level, final BlockPos position,
                                  final FluidState fluid, final Operation<Integer> original) {
        if (BedrockTerrainLight.active() && fluid.is(FluidTags.WATER)
            && BedrockWaterSurface.drawsTopUnderside(level.getBlockState(position.above()))) {
            return 3;
        }
        return original.call(renderer, level, position, fluid);
    }

    // The second quad of render's top face is its flipped underside; updateQuad runs once before both.
    @WrapOperation(method = "render", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;writeQuad(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/model/quad/ModelQuadView;Lnet/caffeinemc/mods/sodium/client/model/quad/properties/ModelQuadFacing;Z)V"))
    private void nativeTopUnderside(@Coerce final Object renderer, @Coerce final Object builder, @Coerce final Object collector,
                                    @Coerce final Object material, final BlockPos offset, @Coerce final Object quad,
                                    @Coerce final Object facing, final boolean flip, final Operation<Void> original) {
        if (this.viaFabricPlusBedrock$topUnderside) {
            original.call(renderer, builder, collector, material, offset, quad, facing, flip);
        }
    }

}
