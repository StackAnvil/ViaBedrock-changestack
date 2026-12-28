/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.api.model.ActorSpatialCommand;
import net.raphimc.viabedrock.api.model.NativeMovementSources;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** ClientSynchedActorEventComponent. Each event follows its own interpolation countdown. */
final class SynchedActorEvents {

    private static final int CAPACITY = 10;
    private static final float RADIUS = 0.5F;
    private final List<Pending> pending = new ArrayList<>();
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

    void enqueue(final short event, final int data, final Position3f position) {
        if (this.pending.size() == CAPACITY) {
            this.pending.removeFirst();
        }
        this.pending.add(new Pending(event, data, position));
    }

    boolean tick(final Consumer<Pending> fire) {
        final var interpolation = this.movement == null ? NativeMovementSources.Interpolation.EMPTY : this.movement.interpolation();
        final int steps = interpolation.positionSteps();
        final Position3f target = interpolation.target();
        for (final var iterator = this.pending.iterator(); iterator.hasNext(); ) {
            final Pending entry = iterator.next();
            if (steps > entry.remaining && entry.remaining != 0 && steps > 0
                    && entry.position.distanceTo(target) <= RADIUS && entry.position.distanceTo(this.current) > RADIUS) {
                entry.remaining = steps + 1;
            }
            if (entry.remaining > 0) {
                entry.remaining--;
            } else {
                iterator.remove();
                fire.accept(entry);
            }
        }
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
        return this.pending.isEmpty() && this.movement == null;
    }

    static final class Pending {
        final short event;
        final int data;
        private final Position3f position;
        private int remaining = -1;

        private Pending(final short event, final int data, final Position3f position) {
            this.event = event;
            this.data = data;
            this.position = position;
        }
    }

}
