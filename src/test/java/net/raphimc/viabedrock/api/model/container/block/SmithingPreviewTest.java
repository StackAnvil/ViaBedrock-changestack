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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.packet.TrimDataPackets;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.SmithingRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.TrimDataStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SmithingPreviewTest {

    private static final int TEMPLATE = 900;
    private static final int CHESTPLATE = 901;
    private static final int GOLD = 902;

    @Test
    void fullTrimTableUsesTheLastCompleteRegistryUntilTheServerClearsIt() throws Exception {
        final Map<Class<?>, Object> stores = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "get" -> stores.get(args[0]);
                    case "put" -> stores.put(args[0].getClass(), args[0]);
                    default -> null;
                });
        final ItemRewriter items = mock(ItemRewriter.class);
        when(items.itemIdentifier(any(BedrockItem.class))).thenAnswer(call -> switch (((BedrockItem) call.getArgument(0)).identifier()) {
            case TEMPLATE -> "minecraft:coast_armor_trim_smithing_template";
            case CHESTPLATE -> "minecraft:iron_chestplate";
            case GOLD -> "minecraft:gold_ingot";
            default -> null;
        });
        stores.put(ItemRewriter.class, items);
        stores.put(TrimDataStorage.class, new TrimDataStorage(
                List.of(new TrimDataStorage.Pattern("minecraft:coast_armor_trim_smithing_template", "coast")),
                List.of(new TrimDataStorage.Material("gold", "§p", "minecraft:gold_ingot"))));
        final SmithingRecipe trim = new SmithingRecipe("trim", UUID.randomUUID(), "smithing_table", 0,
                new ItemDescriptor.ItemNameDescriptor("minecraft:coast_armor_trim_smithing_template", -1),
                new ItemDescriptor.ItemNameDescriptor("minecraft:iron_chestplate", -1),
                new ItemDescriptor.ItemNameDescriptor("minecraft:gold_ingot", -1), BedrockItem.empty());
        final CraftingDataTracker recipes = mock(CraftingDataTracker.class);
        stores.put(CraftingDataTracker.class, recipes);
        final SmithingContainer table = new SmithingContainer(user, (byte) 3, null, null);
        when(recipes.getRecipeData(any(Container.class), eq("smithing_table")))
                .thenReturn(new CraftingDataStorage(RecipeType.SMITHING_TRIM, 7, trim, true));
        try (MockedStatic<PacketFactory> ignored = mockStatic(PacketFactory.class)) {
            table.setItem(SmithingContainer.TEMPLATE_SLOT, new BedrockItem(TEMPLATE));
            table.setItem(SmithingContainer.INPUT_SLOT, new BedrockItem(CHESTPLATE));
            assertTrue(table.getItem(SmithingContainer.RESULT_SLOT).isEmpty());
            table.setItem(SmithingContainer.MATERIAL_SLOT, new BedrockItem(GOLD));
            final BedrockItem result = table.getItem(SmithingContainer.RESULT_SLOT);
            assertEquals(CHESTPLATE, result.identifier());
            final CompoundTag trimTag = result.tag().getCompoundTag("Trim");
            assertEquals("gold", trimTag.getString("Material"));
            assertEquals("coast", trimTag.getString("Pattern"));
            table.setItem(SmithingContainer.INPUT_SLOT, result.copy());
            assertTrue(table.getItem(SmithingContainer.RESULT_SLOT).isEmpty());

            final var other = result.copy();
            other.tag().getCompoundTag("Trim").putString("Material", "emerald");
            table.setItem(SmithingContainer.INPUT_SLOT, other);
            assertEquals("gold", table.getItem(SmithingContainer.RESULT_SLOT).tag().getCompoundTag("Trim").getString("Material"));
            assertEquals("emerald", other.tag().getCompoundTag("Trim").getString("Material"));
            table.setItem(SmithingContainer.MATERIAL_SLOT, BedrockItem.empty());
            assertTrue(table.getItem(SmithingContainer.RESULT_SLOT).isEmpty());
            table.setItem(SmithingContainer.MATERIAL_SLOT, new BedrockItem(GOLD));

            final InventoryTracker inventory = mock(InventoryTracker.class);
            stores.put(InventoryTracker.class, inventory);
            when(inventory.getCurrentContainer()).thenReturn(table);
            final var protocol = mock(BedrockProtocol.class);
            final var handler = ArgumentCaptor.forClass(PacketHandler.class);
            TrimDataPackets.register(protocol);
            verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.TRIM_DATA), isNull(), handler.capture());
            final var bytes = Unpooled.buffer();
            try {
                bytes.writeByte(0).writeByte(1);
                handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.TRIM_DATA, bytes, user));
                assertEquals(CHESTPLATE, table.getItem(SmithingContainer.RESULT_SLOT).identifier());
                bytes.writeShort(0);
                handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.TRIM_DATA, bytes, user));
                assertTrue(table.getItem(SmithingContainer.RESULT_SLOT).isEmpty());
                assertEquals(GOLD, table.getItem(SmithingContainer.MATERIAL_SLOT).identifier());
            } finally {
                bytes.release();
            }
        }
    }

}
