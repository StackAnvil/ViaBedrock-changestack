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
package com.viaversion.viafabricplus.bedrock.input;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Keeps a native use cycle attached to its definition, rather than its Java carrier. */
public final class BedrockUsedItem {

    private BedrockUsedItem() {
    }

    public static boolean matches(final ItemStack held, final ItemStack active) {
        return ItemStack.isSameItem(held, active) && Objects.equals(
                BedrockItemMetadata.get(held.get(DataComponents.CUSTOM_DATA)).identifier(),
                BedrockItemMetadata.get(active.get(DataComponents.CUSTOM_DATA)).identifier());
    }

    /** Native also ends the cycle when its hand's inventory slot changes, even to an identical stack. */
    public static boolean continues(final ItemStack held, final ItemStack active, final int useSlot, final int currentSlot) {
        return useSlot == currentSlot && matches(held, active);
    }

    /** Returns the inventory slot that owns a hand's use cycle; the offhand ignores hotbar selection. */
    public static int slot(final InteractionHand hand, final int selectedSlot) {
        return hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : selectedSlot;
    }

}
