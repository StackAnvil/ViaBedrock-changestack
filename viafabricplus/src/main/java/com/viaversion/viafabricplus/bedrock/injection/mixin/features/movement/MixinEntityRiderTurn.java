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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockRiderRotation;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The native camera clamps the seat lock every frame, so mouse turns between ticks stay inside the limit. */
@Mixin(Entity.class)
public abstract class MixinEntityRiderTurn {

    @Inject(method = "turn", at = @At("RETURN"))
    private void clampToSeatLock(final double xo, final double yo, final CallbackInfo ci) {
        if (!((Object) this instanceof LocalPlayer player) || player.getVehicle() == null || !BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        final var actor = BedrockActorState.state(player.getUUID());
        BedrockRiderRotation.applySeatLock(player, player.getVehicle(), actor == null ? null : BedrockRiderRotation.seatLock(actor.numericMetadata()), false);
    }

}
