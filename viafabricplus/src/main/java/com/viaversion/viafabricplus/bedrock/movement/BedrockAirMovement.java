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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.MotionFriction;

/** Ordinary ground and air motion; liquid, glide, flight and mounted paths have separate stages. */
public final class BedrockAirMovement {

    /**
     * ComputeRestitution bounces only a fall faster than this fixed speed. Java compares the fall with the entity's
     * effective gravity instead.
     */
    public static final float BOUNCE_SPEED = 0.08F;

    private BedrockAirMovement() {
    }

    public static boolean applies(final LocalPlayer player) {
        return usesNativeMotionCutoff(player) && !player.isInWater() && !player.isInLava();
    }

    /**
     * Native walking and swimming keep only the post-collision 2^-23 cutoff of {@link #afterCollision}. Java's 0.003
     * stop speed would end a release coast in water or lava early, while native keeps sliding by 0.8 or 0.5 per tick.
     */
    public static boolean usesNativeMotionCutoff(final LocalPlayer player) {
        return BedrockInputPermissions.isBedrockConnection() && !player.getAbilities().flying
                && !player.isPassenger() && !player.isFallFlying()
                && PhysicalReplayContext.camera(Minecraft.getInstance().getCameraEntity()) == player;
    }

    public static Vec3 afterCollision(final Vec3 motion) {
        // Gravity handles Y separately. Preserve the surviving doubles until the existing friction stage.
        return new Vec3(MotionFriction.belowCutoff((float) motion.x) ? Math.copySign(0D, motion.x) : motion.x,
                motion.y, MotionFriction.belowCutoff((float) motion.z) ? Math.copySign(0D, motion.z) : motion.z);
    }

    /**
     * Native slow falling lowers gravity only while the player already moves down. From rest, the first tick keeps
     * full gravity; Java also lowers it at zero vertical motion.
     */
    public static double effectiveGravity(final double motionY, final double baseGravity, final double javaGravity) {
        return motionY == 0D ? baseGravity : javaGravity;
    }

    public static float afterGravity(final double motionY, final double gravity) {
        // ApplyGravity stores float motion before the separate drag system reads it.
        return (float) motionY - (float) gravity;
    }

    public static float afterVerticalDrag(final double motionY, final float friction) {
        return (float) motionY * friction;
    }

    /**
     * Native restitution reflects the fall speed alone. ApplyGravityWithBounceCorrection then replaces gravity for the
     * bounce tick: it solves the contact time from the distance fallen under constant gravity and applies gravity only
     * for the rest of the tick. Java instead adds linear sub-tick gravity and drag to the reflection, then applies full
     * gravity, so its bounce starts lower.
     */
    public static float afterBounceGravity(final double motionY, final double gravity, final float fallSpeed, final float fallen) {
        final float scale = Math.abs((float) gravity);
        if (MotionFriction.belowCutoff(fallen) || MotionFriction.belowCutoff(scale)) {
            return (float) motionY;
        }
        final float contact = Math.abs((Math.abs(fallSpeed)
                - (float) Math.sqrt((scale + scale) * Math.abs(fallen) + fallSpeed * fallSpeed)) / (float) gravity);
        return (1F - contact) * Math.signum(fallSpeed) * scale + (float) motionY;
    }

}
