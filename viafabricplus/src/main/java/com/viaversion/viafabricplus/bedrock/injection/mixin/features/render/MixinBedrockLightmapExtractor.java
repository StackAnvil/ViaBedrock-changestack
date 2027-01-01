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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockLightmapState;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapExtractor;
import net.pistonmaster.stackanvil.environment.BedrockLightmapParameters;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockTerrainLight;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class MixinBedrockLightmapExtractor {

    @Shadow
    @Final
    private Minecraft minecraft;
    @Unique
    private BedrockLightmapParameters viaFabricPlusBedrock$lastParameters;

    @Inject(method = "extract", at = @At("TAIL"))
    private void extractNative(final LightmapRenderState state, final float partialTick, final CallbackInfo ci) {
        final var parameters = BedrockLightmapExtractor.extract(this.minecraft, partialTick);
        // Native snapshots can change between ticks, including gamma changes and the darkness pulse.
        state.needsUpdate |= !Objects.equals(parameters, this.viaFabricPlusBedrock$lastParameters);
        this.viaFabricPlusBedrock$lastParameters = parameters;
        ((IBedrockLightmapState) state).viaFabricPlusBedrock$lightmap(parameters);
        // Terrain bakes its light coordinates, so sections compiled for the other light image must be rebuilt.
        if (BedrockTerrainLight.active(parameters != null) && this.minecraft.level != null) {
            this.minecraft.levelExtractor.allChanged();
        }
    }

}
