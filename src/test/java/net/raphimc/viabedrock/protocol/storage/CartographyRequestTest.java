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
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import net.raphimc.viabedrock.api.model.container.block.CartographyContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.recipe.MultiRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class CartographyRequestTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final CartographyContainer menu = new CartographyContainer(this.user, (byte) 6, null, null);
    private final MapTracker maps = new MapTracker(this.user);
    private MockedStatic<PacketFactory> packets;
    private MockedStatic<PacketWrapper> transport;

    @BeforeEach
    void open() {
        this.packets = mockStatic(PacketFactory.class);
        this.transport = mockStatic(PacketWrapper.class);
        final var packet = mock(PacketWrapper.class);
        this.transport.when(() -> PacketWrapper.create(any(PacketType.class), eq(this.user))).thenReturn(packet);
        final var items = mock(ItemRewriter.class);
        final var recipes = mock(CraftingDataTracker.class);
        when(this.user.get(CraftingDataTracker.class)).thenReturn(recipes);
        when(this.user.get(ChannelStorage.class)).thenReturn(mock(ChannelStorage.class));
        when(this.user.get(MapTracker.class)).thenReturn(this.maps);
        when(recipes.getCraftingDataList()).thenReturn(List.of(
                recipe("442d85ed-8272-4543-a6f1-418f90ded05d", 2864),
                recipe("8b36268c-1829-483c-a0f1-993b7156a8f2", 2866),
                recipe("602234e4-cac1-4353-8bb7-b1ebff70024b", 2867),
                recipe("98c84b38-1085-46bd-b1ce-dd38c159e6cc", 2869)));
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        final var ids = List.of("", "minecraft:paper", "minecraft:empty_map", "minecraft:compass", "minecraft:filled_map", "minecraft:glass_pane");
        when(items.itemIdentifier(any())).thenAnswer(call -> {
            final int id = call.getArgument(0, BedrockItem.class).identifier();
            return id > 0 && id < ids.size() ? ids.get(id) : null;
        });
        when(items.maxStackSize(any(BedrockItem.class))).thenReturn(64);
        when(items.canMerge(any(), any())).thenAnswer(call -> !call.getArgument(0, BedrockItem.class).isDifferent(call.getArgument(1)));
        this.inventory.setCurrentContainer(this.menu);
    }

    @AfterEach
    void close() {
        this.transport.close();
        this.packets.close();
    }

    @Test
    void shiftingPaperNextToTheMapOffersAnExtension() {
        this.maps.updateData(37, (byte) 0, false, new BlockPosition(0, 0, 0), (byte) 1, List.of(37L, 72L));
        this.menu.setItem(12, map());
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(1, 3, 32));
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(3, this.menu.getItem(13).amount());
        assertTrue(player.getItem(9).isEmpty());
        assertEquals(72L, this.menu.getItem(50).tag().getLong("map_uuid"));
    }

    @Test
    void shiftingAnotherIngredientUsesTheHotbarWhenNeitherInputCanAcceptIt() {
        this.menu.setItem(12, stack(1, 3, 10));
        this.menu.setItem(13, stack(1, 4, 11));
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(3, 3, 12));
        player.setItem(4, stack(3, 2, 14));
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        assertTrue(player.getItem(9).isEmpty());
        assertEquals(5, player.getItem(4).amount());
        assertEquals(3, this.menu.getItem(12).amount());
        assertEquals(4, this.menu.getItem(13).amount());
        assertTrue(this.menu.getItem(50).isEmpty());
    }

    @Test
    void glassAboveTheMapLocksTheCorrectMapAndPreservesItsName() {
        this.maps.updateData(37, (byte) 0, false, new BlockPosition(0, 0, 0), (byte) 1, List.of());
        this.menu.setItem(12, stack(5, 2, 31));
        this.menu.setItem(13, map());
        final var output = this.menu.getItem(50);
        assertFalse(output.isEmpty());
        assertEquals(6, output.data());
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        final var request = this.requests.getRequest(-3).requestInfo();
        assertEquals(List.of("West"), request.toFilter());
        assertEquals(new ItemStackRequestAction.CraftRecipeOptionalAction(2867, 0), request.actions().getFirst());
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(12, 31)), request.actions().get(1));
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(13, 30)), request.actions().get(2));
        assertEquals(1, this.menu.getItem(12).amount());
        assertTrue(this.menu.getItem(13).isEmpty());
    }

    @Test
    void numberKeyMovesBothCopiesTogetherAndRejectionRestoresBothIngredients() {
        this.menu.setItem(12, map());
        this.menu.setItem(13, stack(2, 3, 31));
        final var player = this.inventory.getInventoryContainer();
        player.setItem(2, stack(1, 1, 45));
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 1, ContainerInput.PICKUP));
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 2, ContainerInput.SWAP));
        assertFalse(this.requests.hasPending());
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 4, ContainerInput.SWAP));
        final var pending = this.requests.getRequest(-3);
        pending.capturePrediction(this.inventory);
        final var request = pending.requestInfo();
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, request.actions().getLast());
        assertEquals(2, take.count());
        assertEquals(player.takeSlotInfo(4, 0), take.destination());
        assertEquals(2, player.getItem(4).amount());
        assertEquals(2, this.menu.getItem(13).amount());
        this.requests.removeRequest(-3);
        this.requests.restoreRejectedRequest(pending);
        assertTrue(player.getItem(4).isEmpty());
        assertEquals(37L, this.menu.getItem(12).tag().getLong("map_uuid"));
        assertEquals(3, this.menu.getItem(13).amount());
    }

    @Test
    void locatorCreationKeepsTheNameAndLeavesTheLoreOnTheRemainingMap() {
        final var plain = stack(2, 2, 30);
        final var display = new CompoundTag();
        display.putString("Name", "West");
        display.put("Lore", new ListTag<>(List.of(new StringTag("Marked"))));
        final var tag = new CompoundTag();
        tag.put("display", display);
        plain.setTag(tag);
        this.menu.setItem(12, plain);
        this.menu.setItem(13, stack(3, 1, 31));
        final var preview = this.menu.getItem(50).tag().getCompoundTag("display");
        assertEquals("West", preview.getString("Name"));
        assertNull(preview.get("Lore"));
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 5, ContainerInput.SWAP));
        assertEquals(2, this.inventory.getInventoryContainer().getItem(5).data());
        final var remaining = this.menu.getItem(50).tag().getCompoundTag("display");
        assertEquals("Marked", remaining.getListTag("Lore", StringTag.class).get(0).getValue());
    }

    @Test
    void removingTheNamedMapDoesNotRenameTheNextLocatorMap() {
        this.menu.setItem(12, map());
        this.menu.setItem(12, BedrockItem.empty());
        this.menu.setItem(12, stack(3, 3, 31));
        this.menu.setItem(13, stack(2, 1, 32));
        assertEquals(2, this.menu.getItem(50).data());
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        assertEquals(List.of(""), this.requests.getRequest(-3).requestInfo().toFilter());
    }

    @Test
    void renamingTheLowerMapConsumesOnlyThatSlot() {
        this.menu.setItem(13, map());
        this.menu.setRenameText("Harbor");
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        final var request = this.requests.getRequest(-3).requestInfo();
        assertEquals(3, request.actions().size());
        assertEquals(new ItemStackRequestAction.ConsumeAction(1, this.menu.requestSlotInfo(13, 30)), request.actions().get(1));
        assertEquals(List.of("Harbor"), request.toFilter());
        final var result = this.inventory.getHudContainer().getItem(0);
        assertEquals("Harbor", result.tag().getCompoundTag("display").getString("Name"));
    }

    @Test
    void shiftClickMergesBothMapCopiesOnlyWhereTheyFit() {
        this.menu.setItem(12, map());
        this.menu.setItem(13, stack(2, 2, 31));
        final var player = this.inventory.getInventoryContainer();
        final var almostFull = map();
        almostFull.setAmount(63);
        almostFull.setNetId(41);
        player.setItem(2, almostFull);
        final var anonymous = map();
        anonymous.setNetId(null);
        player.setItem(3, anonymous);
        final var target = map();
        target.setNetId(42);
        player.setItem(4, target);
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        final var request = this.requests.getRequest(-3).requestInfo();
        final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, request.actions().getLast());
        assertEquals(player.requestSlotInfo(4, 42), place.destination());
        assertEquals(2, place.count());
        assertEquals(3, player.getItem(4).amount());
        assertEquals(63, player.getItem(2).amount());
        assertTrue(player.getItem(0).isEmpty());
    }

    private static CraftingDataStorage recipe(final String uuid, final int id) {
        return new CraftingDataStorage(RecipeType.MULTI, id, new MultiRecipe(UUID.fromString(uuid)), false);
    }

    private static BedrockItem map() {
        final var map = stack(4, 1, 30);
        final var tag = new CompoundTag();
        tag.putLong("map_uuid", 37L);
        final var display = new CompoundTag();
        display.putString("Name", "West");
        tag.put("display", display);
        map.setTag(tag);
        return map;
    }

    private static BedrockItem stack(final int id, final int amount, final int netId) {
        final var item = new BedrockItem(id);
        item.setAmount(amount);
        item.setNetId(netId);
        return item;
    }

}
