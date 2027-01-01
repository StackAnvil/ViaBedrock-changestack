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
import com.viaversion.viafabricplus.bedrock.camera.BedrockThirdPersonCamera;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraPosition;
import com.viaversion.viafabricplus.bedrock.input.BedrockRiderRotation;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Replaces Java's third-person camera collision with the native camera avoidance of the vanilla third-person presets.
 * A seated rider's SEAT_THIRD_PERSON_CAMERA_RADIUS replaces the orbit radius, as the native orbit camera (0x146f31d20) uses
 * the seat's radius override. Its SEAT_CAMERA_RELAX_DISTANCE_SMOOTHING replaces the avoidance spring.
 */
@Mixin(Camera.class)
public abstract class MixinBedrockThirdPersonCamera {

    @Shadow
    private Entity entity;

    @Unique
    private BedrockThirdPersonCamera viaFabricPlusBedrock$thirdPerson;

    @WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    private float nativeCameraAvoidance(final Camera camera, final float distance, final Operation<Float> original) {
        if (!(this.entity instanceof LocalPlayer player) || !BedrockCameraPosition.usesBedrockCamera()) {
            this.viaFabricPlusBedrock$thirdPerson = null;
            return original.call(camera, distance);
        }
        if (this.viaFabricPlusBedrock$thirdPerson == null) {
            this.viaFabricPlusBedrock$thirdPerson = new BedrockThirdPersonCamera();
        }
        final var actor = player.getVehicle() == null ? null : BedrockActorState.state(player.getUUID());
        final Map<ActorDataIds, Number> data = actor == null ? null : actor.numericMetadata();
        final float radius = BedrockRiderRotation.cameraRadius(data);
        return this.viaFabricPlusBedrock$thirdPerson.distance(camera, radius > 0F ? radius : distance,
                BedrockRiderRotation.cameraRelaxSpring(data));
    }

}
