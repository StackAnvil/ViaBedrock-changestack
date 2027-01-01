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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.Blocks;

/** Target 1.26.60.5 climbing stages, before collision and after ordinary gravity. */
public final class BedrockClimbingPhysics {

    private static final float CLIMB_SPEED = 0.2F;
    private static final float SCAFFOLDING_SPEED = 0.15F;
    private static final int SCAFFOLDING_JUMP_TICKS = 6;

    private BedrockClimbingPhysics() {
    }

    public static boolean applies(final LocalPlayer player) {
        if (!climbs(player) || !player.onClimbable()) {
            return false;
        }
        final var state = player.getInBlockState();
        return state.is(Blocks.LADDER) || state.is(Blocks.VINE)
                || state.is(Blocks.TWISTING_VINES) || state.is(Blocks.TWISTING_VINES_PLANT)
                || state.is(Blocks.WEEPING_VINES) || state.is(Blocks.WEEPING_VINES_PLANT);
    }

    public static boolean inScaffolding(final LocalPlayer player) {
        return climbs(player) && player.getInBlockState().is(Blocks.SCAFFOLDING);
    }

    public static boolean overScaffolding(final LocalPlayer player) {
        return climbs(player) && player.level().getBlockState(player.blockPosition().below()).is(Blocks.SCAFFOLDING);
    }

    private static boolean climbs(final LocalPlayer player) {
        return BedrockInputPermissions.isBedrockConnection() && !player.getAbilities().flying
                && !player.isSpectator() && !player.isFallFlying() && !player.isSwimming()
                && !player.isInWater() && !player.isInLava();
    }

    public static double beforeMovement(final double verticalMotion, final boolean jumping, final boolean sneaking) {
        if (jumping) {
            return CLIMB_SPEED;
        }
        return sneaking && verticalMotion < 0 ? 0 : Math.max(verticalMotion, -CLIMB_SPEED);
    }

    public static double afterGravity(final double verticalMotion, final boolean horizontalCollision) {
        return horizontalCollision ? CLIMB_SPEED : verticalMotion;
    }

    /** Native scaffolding sets its speed before the move and does not clamp a fall or horizontal motion. */
    public static double beforeScaffoldingMovement(final double verticalMotion, final boolean jumping, final boolean sneaking,
                                                   final boolean inScaffolding, final boolean overScaffolding) {
        if (jumping && inScaffolding) {
            return SCAFFOLDING_SPEED;
        }
        return descendsScaffolding(jumping, sneaking, inScaffolding, overScaffolding) ? -SCAFFOLDING_SPEED : verticalMotion;
    }

    /** A native scaffolding descent skips gravity for that tick; only drag applies after the move. */
    public static boolean descendsScaffolding(final boolean jumping, final boolean sneaking,
                                              final boolean inScaffolding, final boolean overScaffolding) {
        return sneaking && overScaffolding && !(jumping && inScaffolding);
    }

    public static int scaffoldingJumpTicks(final int previousTicks, final boolean holdingOnScaffolding) {
        return holdingOnScaffolding ? previousTicks + 1 : 0;
    }

    /** Native jumps from a scaffolding top only on the sixth grounded tick with jump held. */
    public static boolean releasesScaffoldingJump(final int ticks) {
        return ticks >= SCAFFOLDING_JUMP_TICKS;
    }

}
