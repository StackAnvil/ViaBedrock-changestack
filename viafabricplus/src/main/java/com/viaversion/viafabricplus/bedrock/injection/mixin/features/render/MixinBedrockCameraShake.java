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

import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraShake;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraPosition;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.raphimc.viabedrock.api.model.CameraPositionState;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class MixinBedrockCameraShake {

    @Shadow
    private float xRot;
    @Shadow
    private float yRot;
    @Shadow
    private Vec3 position;
    @Shadow
    private boolean detached;
    @Shadow
    private float fov;

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("HEAD"))
    private void prepareServerPose(final float partialTick, final CallbackInfo ci) {
        if ((Object) this != Minecraft.getInstance().gameRenderer.mainCamera()) {
            return;
        }
        BedrockCameraPosition.beginFrame(partialTick);
    }

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void applyServerShake(final float partialTick, final CallbackInfo ci) {
        final Minecraft client = Minecraft.getInstance();
        if ((Object) this != client.gameRenderer.mainCamera()) {
            return;
        }
        final var sleeping = BedrockCameraPosition.sleepingView(client, partialTick);
        if (sleeping != null) {
            this.detached = false;
            this.setPosition(sleeping.position());
            this.setRotation(sleeping.yaw(), sleeping.pitch());
        }
        final CameraType type = sleeping != null ? CameraType.FIRST_PERSON : client.options.getCameraType();
        final CameraPose normal = CameraPose.fromDegrees(new CameraPose.Vector((float) this.position.x,
                (float) this.position.y, (float) this.position.z), this.xRot, this.yRot,
                this.fov, type == CameraType.FIRST_PERSON
                        ? CameraPositionState.Mode.FIRST_PERSON.ordinal()
                        : type == CameraType.THIRD_PERSON_FRONT
                                ? CameraPositionState.Mode.THIRD_PERSON_FRONT.ordinal() : CameraPositionState.Mode.THIRD_PERSON.ordinal());
        final CameraPose pose = BedrockCameraPosition.frame(normal);
        if (pose != null) {
            final var angles = pose.orientation().angles();
            this.setRotation(180F - angles.y() / CameraPose.DEGREES, -angles.x() / CameraPose.DEGREES);
            this.setPosition(new Vec3(pose.position().x(), pose.position().y(), pose.position().z()));
            this.detached = pose.renderingMode() == CameraPositionState.Mode.BOOM.ordinal()
                    || pose.renderingMode() == CameraPositionState.Mode.FREE.ordinal()
                    || pose.renderingMode() == CameraPositionState.Mode.THIRD_PERSON.ordinal()
                    || pose.renderingMode() == CameraPositionState.Mode.THIRD_PERSON_FRONT.ordinal();
        }
        final var timeline = BedrockCameraShake.advance();
        if (!BedrockCameraShake.enabled()) {
            return;
        }
        final var state = timeline.snapshot();
        if (state.rotational() > 0) {
            final var rotation = timeline.offset(1);
            final float degrees = 180F / (float) Math.PI;
            this.setRotation(
                    this.yRot + rotation.y() * degrees, this.xRot + rotation.x() * degrees);
        }
        if (state.positional() > 0) {
            final var position = timeline.offset(0);
            this.setPosition(this.position.add(position.x(), position.y(), position.z()));
        }
    }

}
