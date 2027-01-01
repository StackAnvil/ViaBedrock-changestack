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

import com.viaversion.viafabricplus.bedrock.render.light.BedrockActorLight;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lights actors from the native top and feet cells instead of Java's eye cell. */
@Mixin(EntityRenderer.class)
public abstract class MixinBedrockActorLight<T extends Entity> {

    @Shadow
    protected abstract int getBlockLightLevel(T entity, BlockPos pos);

    @Shadow
    protected abstract int getSkyLightLevel(T entity, BlockPos pos);

    @Inject(method = "getPackedLightCoords", at = @At("HEAD"), cancellable = true)
    private void sampleNativeCells(final T entity, final float partialTicks, final CallbackInfoReturnable<Integer> cir) {
        if (BedrockLightmapExtractor.lightingDimension(Minecraft.getInstance()) == null) {
            return;
        }
        // Renderer overrides such as burning entities keep their Java block and sky levels at each native cell.
        cir.setReturnValue(BedrockActorLight.packedLight(entity.getX(), entity.getZ(), entity.getBoundingBox(),
                pos -> this.getBlockLightLevel(entity, pos), pos -> this.getSkyLightLevel(entity, pos)));
    }

}
