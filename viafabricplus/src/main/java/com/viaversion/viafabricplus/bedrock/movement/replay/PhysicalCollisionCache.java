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

import net.pistonmaster.stackanvil.movement.MotionVector;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.pistonmaster.stackanvil.movement.MovementCollisionQuery;
import net.raphimc.viabedrock.api.model.NativeMovementSources;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/** Each execution owns its mutable query cache; retained inputs own immutable geometry. */
public final class PhysicalCollisionCache {

    private final MotionVector position;
    private CollisionContact.Box bounds;
    private final List<Shape> shapes = new ArrayList<>();

    public PhysicalCollisionCache(final MotionVector position, final Snapshot captured) {
        this.position = position;
        if (captured != null && MovementCollisionQuery.reuses(captured.position, position)) {
            this.bounds = captured.bounds;
            captured.shapes.forEach(shape -> this.shapes.add(shape.refresh()));
        }
    }

    public List<VoxelShape> gather(final CollisionContact.Box requested, final Function<CollisionContact.Box, List<Shape>> fetch) {
        final var missing = MovementCollisionQuery.missing(requested, this.bounds);
        if (!missing.isEmpty()) {
            for (var region : missing) {
                this.shapes.addAll(fetch.apply(region));
            }
            this.bounds = requested;
        }
        return this.shapes.stream().map(shape -> Shapes.create(shape.bounds)).toList();
    }

    /**
     * The rise that carries a player standing on a happy ghast whose top moved above the player's feet. Java collides a
     * player with a happy ghast only while the player's feet are at or above its top, so a rising ghast let a standing
     * player fall through it. A native 1.26.60.5 player standing on a ghast that BDS raised by 0.05 block per tick rose
     * with it by the same amount each tick. Replayed moves see the ghast at its recorded position.
     */
    public double platformLift(final AABB body, final double limit) {
        double lift = 0D;
        for (final Shape shape : this.shapes) {
            if (shape.owner == null || !(shape.owner.actor() instanceof HappyGhast)) {
                continue;
            }
            final AABB box = shape.bounds;
            final double rise = box.maxY - body.minY;
            if (rise > 0D && rise <= limit && box.minY < body.minY && box.minX < body.maxX && box.maxX > body.minX
                    && box.minZ < body.maxZ && box.maxZ > body.minZ) {
                lift = Math.max(lift, rise);
            }
        }
        return lift;
    }

    public Snapshot snapshot() {
        return new Snapshot(this.position, this.bounds, this.shapes);
    }

    public record Shape(AABB bounds, Owner owner) {
        public static Shape fixed(final AABB bounds) {
            return new Shape(bounds, null);
        }

        public static Shape actor(final Entity actor) {
            final var movement = BedrockActorState.movement(actor.getUUID());
            return new Shape(actor.getBoundingBox(), new Owner(actor, actor.level(), actor.getId(), actor.getUUID(),
                    BedrockActorState.lifetime(actor.getUUID()), movement == null ? NativeMovementSources.Interpolation.EMPTY : movement.interpolation()));
        }

        private Shape refresh() {
            if (this.owner == null || !this.owner.valid()) {
                return this;
            }
            final var movement = BedrockActorState.movement(this.owner.uuid);
            final var dimensions = BedrockActorState.bounds(this.owner.uuid);
            final var metadata = BedrockActorState.state(this.owner.uuid);
            if (movement == null || dimensions == null || metadata == null || dimensions.width() == null || dimensions.height() == null
                    || !movement.command().lifetime().equals(this.owner.lifetime)) {
                return this;
            }
            final var point = movement.position(this.owner.interpolation);
            if (point == null) {
                return this;
            }
            final CollisionContact.Box refreshed;
            try {
                refreshed = NativeMovementSources.bounds(point,
                        NativeActorBoundsMessage.scaledDimension(dimensions.width(), metadata.scale()),
                        NativeActorBoundsMessage.scaledDimension(dimensions.height(), metadata.scale()), movement.command().originOffset());
            } catch (final IllegalArgumentException _) {
                return this;
            }
            return new Shape(new AABB(refreshed.minX(), refreshed.minY(), refreshed.minZ(), refreshed.maxX(), refreshed.maxY(), refreshed.maxZ()), this.owner);
        }
    }

    public record Owner(Entity actor, Level level, int id, UUID uuid, UUID lifetime, NativeMovementSources.Interpolation interpolation) {
        private boolean valid() {
            return !this.actor.isRemoved() && this.actor.level() == this.level && this.actor.getId() == this.id
                    && this.actor.getUUID().equals(this.uuid) && this.level.getEntity(this.id) == this.actor
                    && Objects.equals(BedrockActorState.liveLifetime(this.uuid), this.lifetime);
        }
    }

    public record Snapshot(MotionVector position, CollisionContact.Box bounds, List<Shape> shapes) {
        public Snapshot {
            shapes = List.copyOf(shapes);
        }
    }

}
