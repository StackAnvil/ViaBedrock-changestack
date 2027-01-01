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
package net.raphimc.viabedrock.api.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.FloatTag;

/** Retained-motion coefficients read from the native block cache. */
public final class NativeBlockFriction {

    private NativeBlockFriction() {
    }

    /** Only for hardcoded types from the pinned vanilla palette, excluding server-defined blocks. */
    public static float vanilla(final String identifier) {
        return switch (identifier) {
            case "minecraft:air", "minecraft:unknown" -> 0.9F;
            case "minecraft:blue_ice" -> 0.989F;
            case "minecraft:ice", "minecraft:packed_ice", "minecraft:frosted_ice" -> 0.98F;
            case "minecraft:slime", "minecraft:honey_block" -> 0.8F;
            default -> 0.6F;
        };
    }

    /** Null leaves unresolved defaults and component forms unknown to the consumer. */
    public static Float explicit(final CompoundTag components) {
        if (components == null || !(components.get("minecraft:friction") instanceof CompoundTag friction)) {
            return null;
        }
        return 1F - (friction.get("value") instanceof FloatTag value ? value.asFloat() : 0F);
    }

}
