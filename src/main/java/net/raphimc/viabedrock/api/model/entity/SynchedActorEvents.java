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
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.api.model.ActorSpatialCommand;
import net.raphimc.viabedrock.api.model.NativeMovementSources;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.ArrayList;
import java.util.List;

/** Actor events and sounds have separate capacities and share the movement sample. */
final class SynchedActorEvents {

    private static final int CAPACITY = 10;
    private static final float RADIUS = 0.5F;
    private final List<Pending> events = new ArrayList<>();
    private final List<Pending> sounds = new ArrayList<>();
    private NativeMovementSources movement;
    private Position3f current;

    void move(final ActorSpatialCommand command, final Position3f position) {
        if (this.movement == null) {
            this.movement = new NativeMovementSources(command);
            this.current = position;
        } else {
            this.movement.apply(command);
        }
    }

    void movePlayer(final ActorSpatialCommand command, final Position3f position, final Position3f target) {
        this.move(command, position);
        this.movement.movePlayer(target);
    }

    void clearInterpolation() {
        this.movement = null;
    }

    void enqueueEvent(final Position3f position, final Runnable fire) {
        enqueue(this.events, position, fire);
    }

    void enqueueSound(final Position3f position, final Runnable fire) {
        enqueue(this.sounds, position, fire);
    }

    private static void enqueue(final List<Pending> queue, final Position3f position, final Runnable fire) {
        if (queue.size() == CAPACITY) {
            queue.removeFirst();
        }
        queue.add(new Pending(position, fire));
    }

    boolean tick() {
        final var interpolation = this.movement == null ? NativeMovementSources.Interpolation.EMPTY : this.movement.interpolation();
        final int steps = interpolation.positionSteps();
        final Position3f target = interpolation.target();
        this.tick(this.events, steps, target);
        this.tick(this.sounds, steps, target);
        if (this.movement != null && steps <= 0) {
            this.movement = null;
        } else if (steps > 0) {
            // The translator already stores the destination. Advance a separate sample for the next distance check.
            final Position3f delta = target.subtract(this.current);
            this.current = this.current.add(delta.x() / steps, delta.y() / steps, delta.z() / steps);
            this.movement.beforePhysics(this.current);
            if (this.movement.interpolation().positionSteps() <= 0) {
                this.movement = null;
            }
        }
        return this.events.isEmpty() && this.sounds.isEmpty() && this.movement == null;
    }

    private void tick(final List<Pending> queue, final int steps, final Position3f target) {
        for (final var iterator = queue.iterator(); iterator.hasNext(); ) {
            final Pending entry = iterator.next();
            if (this.movement != null && steps > entry.remaining && entry.remaining != 0
                    && distance(entry.position, target) <= RADIUS && distance(entry.position, this.current) > RADIUS) {
                entry.remaining = steps + 1;
            }
            if (entry.remaining > 0) {
                entry.remaining--;
            } else {
                iterator.remove();
                entry.fire.run();
            }
        }
    }

    // Bedrock rounds each product and sum to float before testing the half-block boundary.
    private static float distance(final Position3f from, final Position3f to) {
        final float x = from.x() - to.x();
        final float y = from.y() - to.y();
        final float z = from.z() - to.z();
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static final class Pending {

        private final Position3f position;
        private final Runnable fire;
        private int remaining = -1;

        private Pending(final Position3f position, final Runnable fire) {
            this.position = position;
            this.fire = fire;
        }

    }

}
