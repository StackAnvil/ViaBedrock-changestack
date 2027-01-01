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
import com.viaversion.nbt.tag.ListTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ItemStoragePolicyTest {

    @Test
    void absentComponentsRetainPolicyButUnverifiedReplacementCannotClearItsFilters() {
        final var storage = new CompoundTag();
        storage.putInt("max_slots", 64);
        storage.putByte("allow_nested_storage_items", (byte) 1);
        storage.put("allowed_items", new ListTag<>(CompoundTag.class));
        final var descriptor = new CompoundTag();
        descriptor.putString("tags", "q.any_tag('fixture')");
        descriptor.putString("name", "minecraft:stone:3");
        final var banned = new ListTag<>(CompoundTag.class);
        banned.add(descriptor);
        storage.put("banned_items", banned);
        final var components = new CompoundTag();
        components.put("minecraft:storage_item", storage);
        final var properties = ItemStorageProperties.NONE.withComponentData(components);
        assertEquals(new ItemStoragePolicy(64, true, List.of(),
                List.of(Map.of("tags", "q.any_tag('fixture')", "name", "minecraft:stone:3"))), properties.policy());
        assertSame(properties.policy(), properties.withComponentData(new CompoundTag()).policy());
        descriptor.putInt("name", 3);
        assertNull(properties.withComponentData(components).policy());
        descriptor.putString("name", "minecraft:stone:3");
        storage.remove("allowed_items");
        assertNull(properties.withComponentData(components).policy());
        storage.put("allowed_items", new ListTag<>(CompoundTag.class));
        storage.putString("allow_nested_storage_items", "true");
        assertNull(properties.withComponentData(components).policy());
        storage.putByte("allow_nested_storage_items", (byte) 1);
        storage.putShort("max_slots", (short) 64);
        assertNull(properties.withComponentData(components).policy());
        assertEquals("minecraft:stone:3", properties.policy().bannedItems().getFirst().get("name"));
    }

}
