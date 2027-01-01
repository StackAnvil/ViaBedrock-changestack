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

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEntityResources;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorResources;
import com.viaversion.viafabricplus.bedrock.render.BedrockSpawnerPreview;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.SpawnerRenderer;
import net.minecraft.client.renderer.blockentity.state.SpawnerRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpawnerRenderer.class)
public abstract class MixinBedrockSpawnerRenderer {

    @Shadow
    @Final
    private EntityRenderDispatcher entityRenderer;

    @Inject(method = "createRenderState()Lnet/minecraft/client/renderer/blockentity/state/SpawnerRenderState;", at = @At("HEAD"), cancellable = true)
    private void viaFabricPlusBedrock$createPreview(final CallbackInfoReturnable<SpawnerRenderState> cir) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            cir.setReturnValue(new BedrockSpawnerPreview());
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/level/block/entity/SpawnerBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/SpawnerRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V", at = @At("TAIL"))
    private void viaFabricPlusBedrock$scaleDisplayActor(final SpawnerBlockEntity spawner, final SpawnerRenderState state,
                                                       final float partialTick, final Vec3 camera, final ModelFeatureRenderer.CrumblingOverlay overlay,
                                                       final CallbackInfo ci) {
        if (!(state instanceof BedrockSpawnerPreview preview) || state.displayEntity == null) {
            return;
        }
        final SpawnData data = spawner.getSpawner().nextSpawnData;
        final String identifier = data == null ? "" : data.getEntityToSpawn().getStringOr("id", "");
        final var definition = identifier.isEmpty() ? null : BedrockEntityResources.get(BedrockActorResources.get(), identifier);
        preview.fit(definition == null ? null : definition.packs(), identifier,
                data == null ? 1F : data.getEntityToSpawn().getFloatOr("viabedrock:display_scale", 1F));
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/SpawnerRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void viaFabricPlusBedrock$submitPreview(final SpawnerRenderState state, final PoseStack pose,
                                                   final SubmitNodeCollector collector, final CameraRenderState camera, final CallbackInfo ci) {
        if (!(state instanceof BedrockSpawnerPreview preview) || state.displayEntity == null || !preview.hasModelBounds()) {
            return;
        }
        pose.pushPose();
        try {
            preview.transform(pose);
            this.entityRenderer.submit(state.displayEntity, camera, 0D, 0D, 0D, pose, collector);
        } finally {
            pose.popPose();
        }
        ci.cancel();
    }

}
