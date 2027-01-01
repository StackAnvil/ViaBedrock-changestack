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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPicking;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockRenderingMetadata;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class MixinNativeActorPickingEntity {

    @Inject(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void nativePickingEye(final float partialTick, final CallbackInfoReturnable<Vec3> cir) {
        final Vec3 eye = BedrockActorPicking.pickingEye((Entity) (Object) this, partialTick);
        if (eye != null) {
            cir.setReturnValue(eye);
        }
    }

    @Inject(method = "getViewVector", at = @At("HEAD"), cancellable = true)
    private void nativeViewVector(final float partialTick, final CallbackInfoReturnable<Vec3> cir) {
        final Entity entity = (Entity) (Object) this;
        if (BedrockActorPicking.nativeCamera(entity)) {
            cir.setReturnValue(BedrockActorPicking.viewDirection(entity.getViewXRot(partialTick), entity.getViewYRot(partialTick)));
        }
    }

    @Inject(method = "getHeadLookAngle", at = @At("HEAD"), cancellable = true)
    private void nativeHeadLookAngle(final CallbackInfoReturnable<Vec3> cir) {
        final Entity entity = (Entity) (Object) this;
        if (BedrockActorPicking.nativeCamera(entity)) {
            cir.setReturnValue(BedrockActorPicking.viewDirection(entity.getXRot(), entity.getYHeadRot()));
        }
    }

    @Inject(method = "getBoundingBox", at = @At("HEAD"), cancellable = true)
    private void nativePickingBounds(final CallbackInfoReturnable<AABB> cir) {
        final AABB bounds = BedrockActorPicking.bounds((Entity) (Object) this);
        if (bounds != null) {
            cir.setReturnValue(bounds);
        }
    }

    @ModifyReturnValue(method = "getBoundingBox", at = @At("RETURN"))
    private AABB nativePickedShape(final AABB original) {
        return BedrockActorPicking.nativeShape((Entity) (Object) this, original);
    }

    @Inject(method = "getRootVehicle", at = @At("HEAD"), cancellable = true)
    private void nativePickingVehicle(final CallbackInfoReturnable<Entity> cir) {
        if (!BedrockRenderingMetadata.bedrockSession()) {
            return;
        }
        final Entity owner = BedrockActorPicking.owner((Entity) (Object) this);
        if (owner != null) {
            cir.setReturnValue(owner.getRootVehicle());
        }
    }

    @Inject(method = "canBePickedFromInside", at = @At("HEAD"), cancellable = true)
    private void nativePickingInside(final CallbackInfoReturnable<Boolean> cir) {
        if (!BedrockRenderingMetadata.bedrockSession()) {
            return;
        }
        final Entity owner = BedrockActorPicking.owner((Entity) (Object) this);
        if (owner != null) {
            cir.setReturnValue(owner.canBePickedFromInside());
        }
    }

}
