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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import net.raphimc.viabedrock.protocol.data.enums.DyeColor;

public final class BannerPatterns {

    private BannerPatterns() {
    }

    public static boolean isOminous(final CompoundTag tag) {
        return tag.get("Type") instanceof IntTag type && type.asInt() == 1;
    }

    public static ListTag<CompoundTag> layers(final CompoundTag tag) {
        if (!isOminous(tag)) {
            return tag.getListTag("Patterns", CompoundTag.class);
        }

        // Bedrock stores the raid captain's banner as a type with no layer list.
        final ListTag<CompoundTag> patterns = new ListTag<>(CompoundTag.class);
        patterns.add(layer("mr", DyeColor.CYAN));
        patterns.add(layer("bs", DyeColor.LIGHT_GRAY));
        patterns.add(layer("cs", DyeColor.GRAY));
        patterns.add(layer("bo", DyeColor.LIGHT_GRAY));
        patterns.add(layer("ms", DyeColor.BLACK));
        patterns.add(layer("hh", DyeColor.LIGHT_GRAY));
        patterns.add(layer("mc", DyeColor.LIGHT_GRAY));
        patterns.add(layer("bo", DyeColor.BLACK));
        return patterns;
    }

    private static CompoundTag layer(final String pattern, final DyeColor color) {
        final CompoundTag patternTag = new CompoundTag();
        patternTag.putString("Pattern", pattern);
        patternTag.putInt("Color", color.bedrockId());
        return patternTag;
    }

}
