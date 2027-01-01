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
package com.viaversion.viafabricplus.bedrock.render.light;

import net.pistonmaster.stackanvil.environment.Weather;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import org.jetbrains.annotations.Nullable;

/** Verified classic cloud fog scope for Bedrock 1.26.51.1. */
public final class BedrockCloudFog {

    private BedrockCloudFog() {
    }

    public static boolean active(final Minecraft minecraft) {
        final Dimension dimension = BedrockLightmapExtractor.lightingDimension(minecraft);
        if (dimension == null) {
            return false;
        }
        final var camera = minecraft.gameRenderer.mainCamera();
        final boolean obscured = camera.entity() instanceof LivingEntity living
            && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
        return supported(dimension, minecraft.options.getCloudStatus(), camera.getFogType(),
            minecraft.level.getRainLevel(1F), minecraft.level.getThunderLevel(1F), obscured,
            minecraft.gui.hud.getBossOverlay().shouldCreateWorldFog(), minecraft.options.getEffectiveRenderDistance());
    }

    static boolean supported(final @Nullable Dimension dimension, final CloudStatus clouds, final FogType fluid,
                             final float rain, final float thunder, final boolean obscured,
                             final boolean bossFog, final int effectiveChunks) {
        return Weather.cloudFog(dimension == Dimension.OVERWORLD, clouds == CloudStatus.FANCY, fluid == FogType.NONE,
                rain, thunder, obscured, bossFog, effectiveChunks);
    }

}
