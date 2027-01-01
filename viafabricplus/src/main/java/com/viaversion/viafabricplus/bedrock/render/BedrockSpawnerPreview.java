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
package com.viaversion.viafabricplus.bedrock.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.blockentity.state.SpawnerRenderState;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

public final class BedrockSpawnerPreview extends SpawnerRenderState {

    private float modelHeight;

    public void fit(final ResourcePackStorage packs, final String identifier, final float multiplier) {
        this.modelHeight = 0F;
        final var bounds = bounds(packs, identifier);
        if (bounds != null) {
            final float base = (float) (1D / Math.max(1D, Math.max(bounds.width(), bounds.height())));
            final float height = (float) bounds.height();
            if (base > 0 && Float.isFinite(height)) {
                this.scale = base;
                this.modelHeight = height;
            }
        }
        final float scaled = this.scale * multiplier;
        if (Float.isFinite(scaled) && scaled > 0) {
            this.scale = scaled;
        }
    }

    public boolean hasModelBounds() {
        return this.modelHeight > 0F;
    }

    public void transform(final PoseStack pose) {
        pose.translate(0.5F, 0.4F + this.modelHeight / 20F, 0.5F);
        pose.rotateDegrees(Axis.YP, this.spin);
        pose.rotateDegrees(Axis.XP, -30F);
        pose.translate(0F, -0.4F, 0F);
        pose.scale(this.scale, this.scale, this.scale);
    }

    private static BedrockEntityRenderer.Bounds bounds(final ResourcePackStorage packs, final String identifier) {
        if (packs == null) {
            return null;
        }
        final var actor = packs.resources().entities().get(identifier);
        if (actor == null) {
            return null;
        }
        final String name = actor.resources().geometries().get("default");
        if (name == null) {
            return null;
        }
        final var geometry = packs.getModels().getEntityModel(name);
        return geometry == null ? null : BedrockEntityRenderer.Bounds.read(geometry);
    }

}
