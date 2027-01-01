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
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.render.BedrockRidingAnchors;
import com.viaversion.viafabricplus.bedrock.render.BlockSeatPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class MixinBedrockRidingPosition {

    // A link and its removal can both arrive before the next avatar render.
    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z", at = @At("RETURN"))
    private void leaveBlockSeatOnMount(final Entity vehicle, final boolean force, final boolean broadcast,
                                       final CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            BlockSeatPayload.mounted((Entity) (Object) this);
        }
    }

    @Inject(method = "removeVehicle", at = @At("HEAD"))
    private void finishBedrockDismount(final CallbackInfo ci) {
        final Entity passenger = (Entity) (Object) this;
        final Entity vehicle = passenger.getVehicle();
        if (vehicle == null) {
            return;
        }
        final var connection = ViaFabricPlus.api().userConnection();
        if (connection != null) {
            BedrockRidingAnchors.finishDismount(connection, passenger.getId(), passenger.getUUID(), vehicle.getUUID());
        }
    }

    @WrapOperation(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getPassengerRidingPosition(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 nativePassengerAnchor(final Entity vehicle, final Entity passenger, final Operation<Vec3> original) {
        final var connection = ViaFabricPlus.api().userConnection();
        if (connection != null) {
            final Vec3 position = BedrockRidingAnchors.ridingPosition(connection,
                    passenger.getId(), passenger.getUUID(), vehicle.getUUID(), vehicle.position(), vehicle.getYRot(),
                    passenger.getVehicleAttachmentPoint(vehicle));
            if (position != null) {
                return position;
            }
        }
        return original.call(vehicle, passenger);
    }

}
