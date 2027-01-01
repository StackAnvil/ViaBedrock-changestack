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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.viaversion.viafabricplus.bedrock.movement.RemotePlayerInterpolationHandler;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class MixinRemotePlayerInterpolation {

    @ModifyReturnValue(method = "createInterpolationHandler", at = @At("RETURN"))
    private InterpolationHandler decorateRemotePlayerInterpolation(final InterpolationHandler host) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return host;
        }
        return (Object) this instanceof RemotePlayer player ? new RemotePlayerInterpolationHandler(player, host) : host;
    }

}
