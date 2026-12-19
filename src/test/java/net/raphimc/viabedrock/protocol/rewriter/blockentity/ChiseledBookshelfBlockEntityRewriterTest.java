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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChiseledBookshelfBlockEntityRewriterTest {

    @Test
    void booksKeepTheirShelfPositionAndEmptySlotsAreOmitted() {
        // The Hive saves every slot with Slot 0, in order: a book in slot 0, empty slots as "minecraft:air", a book in slot 4.
        final ListTag<CompoundTag> bedrock = new ListTag<>(CompoundTag.class);
        for (final String name : new String[]{"minecraft:book", "minecraft:air", "minecraft:air", "minecraft:air", "minecraft:enchanted_book", "minecraft:air"}) {
            final CompoundTag entry = new CompoundTag();
            entry.putString("Name", name);
            entry.putByte("Slot", (byte) 0);
            entry.putByte("Count", (byte) 1);
            bedrock.add(entry);
        }
        final ListTag<CompoundTag> java = ChiseledBookshelfBlockEntityRewriter.rewriteBooks(bedrock, entry -> {
            if (entry.getString("Name").equals("minecraft:air")) {
                return null;
            }
            final CompoundTag item = new CompoundTag();
            item.putString("id", entry.getString("Name"));
            item.putInt("count", 1);
            return item;
        });
        assertEquals(2, java.size());
        assertEquals("minecraft:book", java.get(0).getString("id"));
        assertEquals(0, java.get(0).getByte("Slot"));
        assertEquals("minecraft:enchanted_book", java.get(1).getString("id"));
        assertEquals(4, java.get(1).getByte("Slot"));
    }

}
