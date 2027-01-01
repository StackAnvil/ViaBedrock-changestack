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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeBundleResult;

import java.io.IOException;

/** Bundle operation sounds share the selected native level-event resources and captions. */
public final class BedrockInventorySounds {

    private BedrockInventorySounds() {
    }

    public static void play(final NativeBundleResult.Sound sound) {
        final var player = Minecraft.getInstance().player;
        if (player == null || sound == NativeBundleResult.Sound.NONE) {
            return;
        }
        try {
            BedrockSoundPlayback.playLevel(BedrockServerResources.library(), sound.event(), center(player.getBoundingBox()));
        } catch (final IOException unavailable) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not resolve Bedrock inventory sound", unavailable);
        }
    }

    static Vec3 center(final AABB box) {
        // Native position helper140ba2af0(mode1) selects the float AABB center.
        final float x = (float) box.minX;
        final float y = (float) box.minY;
        final float z = (float) box.minZ;
        return new Vec3(((float) box.maxX - x) * .5F + x, ((float) box.maxY - y) * .5F + y, ((float) box.maxZ - z) * .5F + z);
    }

}
