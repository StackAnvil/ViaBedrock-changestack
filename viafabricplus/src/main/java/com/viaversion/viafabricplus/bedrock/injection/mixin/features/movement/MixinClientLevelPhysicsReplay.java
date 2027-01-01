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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.viaversion.viafabricplus.bedrock.input.BedrockPhysicalReplay;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class MixinClientLevelPhysicsReplay {

    @Inject(method = "tickEntities", at = @At("HEAD"))
    private void captureBeforeEntitySimulation(final CallbackInfo ci) {
        BedrockActorState.beforePhysics((ClientLevel) (Object) this);
        BedrockPhysicalReplay.preparePhysics((ClientLevel) (Object) this);
    }

    @WrapMethod(method = "tickNonPassenger")
    private void recordRoot(final Entity actor, final Operation<Void> original) {
        BedrockPhysicalReplay.rootTick((ClientLevel) (Object) this, actor, () -> original.call(actor));
    }

    @WrapMethod(method = "tickPassenger")
    private void recordPassenger(final Entity vehicle, final Entity passenger, final Operation<Void> original) {
        BedrockPhysicalReplay.passengerTick((ClientLevel) (Object) this, vehicle, passenger, () -> original.call(vehicle, passenger));
    }

}
