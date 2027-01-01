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

/** Each layer contributes its own typed fields, including fields private to its Minecraft class. */
public final class PhysicalStateAccess {

    private PhysicalStateAccess() {
    }

    public interface MotionAnimation {

        void captureMotionAnimation(PhysicalState.Builder state);

    }

    public interface Input {
        void restorePhysicalInput(PhysicalInput value);
    }

    public interface Base {
        void applyMovementFlags(boolean sneaking, boolean sprinting, boolean swimming, boolean gliding);

        void captureBasePhysics(PhysicalState.Builder state);

        void captureRelationships(PhysicalState.Builder state);
    }

    public interface Age {

        void captureAgePhysics(PhysicalState.Builder state);

    }

    public interface Living {

        void captureLivingPhysics(PhysicalState.Builder state);

    }

    public interface Player {
        void capturePlayerPhysics(PhysicalState.Builder state);

        void replayPlayerTick();

        void replayPlayerAiStep();
    }

    public interface Local {

        void captureLocalPhysics(PhysicalState.Builder state);

    }

    public interface Boat {
        void captureBoatPhysics(PhysicalState.Builder state);

        float angularVelocity();

        void correctAngularVelocity(float value);
    }

    public interface Horse {

        void captureHorsePhysics(PhysicalState.Builder state);

    }

    public interface FluidTracker {
        FluidPhysicsState.Tracker captureFluidTracker();

        void restoreFluidTracker(FluidPhysicsState.Tracker state);
    }

    public interface FluidAccumulator {
        void setNativeStrength(float strength);

        FluidPhysicsState.Current captureFluidCurrent();

        void restoreFluidCurrent(FluidPhysicsState.Current state);
    }

    public interface Fluid {

        void captureFluidPhysics(PhysicalState.Builder state);

    }

}
