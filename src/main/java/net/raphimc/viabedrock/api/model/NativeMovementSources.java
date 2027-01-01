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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.stackanvil.movement.MovementSources;

import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.raphimc.viabedrock.protocol.model.Position3f;

/** Retained network position and interpolation inputs used by the native solid-shape refresh. */
public final class NativeMovementSources {

    private ActorSpatialCommand command;
    private final MovementSources<Position3f> sources;

    public NativeMovementSources(final ActorSpatialCommand command) {
        this.command = command;
        this.sources = new MovementSources<>(Position3f.ZERO, command.predictionComponent() ? command.position() : null);
        if (command.revision() != 0) {
            this.receive(command);
        }
    }

    public void apply(final ActorSpatialCommand next) {
        if (next.entityId() != this.command.entityId() || !next.lifetime().equals(this.command.lifetime())) {
            throw new IllegalArgumentException("Spatial command belongs to another actor");
        }
        if (next.revision() < this.command.revision()) {
            return;
        }
        final boolean movement = next.revision() != this.command.revision();
        this.command = next;
        if (movement) {
            this.receive(next);
        }
    }

    /** MovePlayer replaces the three-step target without changing the absolute/delta movement cache. */
    public void movePlayer(final Position3f target) {
        this.sources.movePlayer(target);
    }

    private void receive(final ActorSpatialCommand next) {
        this.sources.receive(next.position(), next.action() == ActorSpatialCommand.Action.CLEAR_INTERPOLATION,
                next.predictionComponent(), next.duration(), next.flags(), next.headRotation());
    }

    /** Normal interpolation, queued target and prediction-input phases, before collision gathering. */
    public void beforePhysics(final Position3f position) {
        this.sources.beforePhysics(position, this.command.predictionComponent(), this.command.clientPredicted());
    }

    public ActorSpatialCommand command() {
        return this.command;
    }

    public Interpolation interpolation() {
        final var sample = this.sources.interpolation();
        return new Interpolation(sample.target(), sample.positionSteps(), sample.rotationSteps(), sample.headSteps(), sample.mustComplete());
    }

    public Position3f position(final Interpolation historical) {
        return select(this.sources.history(this.command.predictionComponent()), true, historical);
    }

    public static Position3f select(final Position3f history, final boolean historyEligible, final Interpolation interpolation) {
        return historyEligible && history != null ? history : interpolation.active() ? interpolation.target : null;
    }

    /** All operations round as native floats before the box normalizes its extrema. */
    public static CollisionContact.Box bounds(final Position3f point, final float width, final float height, final float originOffset) {
        final float half = width * .5F;
        final float minX = point.x() - half;
        final float maxX = point.x() + half;
        final float minY = point.y() - originOffset;
        final float maxY = minY + height;
        final float minZ = point.z() - half;
        final float maxZ = point.z() + half;
        return new CollisionContact.Box(maxX >= minX ? minX : maxX, maxY >= minY ? minY : maxY, maxZ >= minZ ? minZ : maxZ,
                maxX <= minX ? minX : maxX, maxY <= minY ? minY : maxY, maxZ <= minZ ? minZ : maxZ);
    }

    public record Interpolation(Position3f target, int positionSteps, int rotationSteps, int headSteps, boolean mustComplete) {
        public static final Interpolation EMPTY = new Interpolation(Position3f.ZERO, 0, 0, 0, false);

        public boolean active() {
            return this.positionSteps != 0 || this.rotationSteps != 0 || this.headSteps != 0;
        }
    }

}
