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

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.client.resources.palette.PalettedTextureManager;

/** Native bodies remain appearance-local; their ordinary layer roots live for one renderer generation. */
public final class BedrockPlayerLayerModels extends EntityModelSet {

    private static final ScopedValue<BedrockPlayerLayerModels> CONSTRUCTING = ScopedValue.newInstance();
    private final EntityModelSet source;
    private final Map<ModelLayerLocation, ModelPart> layers = new HashMap<>();
    // Mod hooks can run inside bakeLayer, so their transformed roots need a separate cache.
    private final Map<ModelLayerLocation, ModelPart> externalRoots = new HashMap<>();

    private BedrockPlayerLayerModels(final EntityModelSet source) {
        super(Map.of());
        this.source = source;
    }

    @Override
    public ModelPart bakeLayer(final ModelLayerLocation layer) {
        return this.layers.computeIfAbsent(layer, this.source::bakeLayer);
    }

    static <T> T construct(final EntityRendererProvider.Context context, final Supplier<T> factory) {
        if (context.getModelSet() instanceof BedrockPlayerLayerModels models) {
            return ScopedValue.where(CONSTRUCTING, models).call(factory::get);
        }
        return factory.get();
    }

    /** Retains mod-owned layer transformations only while constructing a native player renderer. */
    public static ModelPart transformExternal(final ModelLayerLocation layer, final Supplier<ModelPart> transform) {
        if (!CONSTRUCTING.isBound()) {
            return transform.get();
        }
        return CONSTRUCTING.get().externalRoots.computeIfAbsent(layer, _ -> transform.get());
    }

    static EntityRendererProvider.Context context(final EntityRendererProvider.Context source,
                                                  final AtlasManager atlases,
                                                  final PalettedTextureManager palettes) {
        return new EntityRendererProvider.Context(source.getEntityRenderDispatcher(), source.getBlockModelResolver(),
                source.getItemModelResolver(), source.getMapRenderer(), source.getResourceManager(),
                new BedrockPlayerLayerModels(source.getModelSet()), source.getEquipmentAssets(), atlases,
                source.getFont(), source.getPlayerSkinRenderCache(), palettes);
    }

}
