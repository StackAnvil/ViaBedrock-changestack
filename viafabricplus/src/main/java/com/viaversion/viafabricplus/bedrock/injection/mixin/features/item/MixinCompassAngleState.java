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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.item;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.CompassAngleState;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A native lodestone compass without a usable target in the holder's dimension holds its needle still at atlas frame 0,
 * where Java spins it. Java's compass model shows compass_00, the same downward needle, for the value 0.5.
 */
@Mixin(CompassAngleState.class)
public abstract class MixinCompassAngleState {

    @Unique
    private static final float NATIVE_DEFAULT_FRAME = 0.5F;
    @Shadow
    @Final
    private CompassAngleState.CompassTarget compassTarget;

    @Inject(method = "calculate", at = @At("HEAD"), cancellable = true)
    private void holdNativeLodestoneNeedle(final ItemStack stack, final ClientLevel level, final int seed, final ItemOwner owner,
                                           final CallbackInfoReturnable<Float> cir) {
        if (this.compassTarget != CompassAngleState.CompassTarget.LODESTONE || !BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        final LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
        if (tracker == null) {
            return;
        }
        final GlobalPos target = tracker.target().orElse(null);
        if (target == null || target.dimension() != level.dimension()) {
            cir.setReturnValue(NATIVE_DEFAULT_FRAME);
        }
    }

}
