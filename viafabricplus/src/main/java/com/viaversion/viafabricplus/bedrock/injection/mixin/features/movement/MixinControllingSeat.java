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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.movement;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Select the driver without changing seat positions or bypassing the mount's eligibility checks. */
@Mixin({AbstractBoat.class, AbstractHorse.class})
public abstract class MixinControllingSeat {

    @ModifyExpressionValue(method = "getControllingPassenger", at = {
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;getFirstPassenger()Lnet/minecraft/world/entity/Entity;"),
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/equine/AbstractHorse;getFirstPassenger()Lnet/minecraft/world/entity/Entity;")
    })
    private Entity bedrockControllingSeat(final Entity first) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return first;
        }
        final Entity vehicle = (Entity) (Object) this;
        final var actor = BedrockActorState.state(vehicle.getUUID());
        if (actor == null || actor.numericMetadata() == null
                || !(actor.numericMetadata().get(ActorDataIds.RESERVED_074) instanceof Byte seat)) {
            return first;
        }
        final var passengers = vehicle.getPassengers();
        return seat >= 0 && seat < passengers.size() ? passengers.get(seat) : null;
    }

}
