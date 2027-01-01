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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraFov;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraPosition;
import com.viaversion.viafabricplus.bedrock.camera.BedrockPlayerFov;
import com.viaversion.viafabricplus.bedrock.input.BedrockMovementEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class MixinBedrockCameraFov {

    @Shadow
    private float fov;
    @Shadow
    private boolean isPanoramicMode;

    @Inject(method = "tick", at = @At("HEAD"))
    private void advanceNativeDeathCounter(final CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().gameRenderer.mainCamera()) {
            BedrockCameraPosition.tickDeath();
        }
    }

    @WrapOperation(method = "calculateFov", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;modifyFovBasedOnDeathOrFluid(FF)F"))
    private float nativeDeathProjection(final Camera camera, final float partialTick, final float fov,
                                         final Operation<Float> original) {
        if (camera != Minecraft.getInstance().gameRenderer.mainCamera() || !BedrockCameraPosition.defaultDeathActive()) {
            return original.call(camera, partialTick, fov);
        }
        final var options = Minecraft.getInstance().options;
        return BedrockCameraPosition.deathFieldOfView(partialTick, fov,
                options.fovEffectScale().get().floatValue());
    }

    /**
     * Java narrows the view by up to 1.077 times over the first 20 death ticks. A native 1.26.60.5 death under a server
     * free camera keeps the same field of view, and the default death profile replaces this curve with its own.
     */
    @WrapOperation(method = "modifyFovBasedOnDeathOrFluid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isDeadOrDying()Z"), require = 1, allow = 1)
    private boolean skipJavaDeathZoom(final LivingEntity entity, final Operation<Boolean> original) {
        return !BedrockCameraPosition.usesBedrockCamera() && original.call(entity);
    }

    @WrapOperation(method = "tickFov", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getFieldOfViewModifier(ZF)F"))
    private float nativePlayerModifier(final AbstractClientPlayer player, final boolean firstPerson,
                                       final float effectScale, final Operation<Float> original) {
        if (!BedrockCameraPosition.usesBedrockCamera()) {
            return original.call(player, firstPerson, effectScale);
        }
        final var slowness = player.getEffect(MobEffects.SLOWNESS);
        final var item = player.getUseItem();
        final String identifier = BedrockItemMetadata.get(item.get(DataComponents.CUSTOM_DATA)).identifier();
        final boolean bow = player.isUsingItem() && (identifier == null ? item.is(Items.BOW) : "minecraft:bow".equals(identifier));
        final boolean scoping = player.isUsingItem() && firstPerson && player.isScoping();
        final float modifier = BedrockPlayerFov.modifier(effectScale > 0, player.getAbilities().flying,
                (float) player.getAttributeValue(Attributes.MOVEMENT_SPEED), player.getAbilities().getWalkingSpeed(),
                slowness == null ? -1 : slowness.getAmplifier(),
                BedrockMovementEffects.swimSpeedMultiplier(player.getId(), player.isSwimming()),
                bow, player.getTicksUsingItem(), scoping);
        // Bedrock has a boolean preference. Retain Java's additional fractional accessibility setting,
        // but use the exact native result at full scale and for the independent scope override.
        return scoping || effectScale == 1F ? modifier : 1F + effectScale * (modifier - 1F);
    }

    @WrapOperation(method = "tickFov", at = @At(value = "INVOKE",
            target = "Ljava/lang/Math;clamp(FFF)F"))
    private float retainNativeModifierHistory(final float value, final float minimum, final float maximum,
                                              final Operation<Float> original) {
        return BedrockCameraPosition.usesBedrockCamera() ? value : original.call(value, minimum, maximum);
    }

    @ModifyExpressionValue(method = "calculateFov", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;lerp(FFF)F"), require = 1, allow = 1)
    private float applyPlayerZoom(final float modifier) {
        return (Object) this == Minecraft.getInstance().gameRenderer.mainCamera()
                ? BedrockCameraPosition.playerFovModifier(modifier) : modifier;
    }

    @ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
    private float serverProjection(final float normal) {
        if ((Object) this != Minecraft.getInstance().gameRenderer.mainCamera()) {
            return normal;
        }
        final float local = BedrockCameraPosition.usesBedrockCamera() && !this.isPanoramicMode
                ? Math.clamp(normal, 5F, 130F) : normal;
        return BedrockCameraFov.project(local, this.fov);
    }

}
