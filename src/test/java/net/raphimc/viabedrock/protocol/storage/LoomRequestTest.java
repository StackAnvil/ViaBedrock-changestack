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
import net.raphimc.viabedrock.api.model.container.block.LoomContainer;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class LoomRequestTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final LoomContainer menu = new LoomContainer(this.user, (byte) 6, null, null);
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void open() {
        this.packets = mockStatic(PacketFactory.class);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        final var ids = List.of("", "minecraft:banner", "minecraft:red_dye", "minecraft:flower_banner_pattern", "minecraft:stone", "minecraft:lime_dye", "minecraft:creeper_banner_pattern");
        when(items.itemIdentifier(any())).thenAnswer(call -> {
            final int id = call.getArgument(0, BedrockItem.class).identifier();
            return id > 0 && id < ids.size() ? ids.get(id) : null;
        });
        when(items.maxStackSize(any(BedrockItem.class))).thenAnswer(call -> call.getArgument(0, BedrockItem.class).identifier() == 1 ? 16 : 64);
        when(items.canMerge(any(), any())).thenAnswer(call -> !call.getArgument(0, BedrockItem.class).isDifferent(call.getArgument(1)));
        this.inventory.setCurrentContainer(this.menu);
    }

    @AfterEach
    void close() {
        this.packets.close();
    }

    @Test
    void closingLoomChainsSplitBannerReturnsAndDyeInOneBatch() {
        this.menu.setItem(9, stack(1, 13, 1));
        this.menu.setItem(10, stack(2, 13, 2));
        final var player = this.inventory.getInventoryContainer();
        player.setItem(12, stack(1, 8, 4));
        player.setItem(15, stack(1, 9, 7));
        player.setItem(13, stack(2, 8, 5));
        this.menu.beginClose();

        final var first = this.requests.getRequest(-3).requestInfo();
        final var second = this.requests.getRequest(-5).requestInfo();
        final var dye = this.requests.getRequest(-7).requestInfo();
        this.packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{first, second, dye}));
        assertEquals(List.of(new ItemStackRequestAction.PlaceAction(8, this.menu.requestSlotInfo(9, 1),
                player.requestSlotInfo(12, 4))), first.actions());
        assertEquals(List.of(new ItemStackRequestAction.PlaceAction(5, this.menu.requestSlotInfo(9, -3),
                player.requestSlotInfo(15, 7))), second.actions());
        assertEquals(List.of(new ItemStackRequestAction.PlaceAction(13, this.menu.requestSlotInfo(10, 2),
                player.requestSlotInfo(13, 5))), dye.actions());
        assertEquals(16, player.getItem(12).amount());
        assertEquals(14, player.getItem(15).amount());
        assertEquals(21, player.getItem(13).amount());
        assertTrue(this.menu.getItem(9).isEmpty());
        assertTrue(this.menu.getItem(10).isEmpty());
        assertNull(this.inventory.getPendingCloseContainer());
    }

    @Test
    void switchingTemplatesReturnsTheOldOneBeforePlacingTheNewOneInTheSameBatch() {
        this.prepare(1, 1);
        final var player = this.inventory.getInventoryContainer();
        this.requests.setPredictingClick(true);
        player.setItem(0, stack(4, 1, 20));
        this.requests.setPredictingClick(false);
        player.setItem(14, stack(6, 1, 24));
        assertTrue(this.menu.handleButtonClick(ContainerUi.Kind.MAX_OPTIONS + 9));
        final var returned = this.requests.getRequest(-3).requestInfo();
        final var placed = this.requests.getRequest(-5).requestInfo();
        assertEquals(List.of(new ItemStackRequestAction.PlaceAction(1, this.menu.requestSlotInfo(11, 23),
                player.requestSlotInfo(1, 0))), returned.actions());
        assertEquals(List.of(new ItemStackRequestAction.PlaceAction(1, player.requestSlotInfo(14, 24),
                this.menu.requestSlotInfo(11, -3))), placed.actions());
        this.packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{returned, placed}));
        assertEquals(3, player.getItem(1).identifier());
        assertTrue(player.getItem(14).isEmpty());
        assertEquals(6, this.menu.getItem(11).identifier());
    }

    @Test
    void fullInventoryAndStaleTemplateSourcesLeaveTheLoomUntouched() {
        this.prepare(1, 1);
        final var player = this.inventory.getInventoryContainer();
        this.requests.setPredictingClick(true);
        for (int slot = 0; slot < player.size(); slot++) {
            player.setItem(slot, stack(4, 1, 50 + slot));
        }
        this.requests.setPredictingClick(false);
        player.setItem(14, stack(6, 1, 24));
        assertFalse(this.menu.handleButtonClick(ContainerUi.Kind.MAX_OPTIONS + 9));
        player.setItem(1, BedrockItem.empty());
        assertFalse(this.menu.handleButtonClick(ContainerUi.Kind.MAX_OPTIONS + 10));
        assertEquals(3, this.menu.getItem(11).identifier());
        assertEquals(6, player.getItem(14).identifier());
        assertFalse(this.requests.hasPending());
    }

    @Test
    void shiftingAnotherDyeMovesItToTheHotbarWithoutReplacingTheActiveColor() {
        this.prepare(6, 2);
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(5, 4, 33));
        assertTrue(this.menu.handleClick(0, (short) 4, (byte) 0, ContainerInput.QUICK_MOVE));
        assertTrue(player.getItem(9).isEmpty());
        assertEquals(5, player.getItem(0).identifier());
        assertEquals(4, player.getItem(0).amount());
        assertEquals(2, this.menu.getItem(10).identifier());
        assertEquals(2, this.menu.getItem(10).amount());
    }

    @Test
    void shiftClickFillsMatchingStacksBeforeEmptySlots() {
        this.prepare(8, 8);
        final var player = this.inventory.getInventoryContainer();
        final var previous = this.menu.getItem(50).copy();
        previous.setAmount(13);
        previous.setNetId(41);
        player.setItem(5, previous);
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        final var actions = this.requests.getRequest(-3).requestInfo().actions();
        assertEquals(new ItemStackRequestAction.CraftLoomAction("flo", 8), actions.getFirst());
        final var merge = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, actions.get(4));
        assertEquals(3, merge.count());
        assertEquals(player.requestSlotInfo(5, 41), merge.destination());
        final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, actions.get(5));
        assertEquals(5, place.count());
        assertEquals(player.requestSlotInfo(0, 0), place.destination());
        assertEquals(merge.source(), place.source());
        assertEquals(16, player.getItem(5).amount());
        assertEquals(5, player.getItem(0).amount());
    }

    @Test
    void shiftClickStopsWhenTheDyeRunsOut() {
        this.prepare(5, 3);
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        final var request = this.requests.getRequest(-3).requestInfo();
        final var actions = request.actions();
        assertEquals(5, actions.size());
        assertEquals(new ItemStackRequestAction.CraftLoomAction("flo", 3), actions.getFirst());
        final var results = assertInstanceOf(ItemStackRequestAction.CraftResultsDeprecatedAction.class, actions.get(1));
        assertEquals(1, results.timesCrafted());
        final var output = results.resultItems().getFirst();
        assertEquals(3, output.amount());
        assertFalse(output.tag().contains("Type"));
        assertEquals("flo", output.tag().getListTag("Patterns", CompoundTag.class).get(0).getString("Pattern"));
        assertEquals(new ItemStackRequestAction.ConsumeAction(3, this.menu.requestSlotInfo(9, 21)), actions.get(2));
        assertEquals(new ItemStackRequestAction.ConsumeAction(3, this.menu.requestSlotInfo(10, 22)), actions.get(3));
        final var player = this.inventory.getInventoryContainer();
        final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, actions.getLast());
        assertEquals(3, place.count());
        assertEquals(request.requestId(), place.source().stackNetworkId());
        assertEquals(player.requestSlotInfo(0, 0), place.destination());
        assertEquals(3, player.getItem(0).amount());
        assertEquals(2, this.menu.getItem(9).amount());
        assertTrue(this.menu.getItem(10).isEmpty());
        assertEquals(23, this.menu.getItem(11).netId());
        assertTrue(this.menu.getItem(50).isEmpty());
    }

    @Test
    void rightClickStacksBannersOnTheCursorAndKeepsThePreview() {
        this.prepare(3, 3);
        final var cursor = this.inventory.getHudContainer();
        final var banner = this.menu.getItem(50).copy();
        banner.setNetId(18);
        cursor.setItem(0, banner);
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 1, ContainerInput.PICKUP));
        final var actions = this.requests.getRequest(-3).requestInfo().actions();
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, actions.getLast());
        assertEquals(cursor.requestSlotInfo(0, 18), take.destination());
        assertEquals(2, cursor.getItem(0).amount());
        assertEquals(2, this.menu.getItem(10).amount());
        assertEquals(1, this.menu.getItem(50).amount());
    }

    @Test
    void numberKeyOnlyTakesBannersThatFitTheChosenSlot() {
        this.prepare(3, 3);
        final var player = this.inventory.getInventoryContainer();
        player.setItem(3, stack(4, 1, 24));
        assertFalse(this.menu.handleClick(0, (short) 3, (byte) 3, ContainerInput.SWAP));
        assertFalse(this.requests.hasPending());
        assertEquals(3, this.menu.getItem(9).amount());
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 4, ContainerInput.SWAP));
        final var actions = this.requests.getRequest(-3).requestInfo().actions();
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, actions.getLast());
        assertEquals(player.takeSlotInfo(4, 0), take.destination());
        assertEquals(1, player.getItem(4).amount());
        assertEquals(2, this.menu.getItem(9).amount());
    }

    @Test
    void wrongSlotTransfersAndStaleCraftsLeaveTheInputsAlone() {
        this.prepare(2, 2);
        assertFalse(this.menu.canPlaceItem(10, stack(1, 1, 31), 1));
        assertFalse(this.menu.canPlaceItem(11, stack(35, 1, 32), 1));
        assertFalse(this.menu.canTakeItem(50, 1));
        this.menu.setItem(10, stack(2, 2, 0));
        assertFalse(this.menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.PICKUP));
        assertFalse(this.requests.hasPending());
        assertEquals(2, this.menu.getItem(9).amount());
    }

    private void prepare(final int banners, final int dyes) {
        this.menu.setItem(9, stack(1, banners, 21));
        this.menu.setItem(10, stack(2, dyes, 22));
        this.menu.setItem(11, stack(3, 1, 23));
    }

    private static BedrockItem stack(final int id, final int amount, final int netId) {
        final var item = new BedrockItem(id);
        item.setAmount(amount);
        item.setNetId(netId);
        return item;
    }

}
