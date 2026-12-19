/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.container.block;

import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FurnaceOutputSlotTest {

    @Test
    void rejectsInsertionIntoCookingResultsButAllowsTakingThem() {
        final List<FurnaceContainer> containers = List.of(
                new FurnaceContainer(null, (byte) 1, null, null),
                new BlastFurnaceContainer(null, (byte) 1, null, null),
                new SmokerContainer(null, (byte) 1, null, null));
        final BedrockItem item = new BedrockItem(1, (short) 0, (byte) 1);
        for (final FurnaceContainer container : containers) {
            assertTrue(container.canPlaceItem(0, item, 1));
            assertTrue(container.canPlaceItem(1, item, 1));
            assertFalse(container.canPlaceItem(2, item, 1));
            container.setItem(2, item);
            assertTrue(container.canTakeItem(2, 1));
            assertTrue(container.canPlaceItem(2, BedrockItem.empty(), 0));
        }
    }

}
