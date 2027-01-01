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

import net.raphimc.viabedrock.api.model.SwimControl;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockFlightMotion;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.BedrockMovementEffects;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.pistonmaster.stackanvil.movement.FlightMovement;
import net.pistonmaster.stackanvil.movement.WaterMovement;

public final class BedrockFlightPhysics {

    private BedrockFlightPhysics() {
    }

    public static boolean applies(final LocalPlayer player) {
        return BedrockInputPermissions.isBedrockConnection() && player.getAbilities().flying
                && PhysicalReplayContext.camera(Minecraft.getInstance().getCameraEntity()) == player && !player.isPassenger()
                && BedrockMovementEffects.flightContext(player.getId()) != null;
    }

    public static boolean retainSwimming(final Player player, final boolean original, final boolean actorSwimming) {
        return player instanceof LocalPlayer local && applies(local) ? actorSwimming : original;
    }

    public static boolean isJumping(final Player player) {
        return FlightMovement.isJumping(player.isJumping(), player instanceof LocalPlayer local && applies(local));
    }

    public static void applySwimmingControl(final LocalPlayer player) {
        if (!applies(player) || !player.isSwimming() || !player.isInWater() || isJumping(player)) {
            return;
        }
        final var material = player.level().getBlockState(BlockPos.containing(player.getEyePosition()));
        final var motion = player.getDeltaMovement();
        // Normal descent remains WantDown. Java has no independent WantDownSlow binding.
        final float vertical = WaterMovement.swimmingVertical((float) motion.y,
                SwimControl.swimmingLookY(player.getXRot(), player.xRotO),
                true, true, material.isAir(), material.liquid(), false);
        player.setDeltaMovement(motion.x, vertical, motion.z);
    }

    // The second jump press supplies flight input immediately. Gravity and drag still use the
    // movement mode from the start of this tick, before the flight toggle.
    public static float verticalVelocity(final float collisionY, final float flightY, final boolean startedInAir, final double gravity) {
        return startedInAir ? BedrockAirMovement.afterVerticalDrag(BedrockAirMovement.afterGravity(collisionY, gravity), 0.98F) : flightY;
    }

    public static void applyInput(final LocalPlayer player, final boolean startedInAir) {
        if (!applies(player)) {
            return;
        }
        ((IBedrockFlightMotion) player).viaFabricPlusBedrock$prepareFlightInput(player.xxa, player.zza, startedInAir);
        final var motion = player.getDeltaMovement();
        // Java has no independent slow ascent/descent bindings. Its filtered jump/sneak requests match normal native flight.
        final float vertical = FlightMovement.verticalInput((float) motion.y, player.xxa, player.zza, true,
                player.input.keyPresses.jump(), player.input.keyPresses.shift(), false, false,
                BedrockMovementEffects.flightContext(player.getId()));
        player.setDeltaMovement(motion.x, vertical, motion.z);
    }

}
