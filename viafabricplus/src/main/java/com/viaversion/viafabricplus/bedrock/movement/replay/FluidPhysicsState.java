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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.FluidCurrent;

import java.util.List;

/** Capture each current with the tracker that owns it. */
public record FluidPhysicsState(List<Tracker> trackers) {

    public FluidPhysicsState {
        trackers = List.copyOf(trackers);
    }

    public record Tracker(Holder<Fluid> type, double height, boolean eyesInside, boolean wasInFluid, BlockPos pos,
                          boolean touchedWhileMoving, Current accumulator) {
    }

    public record Current(double height, Vec3 current, int count, FluidCurrent.State nativeCurrent, float strength) {
    }

}
