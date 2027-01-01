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

import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaItemsTest {

    @Test
    void separateTranslationsOfTheSameDamagedToolAreTheSame() {
        final Item first = tool(12);
        final Item second = tool(12);
        assertNotEquals(first, second, "StructuredItem compares components by reference");
        assertTrue(JavaItems.same(Map.of(0, first), Map.of(0, second)));
    }

    @Test
    void componentAmountAndSlotChangesAreDifferent() {
        assertFalse(JavaItems.same(tool(12), tool(13)));
        final Item more = tool(12);
        more.setAmount(2);
        assertFalse(JavaItems.same(tool(12), more));
        assertFalse(JavaItems.same(Map.of(0, tool(12)), Map.of(1, tool(12))));
    }

    private static Item tool(final int damage) {
        return new StructuredItem(42, 1, new StructuredDataContainer(new StructuredData<?>[]{
                StructuredData.of(StructuredDataKey.DAMAGE, damage, 0)}));
    }

}
