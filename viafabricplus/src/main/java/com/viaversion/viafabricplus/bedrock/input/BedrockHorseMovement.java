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

import net.pistonmaster.stackanvil.movement.RidingPhysics;

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockRidingJump;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.equine.ZombieHorse;

/** Native ridden movement for a horse that the local player controls as a client-predicted Bedrock vehicle. */
public final class BedrockHorseMovement {

    static final float JUMP_REDUCED_STEP = 0.5625F;
    static final float RIDDEN_STEP = 1.0625F;
    static final float NATIVE_WIDTH = 1.4F;

    private BedrockHorseMovement() {
    }

    public static boolean applies(final AbstractHorse horse) {
        return isNativeHorse(horse) && BedrockVehiclePredictions.predicts(horse);
    }

    /** The passenger update clears ground contact before the local exit correction arrives. */
    static void restoreJumpExit(final LocalPlayer player) {
        if (player.isPassenger() || player.onGround()) {
            return;
        }
        final var body = player.getBoundingBox();
        if (player.level().noCollision(player, body.move(0, -0.001, 0))
                || !player.level().noCollision(player, body.move(0, 0.001, 0))) {
            return;
        }
        player.setPos(player.getX(), player.getY() + 0.001, player.getZ());
        player.setOnGround(true);
    }

    static boolean isNativeHorse(final AbstractHorse horse) {
        return horse instanceof Horse || horse instanceof Donkey || horse instanceof Mule
                || horse instanceof SkeletonHorse || horse instanceof ZombieHorse;
    }

    /**
     * Native 1.26.60.5 horses, donkeys and mules collide in a box 1.4 blocks wide; Java's is 1.3964844 wide. Ridden into
     * a wall face at x 8 on BDS, all three native mounts stopped with their center at x 7.3, while a Java-sized horse
     * stopped 0.0018 block short. Skeleton and zombie horses keep Java's width, as no paired capture measured them.
     */
    public static EntityDimensions nativeShape(final EntityType<?> type, final EntityDimensions dimensions) {
        return type == EntityTypes.HORSE || type == EntityTypes.DONKEY || type == EntityTypes.MULE
                ? new EntityDimensions(NATIVE_WIDTH, dimensions.height(), dimensions.eyeHeight(), dimensions.attachments(), dimensions.fixed())
                : dimensions;
    }

    /** The ridden step height, limited on blocks that also reduce the native jump factor. */
    public static float maxUpStep(final AbstractHorse horse) {
        return blockJumpFactor(horse) < 1F ? JUMP_REDUCED_STEP : RIDDEN_STEP;
    }

    /** The ridden jump velocity; native applies the block jump factor to the jump boost as well. */
    public static float jumpPower(final AbstractHorse horse, final float scale) {
        final float factor = blockJumpFactor(horse);
        return (float) horse.getAttributeValue(Attributes.JUMP_STRENGTH) * scale * factor + horse.getJumpBoostPower() * factor;
    }

    /** Whether native keeps counting this vehicle's jump charge from the cooldown when jump is pressed again. */
    public static boolean chargesFromCooldown(final Entity vehicle) {
        return vehicle instanceof AbstractHorse horse && applies(horse);
    }

    public static void beforeTick(final AbstractHorse horse) {
        prepare(horse, Minecraft.getInstance().player, BedrockInputPermissions.isBedrockConnection());
    }

    /**
     * Native reads the rider's input before it moves the horse, so the horse answers a key on the tick that reports it.
     * Java ticks the horse before its rider, so gather the rider's input and riding jump here, as boats do.
     */
    static boolean prepare(final AbstractHorse horse, final LocalPlayer player, final boolean bedrock) {
        if (!bedrock || player == null || !player.isAlive() || !horse.isAlive() || player.level() != horse.level()
                || player.getVehicle() != horse || player.getRootVehicle() != horse || horse.getControllingPassenger() != player
                || !horse.isLocalInstanceAuthoritative() || !applies(horse)) {
            return false;
        }
        final boolean wasJumping = player.input.keyPresses.jump();
        if (!PhysicalReplayContext.pollBeforeVehicle(horse, player.input, player.input::tick)) {
            return false;
        }
        ((IBedrockRidingJump) player).viaFabricPlusBedrock$stepRidingJumpBeforeVehicle(wasJumping);
        return true;
    }

    /**
     * The rider's move input for a client-predicted horse. Native moves the horse with the full input, while Java's rider
     * scales it by 0.98 first and only in its own later tick.
     */
    public static float riddenInput(final AbstractHorse horse, final LocalPlayer player, final float javaValue, final boolean forward) {
        if (!applies(horse)) {
            return javaValue;
        }
        final var move = player.input.getMoveVector();
        return forward ? move.y : move.x;
    }

    /**
     * One tick of the riding jump charge for a held, pressed or released jump. A new press keeps counting from the
     * cooldown, so a release during the cooldown has a negative power, which native ignores.
     */
    public static RidingJump stepRidingJump(final int ticks, final float scale, final boolean wasJumping, final boolean jumping) {
        final var result = RidingPhysics.stepRidingJump(ticks, scale, wasJumping, jumping);
        return new RidingJump(result.ticks(), result.scale(), result.released(), result.power());
    }

    /**
     * Java zeroes each horizontal velocity axis below 0.003. A native predicted horse has no such cutoff: after the rider
     * lets go, its speed keeps falling by the 0.546 friction until the steps drop below float precision.
     */
    public static double horizontalSpeedCutoff(final Entity entity, final double javaCutoff) {
        return entity instanceof AbstractHorse horse && applies(horse) ? 0D : javaCutoff;
    }

    private static float blockJumpFactor(final AbstractHorse horse) {
        final var level = horse.level();
        final float here = level.getBlockState(horse.blockPosition()).getBlock().getJumpFactor();
        final float below = level.getBlockState(horse.getBlockPosBelowThatAffectsMyMovement()).getBlock().getJumpFactor();
        return here == 1F ? below : here;
    }

    /** Move the horse yaw part of the way toward the rider yaw, as native ground rotation does each tick. */
    public static float easeYaw(final float horseYaw, final float riderYaw) {
        return RidingPhysics.easeYaw(horseYaw, riderYaw);
    }

    /** The riding jump charge after a tick, and the jump power when the tick released the jump. */
    public record RidingJump(int ticks, float scale, boolean released, int power) {
    }

}
