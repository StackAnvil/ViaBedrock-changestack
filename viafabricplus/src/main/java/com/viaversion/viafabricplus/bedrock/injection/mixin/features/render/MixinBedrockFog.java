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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.render.fog.BedrockFog;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FogRenderer.class)
public abstract class MixinBedrockFog {

    @WrapOperation(method = "computeFogColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/environment/FogEnvironment;getBaseColor(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/Camera;IF)Lorg/joml/Vector3fc;"))
    private Vector3fc nativeColor(final FogEnvironment environment, final ClientLevel level, final Camera camera,
                                  final int renderChunks, final float partialTick, final Operation<Vector3fc> original) {
        final Vector3fc color = original.call(environment, level, camera, renderChunks, partialTick);
        // Runs once per frame. Preserve the later void, blindness, darkness, night-vision and camera-effect modifiers.
        final Vector3fc air = BedrockFog.frameColor(camera, level, renderChunks);
        return air == null ? color : air;
    }

    @WrapOperation(method = "setupFog", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/environment/FogEnvironment;setupFog(Lnet/minecraft/client/renderer/fog/FogData;Lnet/minecraft/client/Camera;Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/DeltaTracker;)V"))
    private void nativeDistance(final FogEnvironment environment, final FogData fog, final Camera camera,
                                 final ClientLevel level, final float distance, final DeltaTracker delta,
                                 final Operation<Void> original) {
        original.call(environment, fog, camera, level, distance, delta);
        // Blindness and darkness keep their own distance rules.
        if (!(environment instanceof MobEffectFogEnvironment)) {
            BedrockFog.applyDistance(fog, camera, level, distance);
        }
    }

    @WrapOperation(method = "computeFogColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getWaterVision()F"))
    private float nativeWaterVision(final LocalPlayer player, final Operation<Float> original, @Local(argsOnly = true) final Camera camera) {
        // Native water fog has its own transition, depth and camera-light brightening rules (UnderwaterLight).
        return BedrockFog.nativeWater(camera) ? 0F : original.call(player);
    }

}
