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
import com.google.common.collect.ImmutableList;
import com.viaversion.viafabricplus.bedrock.input.BedrockHorseMovement;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.movement.BedrockAirMovement;
import com.viaversion.viafabricplus.bedrock.movement.BedrockCollisionContacts;
import com.viaversion.viafabricplus.bedrock.movement.BedrockSneakSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.pistonmaster.stackanvil.movement.MovementCollisionQuery;
import net.pistonmaster.stackanvil.movement.MovementCollisionWorld;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/** The native movement request gathers once, including the native step and inset regions. */
public final class PhysicalCollisions {

    private static final ThreadLocal<Move> CURRENT = new ThreadLocal<>();
    /*
     * Moves in progress on any thread. Every Java particle that moves asks for its colliders through these hooks,
     * and a thread-local read for each one cost about 2% of the render thread on Lifeboat.
     */
    private static final AtomicInteger MOVES = new AtomicInteger();
    private static final ThreadLocal<Entity> SNEAK_SUPPORT = new ThreadLocal<>();
    /** Native ActorMove 0x147b42620 resolves Y, then X, then Z regardless of the dominant axis. */
    private static final ImmutableList<Direction.Axis> NATIVE_AXIS_ORDER = ImmutableList.of(Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z);

    /** The largest per-tick rise of a happy ghast that still carries a player standing on it. */
    public static final double PLATFORM_LIFT = 0.25D;

    private PhysicalCollisions() {
    }

    public static Vec3 collide(final Entity actor, final Vec3 requested, final Function<Vec3, Vec3> original) {
        final PhysicalCollisionCache cache = PhysicalReplayContext.collisions(actor);
        if (cache == null) {
            return original.apply(requested);
        }
        final MotionVector motion = position(requested);
        final MotionVector capped = MovementCollisionQuery.cap(motion);
        // Preserve precise Java contact boundaries unless the native request actually hits its motion cap.
        final Vec3 effective = capped == motion ? requested : new Vec3(capped.x(), capped.y(), capped.z());
        final Move previous = CURRENT.get();
        final boolean nativeOrder = actor instanceof LocalPlayer player && BedrockAirMovement.applies(player);
        CURRENT.set(new Move(actor, cache, MovementCollisionQuery.bounds(box(actor.getBoundingBox()), capped, actor.maxUpStep()),
                nativeOrder, actor instanceof LocalPlayer local && (nativeOrder || swimmingNatively(local)),
                depenetrationAllowance(actor, nativeOrder)));
        MOVES.incrementAndGet();
        try {
            // Native captures a collision request even when its resulting displacement is zero.
            final List<VoxelShape> colliders = collect(actor.level());
            final boolean sneak = SNEAK_SUPPORT.get() == actor;
            SNEAK_SUPPORT.remove();
            final Vec3 request = sneak ? supported(actor, effective, capped, colliders) : effective;
            // Moving up clears Java's ground flag, so a carried player is recognized by its feet inside the ghast's top.
            final double lift = actor instanceof LocalPlayer && request.y <= 0D
                    ? cache.platformLift(actor.getBoundingBox(), PLATFORM_LIFT) : 0D;
            return original.apply(lift > 0D ? new Vec3(request.x, lift, request.z) : request);
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
            MOVES.decrementAndGet();
        }
    }

    /**
     * Returns whether the native movement request owns edge support for this move. An admitted
     * probe then runs on the request's gathered colliders, before collision.
     */
    public static boolean sneakSupport(final Entity actor, final boolean admitted) {
        SNEAK_SUPPORT.remove();
        if (PhysicalReplayContext.collisions(actor) == null) {
            return false;
        }
        if (admitted) {
            SNEAK_SUPPORT.set(actor);
        }
        return true;
    }

    /** Native fixed order applies to the admitted local player's movement and step queries. */
    public static ImmutableList<Direction.Axis> axisOrder(final ImmutableList<Direction.Axis> java) {
        final Move move = current();
        return move != null && move.nativeAxes ? NATIVE_AXIS_ORDER : java;
    }

    private static Move current() {
        return MOVES.get() == 0 ? null : CURRENT.get();
    }

    public static boolean processesZeroRequests() {
        final Move move = current();
        return move != null && move.nativeOrder;
    }

    /** Includes step candidates belonging to this admitted local-player or predicted-horse move. */
    public static Vec3 recover(final Vec3 requested, final AABB body, final List<VoxelShape> shapes) {
        final Move move = current();
        return move != null && move.allowance != null ? BedrockCollisionContacts.recover(requested, body, shapes, move.allowance) : null;
    }

    /**
     * The overlap that native ActorMove resolves in this move, or null to keep Java's contacts. ConfigureDepenetration
     * 0x147b41950 writes it to the move request (+0x48) that ActorMove 0x147b42620 passes to the contact kernel.
     */
    private static MotionVector depenetrationAllowance(final Entity actor, final boolean nativeOrder) {
        if (nativeOrder) {
            return BedrockCollisionContacts.LOCAL_PLAYER_ALLOWANCE;
        }
        return actor instanceof AbstractHorse horse && BedrockHorseMovement.applies(horse) ? BedrockCollisionContacts.DEFAULT_ALLOWANCE : null;
    }

    private static Vec3 supported(final Entity actor, final Vec3 effective, final MotionVector request, final List<VoxelShape> shapes) {
        final List<CollisionContact.Box> colliders = new ArrayList<>();
        if (shapes != null) {
            for (VoxelShape shape : shapes) {
                shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> colliders.add(new CollisionContact.Box((float) minX, (float) minY,
                        (float) minZ, (float) maxX, (float) maxY, (float) maxZ)));
            }
        }
        final var result = BedrockSneakSupport.adjust(box(actor.getBoundingBox()), actor.maxUpStep(), request.x(), request.z(), colliders);
        if (result.clearMotionX() || result.clearMotionZ()) {
            final Vec3 motion = actor.getDeltaMovement();
            actor.setDeltaMovement(result.clearMotionX() ? 0D : motion.x, motion.y, result.clearMotionZ() ? 0D : motion.z);
        }
        // Keep Java's double request on an axis the native probe leaves unchanged.
        return new Vec3(result.x() == request.x() ? effective.x : result.x(), effective.y, result.z() == request.z() ? effective.z : result.z());
    }

    public static boolean active(final Entity actor) {
        final Move move = current();
        return move != null && move.actor == actor;
    }

    public static List<VoxelShape> collect(final Level level) {
        final Move move = current();
        return move != null && move.actor.level() == level ? move.cache.gather(move.query, region -> fetch(move.actor, region)) : null;
    }

    private static List<PhysicalCollisionCache.Shape> fetch(final Entity actor, final CollisionContact.Box region) {
        final Level level = actor.level();
        final AABB bounds = box(region);
        final List<PhysicalCollisionCache.Shape> boxes = new ArrayList<>();
        for (var collider : level.getEntities(actor, bounds.inflate(1E-7), EntitySelector.NO_SPECTATORS.and(actor::canCollideWith))) {
            boxes.add(PhysicalCollisionCache.Shape.actor(collider));
        }
        MovementCollisionWorld.unloaded(region, (x, z) -> loaded(level, x, z), shape -> boxes.add(PhysicalCollisionCache.Shape.fixed(box(shape))));
        final var below = MovementCollisionWorld.belowWorld(region, level.getMinY());
        if (below != null) {
            boxes.add(PhysicalCollisionCache.Shape.fixed(box(below)));
        }
        final var context = CollisionContext.of(actor);
        final var position = new BlockPos.MutableBlockPos();
        MovementCollisionWorld.blocks(region, level.getMinY(), level.getMaxY(), (x, z) -> loaded(level, x >> 4, z >> 4), (x, y, z) -> {
            position.set(x, y, z);
            final var block = level.getBlockState(position);
            copy(block.getCollisionShape(level, position, context).move(x, y, z), boxes);
        });
        final var border = level.getWorldBorder();
        if (border.isInsideCloseToBorder(actor, bounds)) {
            copy(border.getCollisionShape(), boxes);
        }
        return boxes;
    }

    private static boolean loaded(final Level level, final int x, final int z) {
        return level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null;
    }

    private static void copy(final VoxelShape shape, final List<PhysicalCollisionCache.Shape> target) {
        shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> target.add(PhysicalCollisionCache.Shape.fixed(new AABB(minX, minY, minZ, maxX, maxY, maxZ))));
    }

    static MotionVector position(final Vec3 position) {
        return new MotionVector((float) position.x, (float) position.y, (float) position.z);
    }

    private static AABB box(final CollisionContact.Box box) {
        return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    private static CollisionContact.Box box(final AABB box) {
        return new CollisionContact.Box((float) box.minX, (float) box.minY, (float) box.minZ, (float) box.maxX, (float) box.maxY, (float) box.maxZ);
    }

    /**
     * Native ActorMove resolves water movement in the same fixed axis order. A flowing-water crossing pressed against
     * a wall corner keeps X blocked while Z still overlaps the wall, where Java's larger-axis-first order slides free.
     * Lava and stationary-overlap recovery keep their separately verified scope.
     */
    private static boolean swimmingNatively(final LocalPlayer player) {
        return BedrockInputPermissions.isBedrockConnection() && player.isInWater() && !player.isInLava()
                && !player.getAbilities().flying && !player.isPassenger() && !player.isFallFlying()
                && PhysicalReplayContext.camera(Minecraft.getInstance().getCameraEntity()) == player;
    }

    private record Move(Entity actor, PhysicalCollisionCache cache, CollisionContact.Box query, boolean nativeOrder, boolean nativeAxes,
                        MotionVector allowance) {
    }

}
