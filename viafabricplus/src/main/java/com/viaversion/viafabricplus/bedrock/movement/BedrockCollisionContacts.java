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
package com.viaversion.viafabricplus.bedrock.movement;

import net.pistonmaster.stackanvil.movement.MotionVector;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.pistonmaster.stackanvil.movement.CollisionContact;

import java.util.ArrayList;
import java.util.List;

public final class BedrockCollisionContacts {

    private static final double CONTACT_EPSILON = 0.000001F;
    /**
     * The local player's depenetration flags (0x10 from actor flag 109) select the zero default, so only its own
     * 0.01 allowance remains. A local-player trace observed flags 0x10 and 0.01 on all axes.
     */
    public static final MotionVector LOCAL_PLAYER_ALLOWANCE = new MotionVector(0.01F, 0.01F, 0.01F);
    /**
     * Native ConfigureDepenetration 0x147b41950 starts from (1, 1, 1) (0x14effd428) for an actor whose depenetration
     * flags have none of 0x1, 0x4 and 0x10 and that excludes no actors, or that has flag 0x8. Other actors start from
     * zero (0x14effdc20). Each axis then takes the larger of that default, the component's own allowance and an
     * optional custom one.
     */
    public static final MotionVector DEFAULT_ALLOWANCE = new MotionVector(1F, 1F, 1F);

    private BedrockCollisionContacts() {
    }

    /** Returns native overlap resolution within the allowance, or null to keep ordinary precise Java contacts. */
    public static Vec3 recover(final Vec3 requested, final AABB body, final List<VoxelShape> shapes, final MotionVector allowance) {
        final List<CollisionContact.Box> obstacles = new ArrayList<>();
        for (final VoxelShape shape : shapes) {
            shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> obstacles.add(new CollisionContact.Box(
                    (float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ)));
        }
        final MotionVector resolved = CollisionContact.recover(nativeBox(body),
                new MotionVector((float) requested.x, (float) requested.y, (float) requested.z), obstacles, allowance);
        return resolved == null ? null : new Vec3(resolved.x(), resolved.y(), resolved.z());
    }

    public static double collide(final VoxelShape shape, final Direction.Axis axis, final AABB box, final double distance) {
        if (distance == 0 || shape.isEmpty()) {
            return distance;
        }
        final AxisCollision collision = new AxisCollision(axis, box, distance);
        shape.forAllBoxes(collision);
        return collision.distance;
    }

    public static boolean canFallAtLeast(final Player player, final double x, final double z, final double distance) {
        final AABB body = player.getBoundingBox().move(x, 0, z);
        final AABB probe = new AABB(body.minX, body.minY - distance - Shapes.EPSILON, body.minZ,
                body.maxX, body.minY, body.maxZ);
        return canFallAtLeast(player.level().getCollisions(player, probe), body, distance);
    }

    static boolean canFallAtLeast(final Iterable<VoxelShape> shapes, final AABB body, final double distance) {
        final double requested = -distance;
        for (final VoxelShape shape : shapes) {
            if (collide(shape, Direction.Axis.Y, body, requested) != requested) {
                return false;
            }
        }
        return true;
    }

    private static CollisionContact.Box nativeBox(final AABB box) {
        return new CollisionContact.Box((float) box.minX, (float) box.minY, (float) box.minZ, (float) box.maxX, (float) box.maxY, (float) box.maxZ);
    }

    private static final class AxisCollision implements Shapes.DoubleLineConsumer {

        private final Direction.Axis axis;
        private final AABB box;
        private final CollisionContact.Box moving;
        private final MotionVector probe;
        private double distance;

        private AxisCollision(final Direction.Axis axis, final AABB box, final double distance) {
            this.axis = axis;
            this.box = box;
            this.moving = nativeBox(box);
            this.distance = distance;
            // Find the native contact face independently of rounding the Java request to float.
            final float direction = distance > 0 ? Float.MAX_VALUE : -Float.MAX_VALUE;
            this.probe = switch (axis) {
                case X -> new MotionVector(direction, 0F, 0F);
                case Y -> new MotionVector(0F, direction, 0F);
                case Z -> new MotionVector(0F, 0F, direction);
            };
        }

        @Override
        public void consume(final double minX, final double minY, final double minZ,
                            final double maxX, final double maxY, final double maxZ) {
            if (this.distance == 0) {
                return;
            }
            final MotionVector clipped = CollisionContact.clip(new CollisionContact.Box((float) minX, (float) minY, (float) minZ,
                    (float) maxX, (float) maxY, (float) maxZ), this.moving, this.probe);
            if (clipped == this.probe) {
                return;
            }
            final double gap = this.distance > 0 ? switch (this.axis) {
                case X -> minX - this.box.maxX;
                case Y -> minY - this.box.maxY;
                case Z -> minZ - this.box.maxZ;
            } : switch (this.axis) {
                case X -> maxX - this.box.minX;
                case Y -> maxY - this.box.minY;
                case Z -> maxZ - this.box.minZ;
            };
            // Native stores a rounded box after clipping. Java retains double bounds, so
            // applying the native float gap can put it through the contact face.
            final double contact = Math.abs(gap) <= CONTACT_EPSILON ? 0 : gap;
            this.distance = this.distance > 0 ? Math.min(this.distance, Math.max(0, contact))
                    : Math.max(this.distance, Math.min(0, contact));
        }
    }

}
