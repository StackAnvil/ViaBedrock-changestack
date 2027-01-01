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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

final class BedrockPlayerRenderer extends AvatarRenderer<AbstractClientPlayer> {

    private final Map<MaterialKey, RenderType> nativeMaterials = new HashMap<>();
    private final List<BedrockPersonaLayer> personaLayers = new ArrayList<>();

    BedrockPlayerRenderer(final EntityRendererProvider.Context context, final PlayerModel model, final boolean slim,
                          final List<Surface> surfaces) {
        super(context, slim);
        this.model = model;
        for (final Surface surface : surfaces) {
            final var layer = new BedrockPersonaLayer(this, surface.model(), surface.texture());
            this.personaLayers.add(layer);
            this.addLayer(layer);
        }
        this.addLayer(new BedrockPlayerCostumeLayer(this));
    }

    /** Draws the installed Bedrock skin even when another mod redirects the inherited Java texture lookup. */
    @Override
    public Identifier getTextureLocation(final AvatarRenderState state) {
        return state.skin.body().texturePath();
    }

    @Override
    protected RenderType getRenderType(final AvatarRenderState state, final boolean visible, final boolean translucent, final boolean glowing) {
        if (!BedrockPlayerSkins.serverBodyVisible(state)) {
            return null;
        }
        if (usesNativeMaterial(state, visible, translucent)) {
            return BedrockActorRenderTypes.forPlayer(this.nativeMaterial(this.getTextureLocation(state)));
        }
        return super.getRenderType(state, visible, translucent, glowing);
    }

    static boolean usesNativeMaterial(final AvatarRenderState state, final boolean visible, final boolean translucent) {
        return visible && !translucent && !state.isSpectator;
    }

    @Override
    public Vec3 getRenderOffset(final AvatarRenderState state) {
        final Vec3 offset = super.getRenderOffset(state);
        if (state.isCrouching && state instanceof BedrockPlayerAnimationState nativeState
                && (!nativeState.bedrockAnimationPose().isEmpty() || nativeState.bedrockBodyVisibility().specified())) {
            // The native hierarchy already supplies its crouch posture and root position.
            return offset.add(0, state.scale * 2D / 16D, 0);
        }
        return offset;
    }

    @Override
    public void submitRightHand(final PoseStack poseStack, final SubmitNodeCollector collector, final int packedLight,
                                final Identifier skinTexture, final boolean hasSleeve) {
        this.submitHand(poseStack, collector, packedLight, skinTexture, true, hasSleeve);
    }

    @Override
    public void submitLeftHand(final PoseStack poseStack, final SubmitNodeCollector collector, final int packedLight,
                               final Identifier skinTexture, final boolean hasSleeve) {
        this.submitHand(poseStack, collector, packedLight, skinTexture, false, hasSleeve);
    }

    private void submitHand(final PoseStack poseStack, final SubmitNodeCollector collector, final int packedLight,
                            final Identifier skinTexture, final boolean right, final boolean hasSleeve) {
        final var visibility = BedrockPlayerSkins.firstPersonHand(skinTexture, right, hasSleeve);
        if (!visibility.arm() && !visibility.sleeve()) {
            return;
        }
        final var arm = BedrockPersonaLayer.prepareHand(this.model, right, visibility.sleeve());
        arm.skipDraw = !visibility.arm();
        collector.submitModelPart(arm, poseStack, this.nativeMaterial(skinTexture), packedLight, OverlayTexture.NO_OVERLAY, null);
        for (final BedrockPersonaLayer layer : this.personaLayers) {
            layer.submitHand(poseStack, collector, packedLight, right, visibility.sleeve());
        }
    }

    private RenderType nativeMaterial(final Identifier texture) {
        final var key = new MaterialKey(texture, BedrockActorRenderTypes.usesNetherLighting());
        return this.nativeMaterials.computeIfAbsent(key, material -> BedrockActorRenderTypes.create(List.of(material.texture()), BedrockActorMaterialDefinitions.Material.CUTOUT, false, 1F, BedrockActorUvTransform.IDENTITY, material.netherLighting()));
    }

    private record MaterialKey(Identifier texture, boolean netherLighting) {
    }

    record Surface(PlayerModel model, Identifier texture) {
    }

}
