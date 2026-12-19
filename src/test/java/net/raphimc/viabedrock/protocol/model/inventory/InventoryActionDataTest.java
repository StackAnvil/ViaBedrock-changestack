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
package net.raphimc.viabedrock.protocol.model.inventory;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class InventoryActionDataTest {

    @Test
    void retainsIndependentBeforeAndAfterSnapshotsAcrossItemMutation() {
        final var nested = new CompoundTag();
        nested.putInt("value", 4);
        final var tag = new CompoundTag();
        tag.put("nested", nested);
        final var item = new BedrockItem(257, (short) 2, (byte) 4, tag,
                new String[] {"minecraft:stone"}, new String[] {"minecraft:dirt"}, 8, 9, 10);
        final var expected = item.copy();
        final var action = new InventoryActionData(new InventorySource(InventorySourceType.Container_Inventory,
                (byte) 6, InventorySourceFlags.No_Flag), 9, item, item);

        item.setAmount(7);
        item.setData(3);
        item.setNetId(11);
        item.setBlockRuntimeId(12);
        item.setBlockingTicks(13);
        nested.putInt("value", 14);
        item.canPlace()[0] = "minecraft:gravel";
        item.canBreak()[0] = "minecraft:sand";

        assertEquals(expected, action.fromItem());
        assertEquals(expected, action.toItem());
        assertNotSame(item, action.fromItem());
        assertNotSame(action.fromItem(), action.toItem());

        action.toItem().setAmount(1);
        action.toItem().tag().getCompoundTag("nested").putInt("value", 15);
        action.toItem().canPlace()[0] = "minecraft:sand";
        assertEquals(expected, action.fromItem());
    }

}
