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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.render.BedrockEntityRenderer;
import com.viaversion.viafabricplus.bedrock.render.BedrockWorldActorRenderer;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorRenderer;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiActorRenderer;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.render.BedrockShoulderParrots;
import com.viaversion.viafabricplus.bedrock.render.CustomEntityRenderStore;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityRenderDispatcher implements IBedrockGuiActorRenderer {

    @Unique
    private BedrockEntityRenderer viaFabricPlusBedrock$bedrockRenderer;

    @Unique
    private BedrockWorldActorRenderer viaFabricPlusBedrock$worldActorRenderer;

    @Unique
    private BedrockWorldActorRenderer.Culling viaFabricPlusBedrock$culling;

    @Unique
    private BedrockGuiActorRenderer viaFabricPlusBedrock$guiActorRenderer;

    @Override
    public BedrockGuiActorRenderer viaFabricPlusBedrock$guiActorRenderer() {
        if (this.viaFabricPlusBedrock$guiActorRenderer == null) {
            throw new IllegalStateException("Native GUI actor renderer is not initialized");
        }
        return this.viaFabricPlusBedrock$guiActorRenderer;
    }

    @WrapOperation(method = "onResourceManagerReload", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/entity/EntityRenderers;createEntityRenderers(Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;)Ljava/util/Map;"))
    private Map<EntityType<?>, EntityRenderer<?, ?>> bedrockInteractionRenderer(
        final EntityRendererProvider.Context context,
        final Operation<Map<EntityType<?>, EntityRenderer<?, ?>>> original
    ) {
        final Map<EntityType<?>, EntityRenderer<?, ?>> renderers = original.call(context);
        this.viaFabricPlusBedrock$bedrockRenderer = new BedrockEntityRenderer(context);
        if (this.viaFabricPlusBedrock$worldActorRenderer != null) {
            this.viaFabricPlusBedrock$worldActorRenderer.clear();
        }
        this.viaFabricPlusBedrock$worldActorRenderer = new BedrockWorldActorRenderer(context);
        if (this.viaFabricPlusBedrock$guiActorRenderer != null) {
            this.viaFabricPlusBedrock$guiActorRenderer.clear();
        }
        this.viaFabricPlusBedrock$guiActorRenderer = new BedrockGuiActorRenderer(context);
        BedrockPlayerSkins.rendererContext(context);
        return renderers;
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "getRenderer(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("HEAD"), cancellable = true)
    private <T extends Entity> void bedrockPlayerRenderer(final T entity, final CallbackInfoReturnable<EntityRenderer<? super T, ?>> cir) {
        if (entity instanceof Interaction interaction && this.viaFabricPlusBedrock$bedrockRenderer != null
            && CustomEntityRenderStore.get(interaction.getUUID()) != null) {
            cir.setReturnValue((EntityRenderer<? super T, ?>) this.viaFabricPlusBedrock$bedrockRenderer);
            return;
        }
        if (entity instanceof AbstractClientPlayer player) {
            final AvatarRenderer<?> renderer = BedrockPlayerSkins.renderer(player.getUUID());
            if (renderer != null) {
                cir.setReturnValue((EntityRenderer<? super T, ?>) renderer);
            }
        }
    }

    /** Lets the native world actor renderer know which view asked for it before vanilla's frustum test. */
    @WrapMethod(method = "shouldRender")
    private boolean nativeWorldActorCulling(final Entity entity, final Frustum frustum, final double x, final double y, final double z,
                                            final float partialTicks, final Operation<Boolean> original) {
        if (entity instanceof RemotePlayer player && player.isSpectator() && BedrockInputPermissions.isBedrockConnection()) {
            final var viewer = Minecraft.getInstance().player;
            if (viewer == null || !viewer.isSpectator()) {
                return false;
            }
        }
        if (BedrockShoulderParrots.onShoulder(entity)) {
            return false;
        }
        final var previous = this.viaFabricPlusBedrock$culling;
        this.viaFabricPlusBedrock$culling = new BedrockWorldActorRenderer.Culling(frustum, x, y, z, partialTicks);
        try {
            return original.call(entity, frustum, x, y, z, partialTicks);
        } finally {
            this.viaFabricPlusBedrock$culling = previous;
        }
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "getRenderer(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("RETURN"), cancellable = true)
    private <T extends Entity> void nativeWorldActor(final T entity, final CallbackInfoReturnable<EntityRenderer<? super T, ?>> callback) {
        if (this.viaFabricPlusBedrock$worldActorRenderer != null && this.viaFabricPlusBedrock$worldActorRenderer.prepare(entity, (EntityRenderer<Entity, ?>) callback.getReturnValue(), this.viaFabricPlusBedrock$culling)) {
            callback.setReturnValue((EntityRenderer<? super T, ?>) this.viaFabricPlusBedrock$worldActorRenderer);
        }
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "getRenderer(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("HEAD"), cancellable = true)
    private <S extends EntityRenderState> void bedrockEntityRenderState(final S state, final CallbackInfoReturnable<EntityRenderer<?, ? super S>> cir) {
        if (state instanceof BedrockWorldActorRenderer.State && this.viaFabricPlusBedrock$worldActorRenderer != null) {
            cir.setReturnValue((EntityRenderer<?, ? super S>) this.viaFabricPlusBedrock$worldActorRenderer);
            return;
        }
        if (state instanceof BedrockGuiActorRenderer.State && this.viaFabricPlusBedrock$guiActorRenderer != null) {
            cir.setReturnValue((EntityRenderer<?, ? super S>) this.viaFabricPlusBedrock$guiActorRenderer);
            return;
        }
        if (state instanceof BedrockEntityRenderer.State && this.viaFabricPlusBedrock$bedrockRenderer != null) {
            cir.setReturnValue(this.viaFabricPlusBedrock$bedrockRenderer);
        }
    }

    @Inject(method = "getRenderer(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Lnet/minecraft/client/renderer/entity/player/AvatarRenderer;", at = @At("HEAD"), cancellable = true)
    private void bedrockPlayerRenderState(final AvatarRenderState state, final CallbackInfoReturnable<AvatarRenderer<?>> cir) {
        final AvatarRenderer<?> renderer = BedrockPlayerSkins.renderer(state.skin, state.ageInTicks);
        if (renderer != null) {
            cir.setReturnValue(renderer);
        }
    }

}
