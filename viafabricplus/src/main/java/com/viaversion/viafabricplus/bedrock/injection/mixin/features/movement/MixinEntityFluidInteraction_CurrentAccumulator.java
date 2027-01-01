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

import net.pistonmaster.stackanvil.movement.MotionVector;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.movement.replay.FluidPhysicsState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.FluidCurrent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityFluidInteraction.CurrentAccumulator.class)
public abstract class MixinEntityFluidInteraction_CurrentAccumulator implements PhysicalStateAccess.FluidAccumulator {

    @Shadow
    private double height;
    @Shadow
    private Vec3 accumulatedCurrent;
    @Shadow
    private int currentCount;
    @Unique
    private final FluidCurrent bedrockCurrent = new FluidCurrent();
    @Unique
    private float nativeStrength;

    @Override
    public FluidPhysicsState.Current captureFluidCurrent() {
        return new FluidPhysicsState.Current(this.height, this.accumulatedCurrent, this.currentCount, this.bedrockCurrent.snapshot(), this.nativeStrength);
    }

    @Override
    public void restoreFluidCurrent(final FluidPhysicsState.Current state) {
        this.nativeStrength = state.strength();
        this.height = state.height();
        this.accumulatedCurrent = state.current();
        this.currentCount = state.count();
        this.bedrockCurrent.restore(state.nativeCurrent());
    }

    @Inject(method = "reset", at = @At("RETURN"))
    private void resetBedrockCurrent(final CallbackInfo ci) {
        this.bedrockCurrent.reset();
    }

    @Inject(method = "accumulate", at = @At("HEAD"), cancellable = true)
    private void accumulateBedrockCurrent(final Vec3 current, final CallbackInfo ci) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            this.bedrockCurrent.accumulate((float) current.x, (float) current.y, (float) current.z);
            ci.cancel();
        }
    }

    @Override
    public void setNativeStrength(final float strength) {
        this.nativeStrength = strength;
    }

    @Inject(method = "getImpulse", at = @At("HEAD"), cancellable = true)
    private void getBedrockImpulse(final Entity entity, final double strength, final CallbackInfoReturnable<Vec3> ci) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        final Vec3 motion = entity.getDeltaMovement();
        final MotionVector entering = new MotionVector((float) motion.x, (float) motion.y, (float) motion.z);
        final MotionVector result = this.bedrockCurrent.apply(entering, this.nativeStrength);
        ci.setReturnValue(result == entering ? Vec3.ZERO : new Vec3(result.x(), result.y(), result.z()).subtract(motion));
    }

}
