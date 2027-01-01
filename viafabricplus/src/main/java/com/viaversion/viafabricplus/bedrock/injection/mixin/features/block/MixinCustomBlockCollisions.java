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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.viaversion.viafabricplus.bedrock.block.BedrockCustomBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Cursor3D;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;

@Mixin(BlockCollisions.class)
public abstract class MixinCustomBlockCollisions {

    @Shadow
    @Final
    private Cursor3D cursor;
    @Shadow
    @Final
    private BlockPos.MutableBlockPos pos;
    /*
     * One query walks every cell of its box, and resolving the custom block snapshot looks up the Via connection.
     * Campfire smoke on Lifeboat spent 7% of the render thread here, so a query resolves it once.
     */
    @Unique
    private boolean viaFabricPlusBedrock$resolved;
    @Unique
    private Predicate<BlockState> viaFabricPlusBedrock$extendedCollisions;

    @Shadow
    private BlockGetter getChunk(final int x, final int z) {
        throw new AssertionError();
    }

    @ModifyExpressionValue(method = "computeNext", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Cursor3D;getNextType()I"))
    private int customCollisionBoundary(final int original) {
        if (original == 0) {
            return original;
        }
        if (!this.viaFabricPlusBedrock$resolved) {
            this.viaFabricPlusBedrock$extendedCollisions = BedrockCustomBlocks.extendedCollisions();
            this.viaFabricPlusBedrock$resolved = true;
        }
        final Predicate<BlockState> extended = this.viaFabricPlusBedrock$extendedCollisions;
        if (extended == null) {
            return original;
        }
        final BlockGetter chunk = this.getChunk(this.cursor.nextX(), this.cursor.nextZ());
        if (chunk == null) {
            return original;
        }
        this.pos.set(this.cursor.nextX(), this.cursor.nextY(), this.cursor.nextZ());
        // Java excludes edge/corner cells except moving pistons. Native custom
        // components can extend into these cells on several axes simultaneously.
        return extended.test(chunk.getBlockState(this.pos)) ? 0 : original;
    }

}
