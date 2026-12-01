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

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnvilRenamePreviewTest {

    private static BedrockItem sword(final int repairCost) {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Damage", 100);
        if (repairCost > 0) {
            tag.putInt("RepairCost", repairCost);
        }
        return new BedrockItem(320, (short) 0, (byte) 1, tag);
    }

    @Test
    void renameCostsPriorWorkPlusOneAndKeepsTheItemData() {
        // Native: renaming a sword repaired once (RepairCost 1) costs 2 levels.
        final var preview = AnvilContainer.renamePreview(sword(1), BedrockItem.empty(), "Blade");
        assertEquals(2, preview.cost());
        assertEquals("Blade", preview.result().tag().getCompoundTag("display").getString("Name"));
        assertEquals(100, preview.result().tag().getInt("Damage"));
        assertEquals(1, AnvilContainer.renamePreview(sword(0), BedrockItem.empty(), "Blade").cost());
    }

    @Test
    void renameOnlyCostIsClampedBelowTooExpensive() {
        assertEquals(39, AnvilContainer.renamePreview(sword(63), BedrockItem.empty(), "Blade").cost());
    }

    @Test
    void noResultWithoutNewNameOrWithMaterial() {
        assertTrue(AnvilContainer.renamePreview(sword(0), BedrockItem.empty(), "").result().isEmpty());
        final BedrockItem named = AnvilContainer.renamePreview(sword(0), BedrockItem.empty(), "Blade").result();
        assertTrue(AnvilContainer.renamePreview(named, BedrockItem.empty(), "Blade").result().isEmpty());
        assertTrue(AnvilContainer.renamePreview(sword(0), new BedrockItem(305, (short) 0, (byte) 1), "Blade").result().isEmpty());
    }

}
