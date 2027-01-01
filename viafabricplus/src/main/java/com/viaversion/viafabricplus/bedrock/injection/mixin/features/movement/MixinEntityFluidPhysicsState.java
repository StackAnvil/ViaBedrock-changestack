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

import com.viaversion.viafabricplus.bedrock.movement.replay.FluidPhysicsState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.world.entity.EntityFluidInteraction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(EntityFluidInteraction.class)
public abstract class MixinEntityFluidPhysicsState implements PhysicalStateAccess.Fluid {

    @Shadow
    @Final
    private List<EntityFluidInteraction.Tracker> fluidTrackers;

    @Override
    public void captureFluidPhysics(final PhysicalState.Builder state) {
        final var trackers = this.fluidTrackers.stream()
                .map(tracker -> ((PhysicalStateAccess.FluidTracker) tracker).captureFluidTracker()).toList();
        state.capture(Field.FLUIDS, new FluidPhysicsState(trackers), value -> {
            this.fluidTrackers.clear();
            for (var saved : value.trackers()) {
                final var tracker = new EntityFluidInteraction.Tracker(saved.type());
                ((PhysicalStateAccess.FluidTracker) tracker).restoreFluidTracker(saved);
                this.fluidTrackers.add(tracker);
            }
        });
    }

    private enum Field {

        FLUIDS

    }

}
