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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.model.NativeBossBarTints;
import org.jetbrains.annotations.Nullable;

/**
 * The native tint of each shown Bedrock boss bar. The Bedrock client draws the gray bar's progress multiplied by the
 * tint over an untinted gray background, which matches Java's white bar sprites.
 */
public final class BedrockBossBarTints {

    public static final Identifier BACKGROUND = Identifier.withDefaultNamespace("boss_bar/white_background");
    public static final Identifier PROGRESS = Identifier.withDefaultNamespace("boss_bar/white_progress");
    private static final Map<UUID, Integer> TINTS = new HashMap<>();

    private BedrockBossBarTints() {
    }

    /** The stock filled_progress_bar clips its center between two four-unit borders. */
    public static int fillPixels(final float progress, final int width, final int scale) {
        if (!(progress > 0F)) {
            return 0;
        }
        if (progress >= 1F) {
            return width * scale;
        }
        // On 1.26.70.3 the center advances at three quarters of a physical pixel.
        return (int) Math.floor((4F + (width - 8) * progress) * scale + 0.25F);
    }

    /** The center spans five texture columns. Clipping also shortens the sampled source region. */
    public static int shadeStart(final float progress, final int width, final int scale, final int fill) {
        if (!(progress > 0.8F)) {
            return fill;
        }
        final int border = 4 * scale;
        final int center = Math.min(fill, width * scale - border) - border;
        return Math.min(fill, border + Math.round(center * 0.8F / Math.min(1F, progress)));
    }

    /** Replaces every tint with the server's latest snapshot of shown bars. */
    public static void accept(final NativeBossBarTints tints) {
        TINTS.clear();
        for (final NativeBossBarTints.Bar bar : tints.bars()) {
            TINTS.put(bar.id(), bar.rgb());
        }
    }

    public static void clear() {
        TINTS.clear();
    }

    /** The opaque ARGB tint for a Java boss event, or null to keep Java's colored bar. */
    @Nullable
    public static Integer argb(final UUID bar) {
        final Integer rgb = TINTS.get(bar);
        return rgb == null ? null : 0xFF000000 | rgb;
    }

}
