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
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BedrockPlayerLayerModelsTest {

    @Test
    void manyAvatarConstructorsReuseEachOrdinaryLayerWithinTheGeneration() {
        final var models = new CountingModels();
        final var context = BedrockPlayerLayerModels.context(context(models), null, null);
        for (int i = 0; i < 128; i++) {
            new AvatarRenderer<>(context, (i & 1) == 0);
        }
        assertTrue(models.bakes.size() > 10);
        assertTrue(models.bakes.values().stream().allMatch(count -> count == 1), models.bakes.toString());
        assertNotSame(context.bakeLayer(ModelLayers.PLAYER), context.bakeLayer(ModelLayers.PLAYER_SLIM));
        assertSame(context.bakeLayer(ModelLayers.PLAYER), context.getModelSet().bakeLayer(ModelLayers.PLAYER));
    }

    @Test
    void resourceGenerationsDoNotReuseOldMutableRootsOrChangeTheOrdinaryModelSet() {
        final var models = new CountingModels();
        final var original = context(models);
        final var first = BedrockPlayerLayerModels.context(original, null, null);
        final var second = BedrockPlayerLayerModels.context(original, null, null);
        final var root = first.bakeLayer(ModelLayers.PLAYER);
        root.getChild("head").x = 17;
        final var replacement = second.bakeLayer(ModelLayers.PLAYER);
        assertNotSame(root, replacement);
        assertEquals(0, replacement.getChild("head").x);
        assertSame(replacement, second.bakeLayer(ModelLayers.PLAYER));
        assertNotSame(original.bakeLayer(ModelLayers.PLAYER), original.bakeLayer(ModelLayers.PLAYER));
        assertEquals(4, models.bakes.get(ModelLayers.PLAYER));
    }

    @Test
    void externalTransformationsShareOnlyTheConstructingNativeGeneration() {
        final var models = new CountingModels();
        final var ordinary = context(models);
        final var first = BedrockPlayerLayerModels.context(ordinary, null, null);
        final var second = BedrockPlayerLayerModels.context(ordinary, null, null);
        final Supplier<ModelPart> transform = () -> models.bakeLayer(ModelLayers.PARROT);
        final ModelPart[] roots = new ModelPart[2];
        BedrockPlayerLayerModels.construct(first, () -> {
            roots[0] = BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform);
            BedrockPlayerLayerModels.construct(second, () -> {
                roots[1] = BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform);
                return null;
            });
            assertSame(roots[0], BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform));
            return null;
        });
        assertNotSame(roots[0], roots[1]);
        assertSame(roots[0], BedrockPlayerLayerModels.construct(first,
                () -> BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform)));
        assertNotSame(BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform),
                BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform));
        assertEquals(4, models.bakes.get(ModelLayers.PARROT));
    }

    @Test
    void throwingConstructorRestoresTheOrdinaryTransformationScope() {
        final var models = new CountingModels();
        final var nativeContext = BedrockPlayerLayerModels.context(context(models), null, null);
        final Supplier<ModelPart> transform = () -> models.bakeLayer(ModelLayers.PARROT);
        final var retained = BedrockPlayerLayerModels.construct(nativeContext,
                () -> BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform));
        assertThrows(IllegalStateException.class, () -> BedrockPlayerLayerModels.construct(nativeContext, () -> {
            assertSame(retained, BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform));
            throw new IllegalStateException();
        }));
        assertNotSame(retained, BedrockPlayerLayerModels.transformExternal(ModelLayers.PARROT, transform));
        assertEquals(2, models.bakes.get(ModelLayers.PARROT));
    }

    private static EntityRendererProvider.Context context(final EntityModelSet models) {
        return new EntityRendererProvider.Context(null, null, null, null, null, models, null, null, null, null, null);
    }

    private static final class CountingModels extends EntityModelSet {
        private final EntityModelSet vanilla = EntityModelSet.vanilla();
        private final Map<ModelLayerLocation, Integer> bakes = new HashMap<>();

        private CountingModels() {
            super(Map.of());
        }

        @Override
        public ModelPart bakeLayer(final ModelLayerLocation layer) {
            this.bakes.merge(layer, 1, Integer::sum);
            return this.vanilla.bakeLayer(layer);
        }
    }

}
