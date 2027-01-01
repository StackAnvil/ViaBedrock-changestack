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

import com.viaversion.viafabricplus.bedrock.block.ParticleBlockCollisions;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps a section's large-collision positions for particle collisions until its blocks change. */
@Mixin(LevelChunkSection.class)
public abstract class MixinLevelChunkSectionCollisions implements ParticleBlockCollisions.Cache {

    @Unique
    private ParticleBlockCollisions.Cached viaFabricPlusBedrock$largeCollisions;

    @Override
    public ParticleBlockCollisions.Cached viaFabricPlusBedrock$largeCollisions() {
        return this.viaFabricPlusBedrock$largeCollisions;
    }

    @Override
    public void viaFabricPlusBedrock$largeCollisions(final ParticleBlockCollisions.Cached cached) {
        this.viaFabricPlusBedrock$largeCollisions = cached;
    }

    // World generation sets blocks through here, so this avoids allocating a callback for each one.
    @ModifyVariable(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
        at = @At("HEAD"), argsOnly = true)
    private BlockState forgetLargeCollisions(final BlockState state) {
        this.viaFabricPlusBedrock$largeCollisions = null;
        return state;
    }

    @Inject(method = "read", at = @At("HEAD"))
    private void forgetLargeCollisionsOnRead(final FriendlyByteBuf buffer, final CallbackInfo ci) {
        this.viaFabricPlusBedrock$largeCollisions = null;
    }

}
