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
package com.viaversion.viafabricplus.bedrock.input;

import net.pistonmaster.stackanvil.movement.BoatPhysics;

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.block.state.BlockState;

/** Gather the controlling passenger's input before the vehicle's movement phase. */
public final class BedrockBoatInput {

    /**
     * Native 1.26.60.5 boat paddling, traced at the paddle system 0x14ad15310 and the friction system 0x14ace0140. Each
     * tick the boat keeps slip of its velocity and turn speed, adds the paddle forces, and keeps slip of its velocity again
     * before it moves. A paddle pushes with its speed times 0.01375; the speed is 3.0 on the first stroke tick and on every
     * tenth tick after it, and 2.9 otherwise. The two paddles push forward with their sum and turn with 3 times their
     * difference, which changes the turn speed by ten times that torque. Below 0.1 block per tick (after the first
     * friction) a turning boat's forces keep another slip factor and its torque is 1.6 times as large.
     * <p>
     * The slip comes from the block under the boat's center while the boat stood on ground after its last move; air there
     * counts as 0.9. A boat that left a packed-ice edge at 1.47975 blocks per tick moved 1.27037 on its first tick off the
     * ground, which solves (1.47975 f + 0.07975) f = 1.27037 for f = 0.9000. After a move without ground contact the
     * friction system keeps the velocity and turn speed (its default friction at 0x14eec7060 is 1.0) and the paddle system
     * adds no force, so the boat flies on at a constant horizontal speed. Its vertical speed follows (v - 0.04) * 0.98.
     */
    static final float PADDLE_FORCE = BoatPhysics.PADDLE_FORCE;
    static final float PADDLE_SPEED = BoatPhysics.PADDLE_SPEED;
    static final float PADDLE_STROKE_SPEED = BoatPhysics.PADDLE_STROKE_SPEED;
    static final int PADDLE_STROKE_TICKS = BoatPhysics.PADDLE_STROKE_TICKS;
    static final float PADDLE_TORQUE = BoatPhysics.PADDLE_TORQUE;
    static final float TURN_SCALE = BoatPhysics.TURN_SCALE;
    static final float SLOW_TURN_BOOST = BoatPhysics.SLOW_TURN_BOOST;
    static final double SLOW_SPEED = BoatPhysics.SLOW_SPEED;
    /** Native reversing on land, measured: 0.36 v + 0.00576 on stone and 0.9604 v + 0.0095 on packed ice. */
    static final float NATIVE_LAND_REVERSE_FORCE = BoatPhysics.NATIVE_LAND_REVERSE_FORCE;
    static final float NATIVE_AIR_SLIP = 0.9F;
    static final float NATIVE_FALL_DRAG = BoatPhysics.NATIVE_FALL_DRAG;
    static final float NATIVE_WIDTH = 1.4F;
    static final float NATIVE_HEIGHT = 0.455F;
    /**
     * The friction system's water branch slips 0.9 and keeps the paddles active. Native water paddling from rest moved
     * 0.07425, 0.13192 and 0.17863 blocks per tick and levelled off at 0.3775, which is this model with slip 0.9.
     */
    public static final float NATIVE_WATER_SLIP = 0.9F;
    /** Java's own horizontal friction for a boat in the air, and in water. */
    public static final float JAVA_AIR_FRICTION = 0.9F;

    private BedrockBoatInput() {
    }

    /** Whether the local player steers this boat on a Bedrock connection. */
    public static boolean nativeLandPhysics(final AbstractBoat boat) {
        final LocalPlayer player = Minecraft.getInstance().player;
        return BedrockInputPermissions.isBedrockConnection() && player != null && boat.getControllingPassenger() == player;
    }

    /**
     * The factor after Java's own friction that leaves the boat with native slip squared of its speed and turn speed. A
     * boat without ground contact passes a slip of 1.
     */
    public static float nativeFriction(final float javaFriction, final float slip) {
        return BoatPhysics.nativeFriction(javaFriction, slip);
    }

    /** The vertical speed after Java applied gravity. */
    public static double nativeFall(final double javaVerticalSpeed) {
        return BoatPhysics.nativeFall(javaVerticalSpeed);
    }

    /** The native slip of the block under the boat's center. */
    public static float nativeSlip(final BlockState below) {
        return below.isAir() ? NATIVE_AIR_SLIP : below.getBlock().getFriction();
    }

    /**
     * Native 1.26.60.5 boats and chest boats collide in a 1.4 by 0.455 box (their {@code minecraft:collision_box}); Java's
     * is 1.375 by 0.5625. With Java's box, a boat that flew into a wall stopped 0.0125 blocks short of the native position.
     * A player the server placed on a native boat's top stood inside Java's taller box and fell through it, and Java's
     * buoyancy, which floats a boat by its box height, held the boat 0.07 block lower on water than native.
     */
    public static EntityDimensions nativeShape(final EntityDimensions dimensions) {
        return new EntityDimensions(NATIVE_WIDTH, NATIVE_HEIGHT, dimensions.eyeHeight(), dimensions.attachments(), dimensions.fixed());
    }

    public static BlockPos below(final AbstractBoat boat) {
        return BlockPos.containing(boat.getX(), boat.getY() - 0.2, boat.getZ());
    }

    /** One paddle's force on its stroke tick, counting from 0 at the first tick with paddle input. */
    public static float paddleForce(final int strokeTick) {
        return BoatPhysics.paddleForce(strokeTick);
    }

    /**
     * Whether native treats the boat as slow. Native measures the velocity after its first friction step; Java's velocity
     * at the force step has passed both friction steps, so it is divided by slip once.
     */
    public static boolean slow(final double javaSpeed, final float slip) {
        return BoatPhysics.slow(javaSpeed, slip);
    }

    /** The forward force with both paddles, as Java velocity: native adds it before its second friction step. */
    public static float landForwardForce(final float slip, final int strokeTick, final boolean slowTurn) {
        return BoatPhysics.landForwardForce(slip, strokeTick, slowTurn);
    }

    /** The forward creep of a single turning paddle. */
    public static float landTurnForce(final float slip, final int strokeTick, final boolean slow) {
        return BoatPhysics.landTurnForce(slip, strokeTick, slow);
    }

    public static float landReverseForce(final float slip) {
        return BoatPhysics.landReverseForce(slip);
    }

    /** The change of turn speed in degrees per tick for one turning paddle. */
    public static float landTurnRate(final float slip, final int strokeTick, final boolean slow) {
        return BoatPhysics.landTurnRate(slip, strokeTick, slow);
    }

    public static void beforeTick(final AbstractBoat boat) {
        prepare(boat, Minecraft.getInstance().player, BedrockInputPermissions.isBedrockConnection());
    }

    static boolean prepare(final AbstractBoat boat, final LocalPlayer player, final boolean bedrock) {
        if (!bedrock || player == null || !player.isAlive() || !boat.isAlive()
                || player.level() != boat.level() || player.getVehicle() != boat || player.getRootVehicle() != boat
                || boat.getControllingPassenger() != player || !boat.isLocalInstanceAuthoritative()
                || !PhysicalReplayContext.pollBeforeVehicle(boat, player.input, player.input::tick)) {
            return false;
        }
        final var keys = player.input.keyPresses;
        boat.setInput(keys.left(), keys.right(), keys.forward(), keys.backward());
        return true;
    }

}
