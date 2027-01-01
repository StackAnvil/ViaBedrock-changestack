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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BaseSpawner.class)
public abstract class MixinBedrockSpawner {

    @Shadow
    private int spawnDelay;
    @Shadow
    private double spin;
    @Shadow
    private double oSpin;

    // Keep Java's range check and particles. Only the active animation step differs.
    @Inject(method = "clientTick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/BaseSpawner;spawnDelay:I", ordinal = 0), cancellable = true)
    private void viaFabricPlusBedrock$rotateDisplayActor(final Level level, final BlockPos position, final CallbackInfo info) {
        if (!BedrockInputPermissions.isBedrockConnection() || !(level.getBlockEntity(position) instanceof SpawnerBlockEntity block)
            || block.getSpawner() != (Object) this) {
            return;
        }

        this.oSpin = this.spin;
        // Bedrock truncates each step before wrapping. Sub-degree increments do not accumulate.
        this.spin = (int) ((float) this.spin + 1000F / (this.spawnDelay + 200F)) % 360;
        if (this.spawnDelay > 0) {
            this.spawnDelay--;
        }
        info.cancel();
    }

}
