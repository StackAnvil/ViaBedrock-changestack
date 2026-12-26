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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.DyedColor;
import com.viaversion.viaversion.api.minecraft.item.data.Enchantments;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.util.Key;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BlockEntityItemTest {

    @Test
    void blockEntityItemsKeepDyeDamageAndNamedEnchantments() {
        final Enchantments enchantments = new Enchantments(true);
        enchantments.add(1, 3);
        final StructuredDataContainer data = new StructuredDataContainer(new StructuredData<?>[]{
                StructuredData.of(StructuredDataKey.DYED_COLOR1_21_5, new DyedColor(0x24BFCF), 0),
                StructuredData.of(StructuredDataKey.DAMAGE, 12, 1),
                StructuredData.of(StructuredDataKey.ENCHANTMENTS1_21_5, enchantments, 2)
        });
        try (var via = mockStatic(Via.class)) {
            final ViaManager manager = mock(ViaManager.class, RETURNS_DEEP_STUBS);
            via.when(Via::getManager).thenReturn(manager);
            final var protocol = mock(Protocol26_3To26_4.class, RETURNS_DEEP_STUBS);
            final var protocols = manager.getProtocolManager();
            doReturn(protocol).when(protocols).getProtocol(Protocol26_3To26_4.class);
            when(protocol.mappedTypes()).thenReturn(VersionedTypes.V26_4);
            final var items = protocol.getMappingData().getFullMappings(MappingData.MappingType.ITEM);
            doReturn(Key.of("minecraft:leather_helmet")).when(items).mappedKeyFromMappedId(17);

            final UserConnection user = mock(UserConnection.class);
            final CompoundTag registry = new CompoundTag();
            registry.put("minecraft:protection", new CompoundTag());
            registry.put("minecraft:unbreaking", new CompoundTag());
            final CompoundTag registries = new CompoundTag();
            registries.put("minecraft:enchantment", registry);
            final GameSessionStorage game = mock(GameSessionStorage.class);
            when(user.get(GameSessionStorage.class)).thenReturn(game);
            when(game.getJavaRegistries()).thenReturn(registries);

            final CompoundTag stack = JavaItemRegistry.serialize(user, new StructuredItem(17, 1, data));
            assertEquals("minecraft:leather_helmet", stack.getString("id"));
            assertEquals(1, stack.getInt("count"));
            final CompoundTag components = stack.getCompoundTag("components");
            assertEquals(0x24BFCF, components.getInt("minecraft:dyed_color"));
            assertEquals(12, components.getInt("minecraft:damage"));
            assertEquals(3, components.getCompoundTag("minecraft:enchantments").getInt("minecraft:unbreaking"));
            assertFalse(JavaItemRegistry.serialize(user, new StructuredItem(17, 1, new StructuredDataContainer())).contains("components"));
        }
    }

}
