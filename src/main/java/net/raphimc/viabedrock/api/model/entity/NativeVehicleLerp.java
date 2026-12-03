/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.protocol.model.Position3f;

/**
 * The position at which the native client holds a vehicle that the server moves. Each move packet for the vehicle, even one
 * that only turns it, restarts a three-tick approach to its newest position, and each tick covers 1/steps of the remaining
 * distance. Native glides this way even when the packet carries the teleport flag, as BDS sets it for /tp.
 */
final class NativeVehicleLerp {

    static final int STEPS = 3;

    private long vehicle = -1;
    private long revision;
    private Position3f position;
    private Position3f target;
    private int steps;

    /**
     * Returns the position for this tick and then advances one step. Native reports its seat before the tick's movement, so a
     * new target first shows one tick later.
     */
    Position3f tick(final Entity vehicle) {
        final long revision = vehicle.spatialRevision();
        if (this.vehicle != vehicle.runtimeId() || this.position == null) {
            this.vehicle = vehicle.runtimeId();
            this.position = vehicle.position();
            this.steps = 0;
        } else if (this.revision != revision) {
            this.target = vehicle.position();
            this.steps = STEPS;
        }
        this.revision = revision;
        final Position3f reported = this.position;
        if (this.steps > 0) {
            final float fraction = 1F / this.steps--;
            this.position = new Position3f(reported.x() + (this.target.x() - reported.x()) * fraction,
                    reported.y() + (this.target.y() - reported.y()) * fraction,
                    reported.z() + (this.target.z() - reported.z()) * fraction);
        }
        return reported;
    }

}
