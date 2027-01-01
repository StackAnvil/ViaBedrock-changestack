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
package com.viaversion.viafabricplus.bedrock.inventory;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

/** Supplies the inputs for the Java illustration without moving the physical Bedrock slots. */
public final class CartographyPreview {

    private CartographyPreview() {
    }

    public static ItemStack input(final int slot, final ItemStack top, final ItemStack bottom) {
        final String first = BedrockItemMetadata.get(top.get(DataComponents.CUSTOM_DATA)).identifier();
        final String second = BedrockItemMetadata.get(bottom.get(DataComponents.CUSTOM_DATA)).identifier();
        if (!"minecraft:filled_map".equals(first)) {
            if ("minecraft:filled_map".equals(second)) {
                return slot == 0 ? bottom : top;
            }
            // Java treats a second-slot map, paper or glass as a clone, extension or lock even without a map.
            if (slot == 1 && (first != null || second != null)) {
                return ItemStack.EMPTY;
            }
        }
        return slot == 0 ? top : bottom;
    }

}
