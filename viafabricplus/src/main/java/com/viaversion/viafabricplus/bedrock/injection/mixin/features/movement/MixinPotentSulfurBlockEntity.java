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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockPhysicalReplay;
import com.viaversion.viafabricplus.bedrock.movement.BedrockGeyserPhysics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.PotentSulfurBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Predicate;

@Mixin(PotentSulfurBlockEntity.class)
public abstract class MixinPotentSulfurBlockEntity {

    @Inject(method = "lambda$static$5", at = @At("HEAD"))
    private static void admitNativeLocalTravel(final Level level, final BlockPos position, final BlockState state,
                                               final PotentSulfurBlockEntity blockEntity, final CallbackInfo ci) {
        BedrockPhysicalReplay.worldPhysics(level, () -> BedrockGeyserPhysics.admit(level, position));
    }

    @WrapOperation(method = "lambda$static$5", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static <T extends Entity> List<T> excludeNativeLocalTravel(final Level level, final Class<T> type, final AABB box,
                                                                      final Predicate<? super T> predicate, final Operation<List<T>> original) {
        // Core applies native lift during local travel. Java's block ticker must not add a second impulse or reset fall distance.
        return original.call(level, type, box, (Predicate<T>) entity -> predicate.test(entity)
                && !(entity instanceof LocalPlayer && BedrockInputPermissions.isBedrockConnection()));
    }

}
