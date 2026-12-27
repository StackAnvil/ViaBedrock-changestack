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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class LegacyStorageClickTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final ChestContainer chest = new ChestContainer(this.user, (byte) 6, null, null, 27);
    private final List<BedrockInventoryTransaction> transactions = new ArrayList<>();
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void start() {
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        final var game = mock(GameSessionStorage.class);
        when(game.isInventoryServerAuthoritative()).thenReturn(false);
        when(this.user.get(GameSessionStorage.class)).thenReturn(game);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        when(items.maxStackSize(any())).thenReturn(64);
        when(items.canMerge(any(), any())).thenAnswer(call -> !((BedrockItem) call.getArgument(0)).isDifferent(call.getArgument(1)));
        this.packets = mockStatic(PacketFactory.class);
        this.packets.when(() -> PacketFactory.sendBedrockInventoryTransaction(eq(this.user), any())).thenAnswer(call -> {
            this.transactions.add(call.getArgument(1));
            return null;
        });
        this.inventory.setCurrentContainer(this.chest);
        this.chest.setItem(6, stack(7));
    }

    @AfterEach
    void close() {
        try {
            this.packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(this.user), any()), never());
            assertFalse(this.requests.hasPending());
        } finally {
            this.packets.close();
        }
    }

    @Test
    void chestPickupAndSplitUseThePhysicalCursorWithoutWaitingForStackResponses() {
        assertTrue(this.click(this.chest, 6, 0, ContainerInput.PICKUP));
        assertTrue(this.click(this.chest, 27, 1, ContainerInput.PICKUP));
        assertTrue(this.click(this.chest, 27, 0, ContainerInput.PICKUP));

        assertEquals(3, this.transactions.size());
        final var take = this.transactions.getFirst();
        assertEquals(ComplexInventoryTransaction_Type.NormalTransaction, take.transactionType());
        assertEquals(0, take.legacyRequestId());
        assertEquals(2, take.actions().size());
        assertSlot(take.actions().getFirst(), 6, 6, 7, 0);
        assertSlot(take.actions().getLast(), 124, 0, 0, 7);
        assertSlot(this.transactions.get(1).actions().getFirst(), 124, 0, 7, 6);
        assertSlot(this.transactions.get(1).actions().getLast(), 0, 9, 0, 1);
        assertSlot(this.transactions.getLast().actions().getFirst(), 124, 0, 6, 0);
        assertSlot(this.transactions.getLast().actions().getLast(), 0, 9, 1, 7);
        assertTrue(this.inventory.getHudContainer().getItem(0).isEmpty());
        assertEquals(7, this.inventory.getInventoryContainer().getItem(9).amount());
        assertTrue(this.chest.getItem(6).isEmpty());
    }

    @Test
    void playerWindowUsesPermanentHotbarSlotsOnceForNumberKeySwaps() {
        final InventoryContainer items = this.inventory.getInventoryContainer();
        final var window = new InventoryContainer(this.user, (byte) 17, null, items);
        items.setItem(9, stack(7));
        assertTrue(this.click(window, 9, 1, ContainerInput.SWAP));
        assertEquals(1, this.transactions.size());
        final var actions = this.transactions.getFirst().actions();
        assertEquals(2, actions.size());
        assertSlot(actions.getFirst(), 0, 9, 7, 0);
        assertSlot(actions.getLast(), 0, 1, 0, 7);
        assertEquals(7, items.getItem(1).amount());
    }

    @Test
    void shiftClickMergesAndMovesTheRemainderInOneTransaction() {
        final InventoryContainer items = this.inventory.getInventoryContainer();
        items.setItem(9, stack(63));
        assertTrue(this.click(this.chest, 6, 0, ContainerInput.QUICK_MOVE));
        assertEquals(1, this.transactions.size());
        final var actions = this.transactions.getFirst().actions();
        assertEquals(3, actions.size());
        assertSlot(actions.getFirst(), 6, 6, 7, 0);
        assertEquals(64, items.getItem(9).amount());
        assertEquals(70, actions.stream().skip(1).mapToInt(action -> action.toItem().amount()).sum());
    }

    @Test
    void droppingOneMovesOnlyThatItemIntoTheWorld() {
        assertTrue(this.click(this.chest, 6, 0, ContainerInput.THROW));
        final var actions = this.transactions.getFirst().actions();
        assertEquals(2, actions.size());
        assertSlot(actions.getFirst(), 6, 6, 7, 6);
        assertEquals(InventorySourceType.World_Interaction, actions.getLast().source().type());
        assertEquals(1, actions.getLast().toItem().amount());
        assertEquals(6, this.chest.getItem(6).amount());
    }

    @Test
    void failedWritesRestoreTheCursorAndEveryChangedDestination() {
        assertTrue(this.click(this.chest, 6, 0, ContainerInput.PICKUP));
        this.packets.when(() -> PacketFactory.sendBedrockInventoryTransaction(eq(this.user), any()))
                .thenThrow(new IllegalStateException());
        assertThrows(IllegalStateException.class, () -> this.click(this.chest, 27, 0, ContainerInput.PICKUP));
        assertEquals(7, this.inventory.getHudContainer().getItem(0).amount());
        assertTrue(this.inventory.getInventoryContainer().getItem(9).isEmpty());
        assertFalse(this.requests.isPredictingClick());
    }

    @Test
    void dragWithNoStackIdsDistributesAcrossMenusInOneTransaction() {
        assertTrue(this.click(this.chest, 6, 0, ContainerInput.PICKUP));
        assertTrue(this.click(this.chest, -999, 0, ContainerInput.QUICK_CRAFT));
        assertTrue(this.click(this.chest, 8, 1, ContainerInput.QUICK_CRAFT));
        assertTrue(this.click(this.chest, 27, 1, ContainerInput.QUICK_CRAFT));
        assertEquals(1, this.transactions.size());

        assertTrue(this.click(this.chest, -999, 2, ContainerInput.QUICK_CRAFT));
        assertEquals(2, this.transactions.size());
        final var distribution = this.transactions.getLast().actions();
        assertEquals(3, distribution.size());
        assertSlot(distribution.getFirst(), 124, 0, 7, 1);
        assertSlot(distribution.get(1), 6, 8, 0, 3);
        assertSlot(distribution.getLast(), 0, 9, 0, 3);
        assertTrue(this.click(this.chest, -999, 0, ContainerInput.PICKUP));
        assertSlot(this.transactions.getLast().actions().getFirst(), 124, 0, 1, 0);
        assertEquals(InventorySourceType.World_Interaction, this.transactions.getLast().actions().getLast().source().type());
    }

    @Test
    void closingWithAnOccupiedCursorSkipsStackRequests() {
        assertTrue(this.click(this.chest, 6, 0, ContainerInput.PICKUP));
        this.chest.beginClose();

        assertSame(this.chest, this.inventory.getPendingCloseContainer());
        this.packets.verify(() -> PacketFactory.sendBedrockContainerClose(eq(this.user), eq((byte) 6), any()));
        assertEquals(1, this.transactions.size());
    }

    @Test
    void unsupportedSlotsAndEmptyClicksKeepTheStorageContents() {
        assertFalse(this.click(this.chest, 7, 0, ContainerInput.PICKUP));
        assertTrue(this.click(this.chest, 6, 0, ContainerInput.PICKUP));
        assertFalse(this.click(this.inventory.getInventoryContainer(), 1, 0, ContainerInput.PICKUP));

        assertEquals(1, this.transactions.size());
        assertEquals(7, this.inventory.getHudContainer().getItem(0).amount());
        assertTrue(this.inventory.getHudContainer().getItem(28).isEmpty());
    }

    private boolean click(final Container menu, final int slot, final int button, final ContainerInput action) {
        return menu.handleClick(0, (short) slot, (byte) button, action);
    }

    private static BedrockItem stack(final int amount) {
        final var item = new BedrockItem(417);
        item.setAmount(amount);
        return item;
    }

    private static void assertSlot(final InventoryActionData change, final int container, final int slot,
                                   final int before, final int after) {
        assertEquals(InventorySourceType.Container_Inventory, change.source().type());
        assertEquals(container, change.source().containerId());
        assertEquals(slot, change.slot());
        assertEquals(before, change.fromItem().amount());
        assertEquals(after, change.toItem().amount());
    }

}
