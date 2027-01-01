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
package net.raphimc.viabedrock.protocol.data;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;

final class ClassicLighting {

    private ClassicLighting() {
    }

    static void apply(final CompoundTag registries) {
        final CompoundTag dimensions = registries.getCompoundTag(RegistryKeys.DIMENSION_TYPE);
        // Zero-light colors after the two classic lifts at minimum brightness.
        ambient(dimensions, Dimension.OVERWORLD, 0x0F0F0F);
        ambient(dimensions, Dimension.NETHER, 0x4C4036);
        ambient(dimensions, Dimension.END, 0x3D4C44);

        final CompoundTag tracks = registries.getCompoundTag(RegistryKeys.TIMELINE).getCompoundTag("minecraft:day").getCompoundTag("tracks");
        final ListTag<CompoundTag> factors = new ListTag<>(CompoundTag.class);
        final ListTag<CompoundTag> colors = new ListTag<>(CompoundTag.class);
        // Java interpolates between samples and wraps from the last keyframe to the first.
        for (int tick = 0; tick < 24000; tick += 100) {
            double phase = (tick + 1) / 24000D - 0.25D;
            if (phase < 0) {
                phase++;
            }
            final double angle = (2 * phase + (1 - Math.cos(phase * Math.PI)) / 2) / 3;
            final double cosine = Math.cos(angle * 2 * Math.PI);
            final double daylight = Math.clamp(2 * cosine + 0.2, 0, 1);
            final double strength = 0.2 + 0.8 * daylight;
            final double progress = Math.clamp(cosine / 0.8 + 0.5, 0, 1);
            final double alpha = Math.abs(cosine) > 0.4 ? 0 : 0.01 + 0.99 * Math.sin(progress * Math.PI);
            final double tint = 0.3 * alpha * alpha;
            final double base = (1 - tint) * (strength * 0.95 + 0.05);
            final double warmth = strength * 0.65 + 0.35;
            final double red = (base + tint * (progress * 0.3 + 0.7)) * warmth;
            final double green = (base + tint * (progress * progress * 0.7 + 0.2)) * warmth;
            final double blue = base + tint * 0.2;
            // Keep the peak in the scalar track so dark colors retain eight bits of chromatic precision.
            final double peak = Math.max(red, Math.max(green, blue));
            final CompoundTag factor = new CompoundTag();
            factor.putInt("ticks", tick);
            factor.putFloat("value", (float) peak);
            factors.add(factor);
            final CompoundTag color = new CompoundTag();
            color.putInt("ticks", tick);
            color.putInt("value", channel(red / peak) << 16 | channel(green / peak) << 8 | channel(blue / peak));
            colors.add(color);
        }
        tracks.getCompoundTag("minecraft:visual/sky_light_factor").put("keyframes", factors);
        tracks.getCompoundTag("minecraft:visual/sky_light_color").put("keyframes", colors);
    }

    private static int channel(final double value) {
        return (int) Math.round(value * 255);
    }

    private static void ambient(final CompoundTag dimensions, final Dimension dimension, final int rgb) {
        dimensions.getCompoundTag(dimension.getKey()).getCompoundTag("attributes").putInt("minecraft:visual/ambient_light_color", rgb);
    }

}
