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

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockGuiActorAppearance;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** GUI-only geometry submission. Neither Java mannequins nor world playback supply its appearance. */
public final class BedrockGuiActorRenderer extends EntityRenderer<Entity, BedrockGuiActorRenderer.State> {

    private final Map<ModelKey, Model<EntityRenderState>> models = new HashMap<>();
    private final Map<String, Identifier> textures = new HashMap<>();
    private Object generation;
    private final String textureRoot = "gui_actors/" + UUID.randomUUID() + "/";

    public BedrockGuiActorRenderer(final EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    public void clear() {
        this.textures.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        this.textures.clear();
        this.models.clear();
        this.generation = null;
    }

    public State extract(final BedrockGuiActorAppearance appearance, final BedrockGuiActorAppearance.Frame frame,
                         final Matrix4fc modelTransform, final float opacity) throws IOException {
        if (!Float.isFinite(opacity) || opacity < 0 || opacity > 1) {
            throw new IllegalArgumentException("Invalid native portrait opacity");
        }
        if (this.generation != appearance.resourceGeneration()) {
            this.clear();
            this.generation = appearance.resourceGeneration();
        }
        final var state = new State();
        state.pose = frame.pose();
        state.visibility = frame.visibility();
        state.modelTransform.set(modelTransform).translate(0, 1.5F, 0)
            .scale(frame.scale().x(), frame.scale().y(), frame.scale().z()).translate(0, -1.5F, 0);
        state.color = (Math.round(opacity * 255) << 24) | 0xFFFFFF;
        state.lightCoords = 0xF000F0;
        final List<Draw> draws = new ArrayList<>();
        final Set<ModelKey> activeModels = new HashSet<>();
        for (final var surface : frame.draws().surfaces()) {
            final var geometry = appearance.model(surface.geometry());
            for (final var group : BedrockGeometry.partitionMaterials(geometry, Map.of(), surface.materials()).entrySet()) {
                final Set<String> bones = group.getValue().stream().filter(surface::visible)
                        .collect(Collectors.toUnmodifiableSet());
                final var key = new ModelKey(surface.geometry(), bones);
                activeModels.add(key);
                final var model = this.models.computeIfAbsent(key, _ -> BedrockGeometry.entityModel(geometry, bones));
                final var material = appearance.materials().material(group.getKey())
                        .orElseThrow(() -> new IOException("Unsupported native GUI actor material " + group.getKey()));
                final var uv = surface.uv();
                if (surface.textures().size() < material.textureCount()) {
                    throw new IOException("Missing native GUI actor sampler binding");
                }
                final List<Identifier> textures = new ArrayList<>();
                for (int slot = 0; slot < material.textureCount(); slot++) {
                    textures.add(this.texture(appearance, surface.textures().get(slot)));
                }
                final var type = BedrockActorRenderTypes.createGui(textures, material,
                        surface.ignoreLighting(), surface.lightMultiplier(),
                        new BedrockActorUvTransform(uv.offsetX(), uv.offsetY(), uv.scaleX(), uv.scaleY()));
                draws.add(new Draw(model, type));
            }
        }
        this.models.keySet().retainAll(activeModels);
        state.draws = List.copyOf(draws);
        BedrockGuiActorContext.extracted(state);
        return state;
    }

    private Identifier texture(final BedrockGuiActorAppearance appearance, final String path) throws IOException {
        final var cached = this.textures.get(path);
        if (cached != null) {
            return cached;
        }
        final var image = appearance.image(path);
        final var pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                final int argb = image.getRGB(x, y);
                pixels.setPixelABGR(x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF));
            }
        }
        final var id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", this.textureRoot + this.textures.size());
        Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
        this.textures.put(path, id);
        return id;
    }

    @Override
    public void submit(final State state, final PoseStack pose, final SubmitNodeCollector nodes, final CameraRenderState camera) {
        pose.pushPose();
        try {
            pose.mulPose(state.modelTransform);
            // Draw render controllers in order: a later layer covers an earlier one at equal depth.
            for (int order = 0; order < state.draws.size(); order++) {
                final var draw = state.draws.get(order);
                nodes.order(order).submitModel(draw.model(), state, pose, draw.type(), state.lightCoords, OverlayTexture.NO_OVERLAY, state.color, null, 0);
            }
        } finally {
            pose.popPose();
        }
    }

    public static final class State extends EntityRenderState implements BedrockAnimatedEntityState {
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private BedrockActorAnimation.Visibility visibility = BedrockActorAnimation.Visibility.UNSPECIFIED;
        private final Matrix4f modelTransform = new Matrix4f();
        private List<Draw> draws = List.of();
        private int color = -1;

        @Override
        public Map<String, BedrockBoneAnimation.Transform> pose() {
            return this.pose;
        }

        @Override
        public BedrockActorAnimation.Visibility visibility() {
            return this.visibility;
        }
    }

    private record ModelKey(String geometry, Set<String> bones) {
    }

    private record Draw(Model<EntityRenderState> model, RenderType type) {
    }

}
