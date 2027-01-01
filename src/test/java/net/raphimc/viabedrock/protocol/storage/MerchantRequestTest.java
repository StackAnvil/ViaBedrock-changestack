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

import com.viaversion.viaversion.api.connection.UserConnection;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.container.entity.MerchantContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.TradeOffer;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.InventoryTypes;
import net.raphimc.viabedrock.protocol.types.inventory.ItemStackRequestResultType;
import net.raphimc.viabedrock.protocol.types.inventory.ItemStackRequestType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class MerchantRequestTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final MerchantContainer menu = new MerchantContainer(this.user, (byte) 2, null, -42, true, true, 0,
            List.of(new TradeOffer(0, 4925, 0, new TradeOffer.Ingredient(new BedrockItem(1), false, 1),
                    null, new BedrockItem(2, (short) 0, (byte) 2), 0, 12, 1)));
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void open() {
        this.packets = mockStatic(PacketFactory.class);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        when(items.maxStackSize(any(BedrockItem.class))).thenReturn(64);
        when(items.canMerge(any(), any())).thenAnswer(call -> !call.getArgument(0, BedrockItem.class).isDifferent(call.getArgument(1)));
        this.inventory.setCurrentContainer(this.menu);
        this.menu.setItem(4, stack(1, 13, 30));
    }

    @AfterEach
    void close() {
        this.packets.close();
    }

    @Test
    void numberKeyTakesOneTradeAndRejectionRestoresBothStacks() {
        final var player = this.inventory.getInventoryContainer();
        player.setItem(3, stack(3, 1, 41));
        player.setItem(4, stack(2, 63, 42));
        player.setItem(5, stack(2, 62, 43));
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 3, ContainerInput.SWAP));
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 4, ContainerInput.SWAP));
        assertFalse(this.requests.hasPending());
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 5, ContainerInput.SWAP));
        final var pending = this.requests.getRequest(-3);
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, pending.requestInfo().actions().getLast());
        assertEquals(2, take.count());
        assertEquals(player.takeSlotInfo(5, 43), take.destination());
        assertEquals(64, player.getItem(5).amount());
        assertEquals(12, this.menu.getItem(4).amount());
        pending.capturePrediction(this.inventory);
        this.requests.removeRequest(-3);
        this.requests.restoreRejectedRequest(pending);
        assertEquals(62, player.getItem(5).amount());
        assertEquals(13, this.menu.getItem(4).amount());
        assertEquals(0, this.menu.selectedOffer().uses());
    }

    @Test
    void droppingTheOutputTradesOnceWithoutPuttingItemsOnTheCursor() {
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.THROW));
        final var request = this.requests.getRequest(-3).requestInfo();
        final var drop = assertInstanceOf(ItemStackRequestAction.DropAction.class, request.actions().getLast());
        assertEquals(2, drop.count());
        assertEquals(12, this.menu.getItem(4).amount());
        assertTrue(this.inventory.getHudContainer().getItem(0).isEmpty());
        assertTrue(this.menu.handleResponse(-3, true));
        assertEquals(1, this.menu.selectedOffer().uses());
    }

    @Test
    void unconfirmedPaymentCannotBeSpent() {
        this.menu.setItem(4, stack(1, 13, 0));
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        assertFalse(this.requests.hasPending());
        assertEquals(13, this.menu.getItem(4).amount());
        assertTrue(this.inventory.getHudContainer().getItem(0).isEmpty());
    }

    @Test
    void shiftingAnUnrelatedStackMovesItToTheHotbarWithoutDisturbingThePayment() {
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(3, 5, 32));
        player.setItem(4, stack(3, 61, 43));
        assertTrue(this.menu.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(64, player.getItem(4).amount());
        assertEquals(2, player.getItem(0).amount());
        assertTrue(player.getItem(9).isEmpty());
        assertEquals(13, this.menu.getItem(4).amount());
        assertTrue(this.menu.getItem(5).isEmpty());
    }

    @Test
    void takingOneTradeUsesTheCursorAndWaitsForItsReply() {
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        final var request = this.requests.getRequest(-3).requestInfo();
        final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, request.actions().getLast());
        final var hud = this.inventory.getHudContainer();
        assertEquals(hud.takeSlotInfo(0, 0), take.destination());
        assertEquals(2, hud.getItem(0).amount());
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 5, ContainerInput.SWAP));
        assertEquals(12, this.menu.getItem(4).amount());
    }

    @Test
    void higherPriceWithTheSameRecipeIdStopsThePendingShiftClick() {
        this.startSplitTrade();
        final var price = new TradeOffer.Ingredient(new BedrockItem(1, (short) 0, (byte) 2), false, 2);
        this.menu.replaceOffers(0, List.of(new TradeOffer(0, 4925, 0, price, null, new BedrockItem(2, (short) 0, (byte) 2), 1, 12, 1)));
        this.menu.handleResponse(-3, true);
        this.requests.drainQueuedInteractions();
        assertFalse(this.requests.hasPending());
        assertEquals(12, this.menu.getItem(4).amount());
        assertEquals(1, this.menu.selectedOffer().uses());
    }

    @Test
    void replacementResultStopsTheQueuedContinuation() {
        this.startSplitTrade();
        this.menu.handleResponse(-3, true);
        this.menu.replaceOffers(0, List.of(new TradeOffer(0, 4925, 0, this.menu.selectedOffer().first(), null, new BedrockItem(3), 1, 12, 1)));
        this.requests.drainQueuedInteractions();
        assertFalse(this.requests.hasPending());
        assertEquals(12, this.menu.getItem(4).amount());
        assertEquals(3, this.menu.getItem(50).identifier());
    }

    @Test
    void stockOnlyUpdateContinuesTheShiftClickAtTheOriginalPrice() {
        this.startSplitTrade();
        this.menu.replaceOffers(0, List.of(new TradeOffer(0, 4925, 0, new TradeOffer.Ingredient(new BedrockItem(1), false, 1),
                null, new BedrockItem(2, (short) 0, (byte) 2), 1, 12, 1)));
        this.menu.handleResponse(-3, true);
        this.requests.drainQueuedInteractions();
        assertTrue(this.requests.hasPending());
        assertEquals(1, this.menu.getItem(4).amount());
        assertEquals(22, this.inventory.getInventoryContainer().getItem(0).amount());
    }

    private void startSplitTrade() {
        this.inventory.getInventoryContainer().setItem(3, stack(2, 62, 42));
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(64, this.inventory.getInventoryContainer().getItem(3).amount());
        assertEquals(12, this.menu.getItem(4).amount());
        this.requests.removeRequest(-3);
    }

    @Test
    void shiftClickWritesTheNativeTradeSequenceForBothAffordableResults() throws Exception {
        final var price = new TradeOffer.Ingredient(new BedrockItem(1, (short) 0, (byte) 24), true, 24);
        this.menu.replaceOffers(0, List.of(new TradeOffer(0, 4925, 0, price, null, new BedrockItem(3), 0, 16, 2)));
        this.menu.setItem(4, stack(1, 64, 14));
        assertFalse(this.menu.ownsBedrockSlot(new FullContainerName(ContainerEnumName.Trade2Ingredient2Container, null), 4));
        assertEquals(3, this.menu.getItem(50).identifier());
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        final var target = new ItemStackRequestSlotInfo(new FullContainerName(ContainerEnumName.CombinedHotbarAndInventoryContainer, null),
                (byte) 0, 0);
        final var request = this.requests.getRequest(-3).requestInfo();
        assertEquals(16, this.menu.getItem(4).amount());
        assertEquals(2, this.inventory.getInventoryContainer().getItem(0).amount());
        final var codec = new ItemStackRequestType(new ItemStackRequestResultType(id -> "minecraft:emerald", 0));
        final var bytes = Unpooled.buffer();
        try {
            codec.write(bytes, request);
            assertEquals(-3, BedrockTypes.VAR_INT.read(bytes));
            assertEquals(4, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(10, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(12, bytes.readUnsignedByte());
            assertEquals(4925, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(2, bytes.readUnsignedByte());
            assertEquals(18, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(20, bytes.readUnsignedByte());
            assertEquals(1, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(1, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(1, bytes.readUnsignedByte());
            assertEquals("minecraft:emerald", BedrockTypes.STRING.read(bytes));
            assertEquals(0, BedrockTypes.VAR_INT.read(bytes));
            assertEquals(2, bytes.readUnsignedShortLE());
            assertEquals(0, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            final int length = BedrockTypes.UNSIGNED_VAR_INT.read(bytes);
            bytes.skipBytes(length);
            assertEquals(1, bytes.readUnsignedByte());
            assertEquals(5, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(5, bytes.readUnsignedByte());
            assertEquals(48, bytes.readUnsignedByte());
            final var consumed = InventoryTypes.ITEM_STACK_REQUEST_SLOT.read(bytes);
            assertEquals(ContainerEnumName.Trade2Ingredient1Container, consumed.container().name());
            assertEquals(4, consumed.slot());
            assertEquals(14, consumed.stackNetworkId());
            assertEquals(1, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(1, bytes.readUnsignedByte());
            assertEquals(2, bytes.readUnsignedByte());
            final var source = InventoryTypes.ITEM_STACK_REQUEST_SLOT.read(bytes);
            assertEquals(ContainerEnumName.CreatedOutputContainer, source.container().name());
            assertEquals(50, source.slot());
            assertEquals(-3, source.stackNetworkId());
            assertEquals(target, InventoryTypes.ITEM_STACK_REQUEST_SLOT.read(bytes));
            assertEquals(0, BedrockTypes.UNSIGNED_VAR_INT.read(bytes));
            assertEquals(-1, bytes.readIntLE());
            assertEquals(0, bytes.readableBytes());
        } finally {
            bytes.release();
        }
    }

    private static BedrockItem stack(final int id, final int amount, final int netId) {
        final var item = new BedrockItem(id);
        item.setAmount(amount);
        item.setNetId(netId);
        return item;
    }

}
