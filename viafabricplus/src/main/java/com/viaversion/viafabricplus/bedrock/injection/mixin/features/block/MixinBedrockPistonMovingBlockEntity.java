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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.block;

import com.viaversion.viafabricplus.bedrock.block.BedrockMovingPistonBlockEntity;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PistonMovingBlockEntity.class)
public abstract class MixinBedrockPistonMovingBlockEntity {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private static void awaitNativeMovingBlockData(final Level level, final BlockPos position, final BlockState state,
                                                   final PistonMovingBlockEntity piston, final CallbackInfo ci) {
        // The block state and carried block arrive separately. Advancing the empty
        // Java entity would finish its animation and replace the native block with air.
        if (piston instanceof BedrockMovingPistonBlockEntity nativePiston && nativePiston.awaitingData()) {
            ci.cancel();
        }
    }

    @Inject(method = {"moveCollidedEntities", "moveStuckEntities"}, at = @At("HEAD"), cancellable = true)
    private static void keepNativeActorMotion(final Level level, final BlockPos position, final float progress,
                                             final PistonMovingBlockEntity piston, final CallbackInfo ci) {
        // The translated entity animates the block. Bedrock supplies actor motion
        // separately, so Java's piston physics must not apply a second push.
        if (level.isClientSide() && BedrockInputPermissions.isBedrockConnection()) {
            ci.cancel();
        }
    }

}
