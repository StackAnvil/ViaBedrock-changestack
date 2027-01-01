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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class DroppedItemEntityTest {

    @Test
    void stackEventsUseTheLowByteAndPreserveAlreadySentStacks() {
        final var spawn = new StructuredItem(7, 1, new StructuredDataContainer());
        final var drop = new DroppedItemEntity(null, 10, 11, 12, spawn, 16);
        final var first = drop.updateStackSize(0x103);
        assertEquals(7, first.identifier());
        assertEquals(3, first.amount());
        assertEquals(16, drop.updateStackSize(-1).amount());
        assertNull(drop.updateStackSize(20));
        assertEquals(1, spawn.amount());
        assertEquals(3, first.amount());
        assertTrue(drop.updateStackSize(0).isEmpty());
    }

}
