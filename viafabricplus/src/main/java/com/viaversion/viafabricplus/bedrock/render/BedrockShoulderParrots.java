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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import java.util.List;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.player.Player;

/** The Java shoulder layer draws perched parrots as part of the player model. */
public final class BedrockShoulderParrots {

    private BedrockShoulderParrots() {
    }

    public static void extract(final Avatar avatar, final AvatarRenderState state) {
        if (!(avatar instanceof Player player) || !player.isVehicle() || !enabled()) {
            return;
        }
        final Parrot left = bird(player, 0);
        final Parrot right = bird(player, 1);
        if (left != null) {
            state.parrotOnLeftShoulder = left.getVariant();
        }
        if (right != null) {
            state.parrotOnRightShoulder = right.getVariant();
        }
    }

    public static boolean onShoulder(final Entity entity) {
        return entity instanceof Parrot && entity.getVehicle() instanceof Player player && enabled()
                && (bird(player, 0) == entity || bird(player, 1) == entity);
    }

    private static boolean enabled() {
        return BedrockInputPermissions.isBedrockConnection() && !FeelFeature.NATIVE_WORLD_ACTORS.enabled()
                && !FeelFeature.NATIVE_PLAYER_SKINS.enabled();
    }

    private static Parrot bird(final Player player, final int seat) {
        if (player.isInvisible() || player.isSpectator()) {
            return null;
        }
        final List<Entity> riders = player.getPassengers();
        if (riders.size() <= seat || !(riders.get(seat) instanceof Parrot bird)) {
            return null;
        }
        // A shoulder model cannot show a separate name or outline.
        return bird.isInvisible() || bird.hasCustomName() || bird.isCurrentlyGlowing() ? null : bird;
    }

}
