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

import net.minecraft.core.BlockPos;
import com.viaversion.viafabricplus.bedrock.movement.replay.FluidPhysicsState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(EntityFluidInteraction.Tracker.class)
public abstract class MixinEntityFluidTrackerState implements PhysicalStateAccess.FluidTracker {

    @Shadow
    @Final
    private Holder<Fluid> fluidType;
    @Shadow
    private double height;
    @Shadow
    private boolean eyesInside;
    @Shadow
    private boolean wasInFluid;
    @Shadow
    private boolean touchedWhileMoving;
    @Shadow
    private BlockPos pos;
    @Shadow
    private EntityFluidInteraction.CurrentAccumulator currentAccumulator;

    @Shadow
    public abstract EntityFluidInteraction.CurrentAccumulator getOrCreateCurrentAccumulator();

    @Override
    public FluidPhysicsState.Tracker captureFluidTracker() {
        return new FluidPhysicsState.Tracker(this.fluidType, this.height, this.eyesInside, this.wasInFluid,
                this.pos, this.touchedWhileMoving, this.currentAccumulator == null ? null
                : ((PhysicalStateAccess.FluidAccumulator) this.currentAccumulator).captureFluidCurrent());
    }

    @Override
    public void restoreFluidTracker(final FluidPhysicsState.Tracker state) {
        this.wasInFluid = state.wasInFluid();
        this.pos = state.pos();
        this.touchedWhileMoving = state.touchedWhileMoving();
        if (state.accumulator() != null) {
            ((PhysicalStateAccess.FluidAccumulator) this.getOrCreateCurrentAccumulator()).restoreFluidCurrent(state.accumulator());
        }
        this.height = state.height();
        this.eyesInside = state.eyesInside();
    }

}
