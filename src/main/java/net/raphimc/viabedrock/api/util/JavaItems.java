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
package net.raphimc.viabedrock.api.util;

import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;

import java.util.Map;
import java.util.Objects;

/** Value equality for translated Java items. */
public final class JavaItems {

    private JavaItems() {
    }

    /**
     * Compares identifier, amount and component values. {@code StructuredItem.equals} compares the component
     * container by reference, so two translations of the same Bedrock item never compare equal.
     */
    public static boolean same(final Item first, final Item second) {
        if (first == second) {
            return true;
        }
        if (!(first instanceof StructuredItem firstItem) || !(second instanceof StructuredItem secondItem)) {
            return Objects.equals(first, second);
        }
        return firstItem.identifier() == secondItem.identifier() && firstItem.amount() == secondItem.amount()
                && firstItem.dataContainer().data().equals(secondItem.dataContainer().data());
    }

    public static boolean same(final Map<Integer, Item> first, final Map<Integer, Item> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (final Map.Entry<Integer, Item> entry : first.entrySet()) {
            if (!same(entry.getValue(), second.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

}
