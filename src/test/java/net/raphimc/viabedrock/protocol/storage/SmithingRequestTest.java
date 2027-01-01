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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.block.SmithingContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.SmithingRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class SmithingRequestTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final SmithingContainer menu = new SmithingContainer(this.user, (byte) 6, null, null);
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void open() {
        this.packets = mockStatic(PacketFactory.class);
        final var items = mock(ItemRewriter.class);
        final var recipes = mock(CraftingDataTracker.class);
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        when(this.user.get(CraftingDataTracker.class)).thenReturn(recipes);
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        final var ids = List.of("", "minecraft:netherite_upgrade_smithing_template", "minecraft:diamond_sword",
                "minecraft:netherite_ingot", "minecraft:netherite_sword");
        when(items.matchesRecipeItem(anyString(), anyInt(), any())).thenAnswer(call ->
                ids.get(call.getArgument(2, BedrockItem.class).identifier()).equals(call.getArgument(0)));
        when(items.maxStackSize(any(BedrockItem.class))).thenAnswer(call -> switch (call.getArgument(0, BedrockItem.class).identifier()) {
            case 2, 4 -> 1;
            default -> 64;
        });
        final var upgrade = new SmithingRecipe("upgrade", UUID.randomUUID(), "smithing_table", 0,
                new ItemDescriptor.ItemNameDescriptor(ids.get(1), -1), new ItemDescriptor.ItemNameDescriptor(ids.get(2), -1),
                new ItemDescriptor.ItemNameDescriptor(ids.get(3), -1), new BedrockItem(4));
        final var data = mock(CraftingDataStorage.class);
        when(data.type()).thenReturn(RecipeType.SMITHING_TRANSFORM);
        when(data.recipe()).thenReturn(upgrade);
        when(data.networkId()).thenReturn(4491);
        when(recipes.getCraftingDataList()).thenReturn(List.of(data));
        when(recipes.getRecipeData(this.menu, "smithing_table")).thenReturn(data);
        this.inventory.setCurrentContainer(this.menu);
    }

    @AfterEach
    void close() {
        this.packets.close();
    }

    @Test
    void shiftClickingTheBaseBeforeTheTemplatePlacesItInTheEquipmentSlot() {
        final var player = this.inventory.getInventoryContainer();
        final var sword = stack(2, 1, 21);
        player.setItem(9, sword);
        assertTrue(this.menu.handleClick(0, (short) 4, (byte) 0, ContainerInput.QUICK_MOVE));

        final var request = this.requests.getRequest(-3).requestInfo();
        final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, request.actions().getFirst());
        assertEquals(ContainerEnumName.InventoryContainer, place.source().container().name());
        assertEquals(9, place.source().slot());
        assertEquals(this.menu.requestSlotInfo(SmithingContainer.INPUT_SLOT, 0), place.destination());
        assertTrue(this.menu.getItem(SmithingContainer.TEMPLATE_SLOT).isEmpty());
        assertEquals(2, this.menu.getItem(SmithingContainer.INPUT_SLOT).identifier());
        assertTrue(player.getItem(9).isEmpty());
    }

    @Test
    void upgradingKeepsTheBaseDataAndConsumesOneOfEachIngredient() {
        this.prepareSword();
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        final var request = this.requests.getRequest(-3).requestInfo();
        final var actions = request.actions();
        assertEquals(new ItemStackRequestAction.CraftRecipeAction(4491, 1), actions.getFirst());
        final var output = assertInstanceOf(ItemStackRequestAction.CraftResultsDeprecatedAction.class, actions.get(1)).resultItems().getFirst();
        assertEquals(4, output.identifier());
        assertEquals(841, output.tag().getInt("Damage"));
        assertEquals("North", output.tag().getCompoundTag("display").getString("Name"));
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(53, 20)), actions.get(2));
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(51, 21)), actions.get(3));
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(52, 22)), actions.get(4));
        final var player = this.inventory.getInventoryContainer();
        final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, actions.getLast());
        assertEquals(player.requestSlotInfo(0, 0), place.destination());
        assertEquals(output, player.getItem(0));
        assertEquals(1, this.menu.getItem(SmithingContainer.TEMPLATE_SLOT).amount());
        assertEquals(1, this.menu.getItem(SmithingContainer.MATERIAL_SLOT).amount());
        assertTrue(this.menu.getItem(SmithingContainer.INPUT_SLOT).isEmpty());
        assertTrue(this.menu.getItem(SmithingContainer.RESULT_SLOT).isEmpty());
    }

    @Test
    void aBlockedHotbarDestinationLeavesThePreviewAndAllInputsIntact() {
        this.prepareSword();
        final var player = this.inventory.getInventoryContainer();
        player.setItem(4, stack(3, 1, 48));
        assertFalse(this.menu.handleClick(0, (short) 3, (byte) 4, ContainerInput.SWAP));
        assertFalse(this.menu.canTakeItem(SmithingContainer.RESULT_SLOT, 1));
        assertFalse(this.requests.hasPending());
        assertEquals(2, this.menu.getItem(SmithingContainer.TEMPLATE_SLOT).amount());
        assertEquals(4, this.menu.getItem(SmithingContainer.RESULT_SLOT).identifier());
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 1, ContainerInput.PICKUP));
        final var action = this.requests.getRequest(-3).requestInfo().actions().getLast();
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, action);
        assertEquals(this.inventory.getHudContainer().requestSlotInfo(0, 0), take.destination());
        assertEquals(4, this.inventory.getHudContainer().getItem(0).identifier());
    }

    private void prepareSword() {
        final var sword = stack(2, 1, 21);
        final var tag = new CompoundTag();
        tag.putInt("Damage", 841);
        final var display = new CompoundTag();
        display.putString("Name", "North");
        tag.put("display", display);
        sword.setTag(tag);
        this.menu.setItem(SmithingContainer.TEMPLATE_SLOT, stack(1, 2, 20));
        this.menu.setItem(SmithingContainer.INPUT_SLOT, sword);
        this.menu.setItem(SmithingContainer.MATERIAL_SLOT, stack(3, 2, 22));
    }

    private static BedrockItem stack(final int id, final int amount, final int netId) {
        final var item = new BedrockItem(id);
        item.setAmount(amount);
        item.setNetId(netId);
        return item;
    }

}
