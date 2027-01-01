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
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.block.GrindstoneContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemStackNetResult;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseContainerInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseSlotInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class GrindstoneRequestTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final GrindstoneContainer menu = new GrindstoneContainer(this.user, (byte) 6, null, null);
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void open() {
        this.packets = mockStatic(PacketFactory.class);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        when(this.user.get(CraftingDataTracker.class)).thenReturn(mock(CraftingDataTracker.class));
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        final var ids = Map.of(1, "minecraft:diamond_boots", 2, "minecraft:enchanted_book", 3, "minecraft:book", 4, "minecraft:iron_pickaxe");
        when(items.itemIdentifier(any(BedrockItem.class))).thenAnswer(call -> ids.get(call.getArgument(0, BedrockItem.class).identifier()));
        when(items.getItems()).thenReturn(Map.of("minecraft:book", 3));
        when(items.maxStackSize(any(BedrockItem.class))).thenAnswer(call -> call.getArgument(0, BedrockItem.class).identifier() == 3 ? 64 : 1);
        this.inventory.setCurrentContainer(this.menu);
    }

    @AfterEach
    void close() {
        this.packets.close();
    }

    @Test
    void legacyRepairBalancesBothInputsAndRequestsExperienceOnlyOnce() {
        when(this.user.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        final var first = item(1, 4, 250, Enchant_Type.Protection, Enchant_Type.CurseOfVanishing);
        final var second = item(1, 5, 252, Enchant_Type.Unbreaking, Enchant_Type.CurseOfBinding);
        first.setNetId(null);
        second.setNetId(null);
        this.inventory.getHudContainer().setItem(0, first);
        assertTrue(this.menu.handleClick(0, (short) 0, (byte) 0, ContainerInput.PICKUP));
        final var transaction = ArgumentCaptor.forClass(BedrockInventoryTransaction.class);
        this.packets.verify(() -> PacketFactory.sendBedrockInventoryTransaction(eq(this.user), transaction.capture()));
        assertEquals(List.of(0, 16), transaction.getValue().actions().stream().map(a -> a.slot()).toList());
        assertTrue(transaction.getValue().actions().stream().allMatch(a -> a.source().containerId() == 124));
        this.packets.clearInvocations();
        this.menu.setItem(17, second);
        assertTrue(this.menu.handleClick(1, (short) 2, (byte) 0, ContainerInput.PICKUP));
        assertFalse(this.menu.handleClick(2, (short) 2, (byte) 0, ContainerInput.PICKUP));
        this.packets.verify(() -> PacketFactory.sendBedrockExperienceOrb(eq(this.user), intThat(x -> x >= 3 && x <= 5)));
        this.packets.verify(() -> PacketFactory.sendBedrockInventoryTransaction(eq(this.user), transaction.capture()));
        final var actions = transaction.getValue().actions();
        assertEquals(List.of(124, 124, 124, -12, -11, -10), actions.stream().map(a -> a.source().containerId()).toList());
        assertEquals(List.of(16, 17, 0, 0, 0, 0), actions.stream().map(a -> a.slot()).toList());
        assertEquals(actions.get(0).fromItem(), actions.get(5).toItem());
        assertEquals(actions.get(1).fromItem(), actions.get(4).toItem());
        assertEquals(actions.get(2).toItem(), actions.get(3).fromItem());
        assertEquals(52, this.inventory.getHudContainer().getItem(0).tag().getInt("Damage"));
        assertFalse(this.requests.hasPending());
    }

    @Test
    void legacyRepairOfCursedItemsReturnsNoExperience() {
        when(this.user.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        this.menu.setItem(16, item(1, 4, 250, Enchant_Type.CurseOfVanishing));
        this.menu.setItem(17, item(1, 5, 252, Enchant_Type.CurseOfBinding));
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        this.packets.verify(() -> PacketFactory.sendBedrockExperienceOrb(any(), anyInt()), never());
        assertEquals(1, this.inventory.getHudContainer().getItem(0).enchantmentLevel(Enchant_Type.CurseOfBinding));
    }

    @Test
    void repairPreservesTheFirstNameAndBothCursesAcrossServerConfirmation() {
        final var first = item(1, 4, 250, Enchant_Type.Protection, Enchant_Type.CurseOfVanishing);
        final var second = item(1, 5, 252, Enchant_Type.CurseOfBinding);
        second.tag().getCompoundTag("display").putString("Name", "Right");
        this.menu.setItem(16, first);
        this.menu.setItem(17, second);
        final var result = this.menu.getItem(50);
        assertEquals("Left", result.tag().getCompoundTag("display").getString("Name"));
        assertEquals(52, result.tag().getInt("Damage"));
        assertEquals(3, result.tag().getInt("RepairCost"));
        assertEquals(0, result.enchantmentLevel(Enchant_Type.Protection));
        assertEquals(1, first.enchantmentLevel(Enchant_Type.Protection));
        assertEquals(250, first.tag().getInt("Damage"));
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));

        final var pending = this.requests.getRequest(-3);
        pending.capturePrediction(this.inventory);
        final var actions = pending.requestInfo().actions();
        assertEquals(new ItemStackRequestAction.CraftRepairAndDisenchantAction(4, 1, 3), actions.getFirst());
        final var crafted = assertInstanceOf(ItemStackRequestAction.CraftResultsDeprecatedAction.class, actions.get(1));
        assertEquals(List.of(result), crafted.resultItems());
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(16, 4)), actions.get(2));
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(17, 5)), actions.get(3));
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, actions.getLast());
        assertEquals(ContainerEnumName.CreatedOutputContainer, take.source().container().name());
        assertEquals(-3, take.source().stackNetworkId());
        this.requests.applySuccessfulResponse(new ItemStackResponseInfo(ItemStackNetResult.Success, -3, List.of(
                ack(ContainerEnumName.GrindstoneInputContainer, 16, 0, 0),
                ack(ContainerEnumName.GrindstoneAdditionalContainer, 17, 0, 0),
                ack(ContainerEnumName.CursorContainer, 0, 1, 41))), pending);
        this.packets.verify(() -> PacketFactory.sendBedrockExperienceOrb(any(), anyInt()), never());
        final var held = this.inventory.getHudContainer().getItem(0);
        assertEquals(41, held.netId());
        assertEquals(52, held.tag().getInt("Damage"));
        assertEquals("Left", held.tag().getCompoundTag("display").getString("Name"));
        assertEquals(1, held.enchantmentLevel(Enchant_Type.CurseOfVanishing));
        assertEquals(1, held.enchantmentLevel(Enchant_Type.CurseOfBinding));
        assertTrue(this.menu.getItem(16).isEmpty());
        assertTrue(this.menu.getItem(17).isEmpty());
        assertTrue(this.menu.getItem(50).isEmpty());
    }

    @Test
    void aRejectedRepairRestoresBothInputsAndRemovesThePredictedOutput() {
        // BDS 1.26.71.1 rejects this preview even though the 1.26.70.3 client offers it.
        final var first = item(4, 6, 0);
        final var second = item(4, 7, 0);
        first.setTag(null);
        second.setTag(null);
        this.menu.setItem(16, first);
        this.menu.setItem(17, second);
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        final var pending = this.requests.getRequest(-3);
        pending.capturePrediction(this.inventory);
        this.requests.removeRequest(-3);
        this.requests.restoreRejectedRequest(pending);
        assertTrue(this.inventory.getHudContainer().getItem(0).isEmpty());
        assertEquals(first, this.menu.getItem(16));
        assertEquals(second, this.menu.getItem(17));
        assertEquals(4, this.menu.getItem(50).identifier());
    }

    @Test
    void aLowerSlotBookLosesItsNameAndMergesWithBooksOnShiftClick() {
        final var player = this.inventory.getInventoryContainer();
        final var books = new BedrockItem(3);
        books.setNetId(8);
        books.setAmount(17);
        player.setItem(11, books);
        this.menu.setItem(17, item(2, 14, 0, Enchant_Type.Mending));
        assertNull(this.menu.getItem(50).tag());
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(18, player.getItem(11).amount());
        assertTrue(this.inventory.getHudContainer().getItem(0).isEmpty());
        final var actions = this.requests.getRequest(-3).requestInfo().actions();
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(17, 14)), actions.get(2));
        final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, actions.getLast());
        assertEquals(player.requestSlotInfo(11, 8), place.destination());
    }

    @Test
    void booksWithCursesKeepTheirIdentityButCursesAloneCannotBeRemoved() {
        this.menu.setItem(16, item(2, 3, 0, Enchant_Type.CurseOfVanishing, Enchant_Type.Mending));
        final var book = this.menu.getItem(50);
        assertEquals(2, book.identifier());
        assertEquals(1, book.enchantmentLevel(Enchant_Type.CurseOfVanishing));
        assertEquals(0, book.enchantmentLevel(Enchant_Type.Mending));
        this.menu.setItem(16, item(2, 4, 0, Enchant_Type.CurseOfVanishing));
        assertTrue(this.menu.getItem(50).isEmpty());
        this.menu.setItem(17, item(2, 5, 0, Enchant_Type.Mending));
        assertTrue(this.menu.getItem(50).isEmpty());
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        assertFalse(this.requests.hasPending());
    }

    @Test
    void selectingTheActiveHotbarSlotPredictsTheOutputWithoutAnEarlyEquipmentChange() {
        this.menu.setItem(16, item(4, 6, 70, Enchant_Type.Mending));
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.SWAP));
        final var transfer = this.requests.getRequest(-3).requestInfo().actions().getLast();
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, transfer);
        assertEquals(this.inventory.getInventoryContainer().takeSlotInfo(0, 0), take.destination());
        final var held = this.inventory.getInventoryContainer().getItem(0);
        assertEquals(70, held.tag().getInt("Damage"));
        assertEquals(0, held.enchantmentLevel(Enchant_Type.Mending));
        assertFalse(this.requests.isPredictingClick());
    }

    @Test
    void aFullInventoryCannotConsumeTheResultOrEitherInput() {
        final var player = this.inventory.getInventoryContainer();
        this.requests.setPredictingClick(true);
        for (int slot = 0; slot < player.size(); slot++) {
            player.setItem(slot, item(4, slot + 15, 20));
        }
        this.requests.setPredictingClick(false);
        final var pickaxe = item(4, 7, 50, Enchant_Type.Mending);
        this.menu.setItem(16, pickaxe);
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(pickaxe, this.menu.getItem(16));
        assertFalse(this.requests.hasPending());
    }

    @Test
    void differentOrUnidentifiedInputsCannotBeCombined() {
        final var input = item(1, 3, 42, Enchant_Type.Protection);
        this.menu.setItem(16, input);
        assertFalse(this.menu.canTakeItem(50, 1));
        assertFalse(this.menu.canPlaceItem(50, input, 1));
        this.menu.setItem(17, item(4, 7, 25));
        assertTrue(this.menu.getItem(50).isEmpty());
        final var other = item(1, 8, 320);
        other.setNetId(null);
        this.menu.setItem(17, other);
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        assertFalse(this.requests.hasPending());
    }

    private static BedrockItem item(final int id, final int stackId, final int damage, final Enchant_Type... types) {
        final var result = new BedrockItem(id);
        result.setNetId(stackId);
        final var tag = new CompoundTag();
        if (damage > 0) {
            tag.putInt("Damage", damage);
        }
        final var display = new CompoundTag();
        display.putString("Name", "Left");
        tag.put("display", display);
        final var list = new ListTag<>(CompoundTag.class);
        for (final var type : types) {
            final var value = new CompoundTag();
            value.putShort("id", (short) type.getValue());
            value.putShort("lvl", (short) 1);
            list.add(value);
        }
        if (!list.isEmpty()) {
            tag.put("ench", list);
        }
        result.setTag(tag);
        return result;
    }

    private static ItemStackResponseContainerInfo ack(final ContainerEnumName name, final int slot, final int count, final int networkId) {
        return new ItemStackResponseContainerInfo(new FullContainerName(name, null),
                List.of(new ItemStackResponseSlotInfo((byte) slot, (byte) slot, (byte) count, networkId, count == 0 ? "" : "Left", null, count == 0 ? 0 : 52)));
    }

}
