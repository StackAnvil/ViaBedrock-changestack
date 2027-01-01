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
package com.viaversion.viafabricplus.bedrock.injection.mixin.compat.indigo;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockTerrainLight;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainAltModelBlockRendererImpl", remap = false)
public abstract class MixinIndigoTerrainQuadSplit {

    @Shadow
    @Final
    private QuadInstance quadInstance;

    // Indigo writes the quad and its brightness separately. Rotate both after ambient occlusion is calculated.
    @Inject(method = "transform", at = @At("RETURN"))
    private void nativeSplitFace(final MutableQuadView quad, final CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || !BedrockTerrainLight.active() || BedrockTerrainLight.quadVertex(quad.lightFace(), 0) == 0) {
            return;
        }
        final float x = quad.x(0);
        final float y = quad.y(0);
        final float z = quad.z(0);
        final float u = quad.u(0);
        final float v = quad.v(0);
        final int light = quad.lightmap(0);
        final int color = quad.color(0);
        final short brightness = this.quadInstance.getBrightness(0);
        for (int i = 0; i < 3; i++) {
            final int next = i + 1;
            quad.pos(i, quad.x(next), quad.y(next), quad.z(next)).uv(i, quad.u(next), quad.v(next))
                    .lightmap(i, quad.lightmap(next)).color(i, quad.color(next));
            this.quadInstance.setBrightness(i, this.quadInstance.getBrightness(next));
        }
        quad.pos(3, x, y, z).uv(3, u, v).lightmap(3, light).color(3, color);
        this.quadInstance.setBrightness(3, brightness);
    }

}
