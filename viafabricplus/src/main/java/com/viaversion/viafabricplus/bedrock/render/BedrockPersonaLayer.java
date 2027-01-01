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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

final class BedrockPersonaLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

    private final PlayerModel surfaceModel;
    private final Identifier surfaceTexture;
    private final Map<Boolean, RenderType> nativeMaterials = new HashMap<>();

    BedrockPersonaLayer(final AvatarRenderer<?> parent, final PlayerModel surfaceModel, final Identifier surfaceTexture) {
        super(parent);
        this.surfaceModel = surfaceModel;
        this.surfaceTexture = surfaceTexture;
    }

    @Override
    public void submit(final PoseStack poseStack, final SubmitNodeCollector collector, final int packedLight,
                       final AvatarRenderState state, final float yRot, final float xRot) {
        if (!BedrockPlayerSkins.serverBodyVisible(state)) {
            return;
        }
        this.surfaceModel.setupAnim(state);
        final RenderType renderType;
        if (BedrockPlayerRenderer.usesNativeMaterial(state, !state.isInvisible, false)) {
            renderType = BedrockActorRenderTypes.forPlayer(this.nativeMaterial());
        } else {
            renderType = RenderTypes.entityTranslucent(this.surfaceTexture);
        }
        collector.order(1).submitModel(this.surfaceModel, state, poseStack, renderType,
            packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor);
    }

    void submitHand(final PoseStack poseStack, final SubmitNodeCollector collector, final int packedLight,
                    final boolean right, final boolean hasSleeve) {
        final ModelPart arm = prepareHand(this.surfaceModel, right, hasSleeve);
        collector.order(1).submitModelPart(arm, poseStack, this.nativeMaterial(), packedLight, OverlayTexture.NO_OVERLAY, null);
    }

    static ModelPart prepareHand(final PlayerModel model, final boolean right, final boolean hasSleeve) {
        final ModelPart arm = right ? model.rightArm : model.leftArm;
        // Keep this surface's bind pivot. World animation must not leak into Java's hand pass.
        arm.getAllParts().forEach(ModelPart::resetPose);
        arm.visible = true;
        model.leftSleeve.visible = hasSleeve;
        model.rightSleeve.visible = hasSleeve;
        model.leftArm.zRot = -0.1F;
        model.rightArm.zRot = 0.1F;
        return arm;
    }

    private RenderType nativeMaterial() {
        final boolean netherLighting = BedrockActorRenderTypes.usesNetherLighting();
        return this.nativeMaterials.computeIfAbsent(netherLighting, _ -> BedrockActorRenderTypes.create(List.of(this.surfaceTexture), BedrockActorMaterialDefinitions.Material.CUTOUT, false, 1F, BedrockActorUvTransform.IDENTITY, netherLighting));
    }

}
