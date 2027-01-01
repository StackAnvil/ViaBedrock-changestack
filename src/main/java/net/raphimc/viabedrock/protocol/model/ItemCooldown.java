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
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.minecraft.item.data.UseCooldown;
import com.viaversion.viaversion.util.Key;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

public record ItemCooldown(String category, float seconds) {

    public ItemCooldown {
        category = Key.namespaced(category);
        if (!Float.isFinite(seconds) || seconds < 0F) {
            throw new IllegalArgumentException("Invalid item cooldown duration: " + seconds);
        }
    }

    public static ItemCooldown fromNetworkComponents(final CompoundTag components) {
        if (components.get("minecraft:cooldown") instanceof CompoundTag cooldown
                && cooldown.get("category") instanceof StringTag category
                && cooldown.get("duration") instanceof NumberTag duration) {
            return new ItemCooldown(category.getValue(), duration.asFloat());
        }
        if (components.get("minecraft:food") instanceof CompoundTag food
                && food.get("cooldown_type") instanceof StringTag category
                && food.get("cooldown_time") instanceof NumberTag ticks && ticks.asInt() > 0) {
            return new ItemCooldown(category.getValue(), ticks.asInt() / 20F);
        }
        return null;
    }

    public static String javaGroup(final String category) {
        // Bedrock category names need not be legal Java resource identifiers.
        final String prefix = "viabedrock:cooldown/";
        final byte[] bytes = Key.namespaced(category).getBytes(StandardCharsets.UTF_8);
        // Java reads group identifiers with a 32767-character limit. Keep the compact names outside the hex namespace.
        if (bytes.length > (Short.MAX_VALUE - prefix.length()) / 2) {
            return prefix + "long/" + UUID.nameUUIDFromBytes(bytes);
        }
        return prefix + HexFormat.of().formatHex(bytes);
    }

    public UseCooldown javaComponent() {
        return new UseCooldown(this.seconds, javaGroup(this.category));
    }

}
