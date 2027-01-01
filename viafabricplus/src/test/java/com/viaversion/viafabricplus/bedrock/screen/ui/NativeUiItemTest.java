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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.google.gson.JsonObject;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class NativeUiItemTest {

    @Test
    void enchantedLeatherKeepsItsVariantAndDyeWithoutChangingTheNextPreview() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var holder = Items.LEATHER_HELMET.builtInRegistryHolder();
        if (!holder.areComponentsBound()) {
            holder.bindComponents(DataComponentMap.EMPTY);
        }
        final var mappings = mock(BedrockMappingData.class);
        final var item = new BedrockMappingData.JavaItemMapping(1, "minecraft:leather_helmet", null, null);
        when(mappings.getBedrockToJavaMetaItems()).thenReturn(Map.of("minecraft:leather_helmet", Map.of(0, item)));
        final var bag = new JsonObject();
        bag.addProperty("#item_custom_color", 0xFF123456);
        final var decorated = NativeUiItem.preview(mappings, 298 << 16 | 0x8000, bag);
        assertTrue(decorated.hasFoil());
        assertEquals(0x123456, decorated.get(DataComponents.DYED_COLOR).rgb());

        bag.addProperty("#item_custom_color", -1);
        final var plain = NativeUiItem.preview(mappings, 298 << 16, bag);
        assertFalse(plain.hasFoil());
        assertFalse(plain.has(DataComponents.DYED_COLOR));
        assertTrue(NativeUiItem.preview(mappings, -1, bag).isEmpty());
    }

    @Test
    void pocketLoomIconResolvesItsSignedIdThroughTheNamespacedBlockState() {
        final var mappings = mock(BedrockMappingData.class);
        final var tag = new CompoundTag();
        tag.putString("name", "minecraft:loom");
        final var loom = BedrockBlockState.fromNbt(tag);
        final var states = new Int2ObjectOpenHashMap<BedrockBlockState>();
        states.put(459 << 6, loom);
        when(mappings.getBedrockLegacyBlockStates()).thenReturn(states);
        final var item = new BedrockMappingData.JavaItemMapping(1, "minecraft:loom", null, null);
        when(mappings.getBedrockToJavaBlockItems()).thenReturn(Map.of("minecraft:loom", Map.of(loom, item)));

        assertEquals(item, NativeUiItem.mapping(mappings, -13369344));
    }

}
