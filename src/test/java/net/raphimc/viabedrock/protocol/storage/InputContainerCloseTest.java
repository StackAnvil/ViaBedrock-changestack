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
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.block.AnvilContainer;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.api.model.container.block.EnchantmentContainer;
import net.raphimc.viabedrock.api.model.container.block.GrindstoneContainer;
import net.raphimc.viabedrock.api.model.container.block.SmithingContainer;
import net.raphimc.viabedrock.api.model.container.entity.MerchantContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemStackNetResult;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.TradeOffer;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseContainerInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseSlotInfo;
import net.raphimc.viabedrock.protocol.packet.InventoryPackets;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InputContainerCloseTest {

    @Test
    void forcedCloseDuringDeferredDragCloseStillClosesTheMenu() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class);
             MockedStatic<ViaBedrock> platform = mockStatic(ViaBedrock.class)) {
            final ViaBedrockPlatform api = mock(ViaBedrockPlatform.class);
            when(api.getLogger()).thenReturn(Logger.getAnonymousLogger());
            platform.when(ViaBedrock::getPlatform).thenReturn(api);
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            final ChannelStorage channels = new ChannelStorage();
            channels.addChannels(List.of(Container.INCREMENTAL_DRAG_CHANNEL));
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            storage.put(ChannelStorage.class, channels);
            when(user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(true);

            final MerchantContainer merchant = new MerchantContainer(user, (byte) 2, null, -42, true, true, 0,
                    List.of(new TradeOffer(0, 4925, 0, new TradeOffer.Ingredient(new BedrockItem(1, (short) 0, (byte) 24), true, 24),
                            null, new BedrockItem(3), 0, 16, 2)));
            inventory.setCurrentContainer(merchant);
            final int pending = requests.nextRequestId();
            requests.addRequest(new InventoryRequestStorage(new ItemStackRequestInfo(pending, List.of(), List.of(),
                    TextProcessingEventOrigin.unknown), 0, inventory.getHudContainer(), List.of(inventory.getInventoryContainer())));
            // A native drag starts while a request is in flight, then the Java screen closes.
            assertTrue(requests.queueClick(merchant, 0, (short) 3, (byte) 0, ContainerInput.QUICK_CRAFT));
            InventoryPackets.handleContainerClose(user, merchant);
            assertTrue(requests.isWaitingForClose());

            // The trader walks away before the drag settles.
            merchant.beginClose();
            assertFalse(merchant.notifyTrade(-42, 0));
            assertEquals(0, merchant.offers().getFirst().uses());
            requests.removeRequest(pending);
            requests.drainQueuedInteractions();

            assertFalse(requests.isWaitingForClose());
            assertSame(merchant, inventory.getPendingCloseContainer());
            assertNull(inventory.getCurrentContainer());
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 2, ContainerType.NONE), times(1));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectedTransferReturnsRestoredGridStackBeforeClosing(final boolean batch) {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class);
             MockedStatic<ViaBedrock> platform = mockStatic(ViaBedrock.class)) {
            final ViaBedrockPlatform api = mock(ViaBedrockPlatform.class);
            when(api.getLogger()).thenReturn(Logger.getAnonymousLogger());
            platform.when(ViaBedrock::getPlatform).thenReturn(api);
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            requests.setPredictingClick(true);
            when(user.get(ItemRewriter.class).maxStackSize(any())).thenReturn(64);
            final CraftingTableContainer table = new CraftingTableContainer(user, (byte) 5, null, null);
            inventory.setCurrentContainer(table);
            final BedrockItem log = new BedrockItem(17, (short) 0, (byte) 1);
            log.setNetId(7);
            table.setItem(32, log);
            final var player = inventory.getInventoryContainer();
            final int id = requests.nextRequestId();
            final var action = new ItemStackRequestAction.PlaceAction(1, table.requestSlotInfo(32, 7), player.requestSlotInfo(9, 0));
            final var transfer = new InventoryRequestStorage(new ItemStackRequestInfo(id, List.of(action), List.of(),
                    TextProcessingEventOrigin.unknown), 0, inventory.getHudContainer().copy(), List.of(table.copy(), player.copy()));
            table.setItem(32, BedrockItem.empty());
            player.setItem(9, log);
            transfer.capturePrediction(inventory);
            if (batch) {
                requests.addTransferBatch(List.of(transfer));
            } else {
                requests.addRequest(transfer);
            }

            table.beginClose();
            requests.handleResponse(new ItemStackResponseInfo(ItemStackNetResult.Error, id, List.of()));
            final var sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            final var returned = sent.getValue()[0];
            final var place = (ItemStackRequestAction.PlaceAction) returned.actions().getFirst();
            assertEquals(7, place.source().stackNetworkId());
            assertTrue(player.getItem(9).isEmpty());
            assertEquals(log, player.getItem(0));
            assertTrue(table.getItem(32).isEmpty());
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(any(), anyByte(), any()), never());

            requests.handleResponse(new ItemStackResponseInfo(ItemStackNetResult.Success, returned.requestId(), List.of()));
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 5, ContainerType.NONE));
            assertSame(table, inventory.getPendingCloseContainer());
        }
    }

    @Test
    void closingCraftingTableReturnsGridItemsBeforeClosing() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class)) {
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            requests.setPredictingClick(true);
            when(((ItemRewriter) user.get(ItemRewriter.class)).maxStackSize(any())).thenReturn(64);
            final CraftingTableContainer table = new CraftingTableContainer(user, (byte) 5, null, null);
            inventory.setCurrentContainer(table);
            final BedrockItem log = new BedrockItem(17, (short) 0, (byte) 1);
            log.setNetId(7);
            table.setItem(32, log);

            // Native returns the grid to the first free hotbar slot; the server keeps an unreturned stack in the grid.
            table.beginClose();
            final ArgumentCaptor<ItemStackRequestInfo[]> sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            final ItemStackRequestInfo request = sent.getValue()[0];
            final ItemStackRequestAction.PlaceAction place = (ItemStackRequestAction.PlaceAction) request.actions().getFirst();
            assertEquals(1, place.count());
            assertEquals(ContainerEnumName.CraftingInputContainer, place.source().container().name());
            assertEquals(32, place.source().slot());
            assertEquals(7, place.source().stackNetworkId());
            assertEquals(ContainerEnumName.CombinedHotbarAndInventoryContainer, place.destination().container().name());
            assertEquals(0, place.destination().slot());
            assertTrue(table.getItem(32).isEmpty());
            assertEquals(log, inventory.getInventoryContainer().getItem(0));
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(any(), anyByte(), any()), never());

            requests.handleResponse(new ItemStackResponseInfo(ItemStackNetResult.Success, request.requestId(),
                    List.of(returnSlot(ContainerEnumName.CraftingInputContainer, 32, 0, 0),
                            returnSlot(ContainerEnumName.CombinedHotbarAndInventoryContainer, 0, 1, 7))));
            requests.drainQueuedInteractions();
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 5, ContainerType.NONE), times(1));
        }
    }

    @Test
    void closingChestReturnsTheHeldCursorStackBeforeClosing() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        when(user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(true);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class)) {
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            when(((ItemRewriter) user.get(ItemRewriter.class)).maxStackSize(any())).thenReturn(64);
            final ChestContainer chest = new ChestContainer(user, (byte) 5, null, null, 27);
            inventory.setCurrentContainer(chest);
            final BedrockItem emeralds = new BedrockItem(388, (short) 0, (byte) 4);
            emeralds.setNetId(9);
            inventory.getHudContainer().setItem(0, emeralds);

            // A stack taken from the chest is still on the cursor when the screen closes. Native 1.26.60.5 puts it
            // back in the inventory; left on the server's cursor, it disappears from the player's view.
            requests.setPredictingClick(true);
            chest.beginClose();
            final ArgumentCaptor<ItemStackRequestInfo[]> sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            final ItemStackRequestAction.PlaceAction place = (ItemStackRequestAction.PlaceAction) sent.getValue()[0].actions().getFirst();
            assertEquals(4, place.count());
            assertEquals(ContainerEnumName.CursorContainer, place.source().container().name());
            assertEquals(9, place.source().stackNetworkId());
            assertEquals(ContainerEnumName.CombinedHotbarAndInventoryContainer, place.destination().container().name());
            assertTrue(inventory.getHudContainer().getItem(0).isEmpty());
            assertEquals(emeralds, inventory.getInventoryContainer().getItem(0));
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 5, ContainerType.NONE), times(1));
        }
    }

    @ParameterizedTest
    @CsvSource({"false,false", "false,true", "true,false", "true,true"})
    void gridReturnsWaitForConfirmationAndStopOnRejection(final boolean table, final boolean rejected) {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        when(user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(true);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class);
             MockedStatic<ViaBedrock> platform = mockStatic(ViaBedrock.class);
             MockedStatic<BedrockProtocol> protocol = mockStatic(BedrockProtocol.class)) {
            final ViaBedrockPlatform api = mock(ViaBedrockPlatform.class);
            when(api.getLogger()).thenReturn(Logger.getAnonymousLogger());
            platform.when(ViaBedrock::getPlatform).thenReturn(api);
            final var inventory = new InventoryTracker(user);
            final var requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            requests.setPredictingClick(true);
            when(user.get(ItemRewriter.class).maxStackSize(any())).thenReturn(64);
            final var menu = new CraftingTableContainer(user, (byte) 5, null, null);
            inventory.setCurrentContainer(table ? menu : inventory.getInventoryContainer());
            final Container grid = table ? menu : inventory.getHudContainer();
            final int start = table ? 37 : 30;
            final var blanks = new BedrockItem(42, (short) 0, (byte) 2);
            blanks.setNetId(6);
            grid.setItem(start, blanks);
            final var paper = new BedrockItem(43);
            paper.setNetId(8);
            grid.setItem(start + 1, paper);
            if (table) {
                menu.beginClose();
            } else {
                inventory.closeTemporaryPlayerInventory();
            }
            final var sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            assertEquals(2, sent.getValue().length);
            final var second = sent.getValue()[1];
            final var first = sent.getValue()[0];
            final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, first.actions().getFirst());
            assertEquals(2, place.count());
            assertEquals(ContainerEnumName.CraftingInputContainer, place.source().container().name());
            assertEquals(start, place.source().slot());
            assertEquals(0, place.destination().slot());
            final var last = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, second.actions().getFirst());
            assertEquals(start + 1, last.source().slot());
            assertEquals(1, last.destination().slot());
            requests.handleResponse(new ItemStackResponseInfo(ItemStackNetResult.Success, first.requestId(),
                    List.of(returnSlot(ContainerEnumName.CraftingInputContainer, start, 0, 0),
                            returnSlot(ContainerEnumName.CombinedHotbarAndInventoryContainer, 0, 2, 6))));
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(any(), anyByte(), any()), never());
            requests.handleResponse(new ItemStackResponseInfo(rejected ? ItemStackNetResult.Error : ItemStackNetResult.Success,
                    second.requestId(), rejected ? List.of() : List.of(returnSlot(ContainerEnumName.CraftingInputContainer, start + 1, 0, 0),
                            returnSlot(ContainerEnumName.CombinedHotbarAndInventoryContainer, 1, 1, 8))));
            requests.drainQueuedInteractions();
            assertEquals(blanks, inventory.getInventoryContainer().getItem(0));
            assertTrue(grid.getItem(start).isEmpty());
            if (rejected) {
                packets.verify(() -> PacketFactory.sendBedrockContainerClose(any(), anyByte(), any()), never());
                packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), any()), times(1));
                assertEquals(paper, grid.getItem(start + 1));
                assertTrue(inventory.getInventoryContainer().getItem(1).isEmpty());
                protocol.verify(() -> BedrockProtocol.kickForIllegalState(eq(user), anyString()));
                return;
            }
            assertEquals(paper, inventory.getInventoryContainer().getItem(1));
            assertTrue(grid.getItem(start + 1).isEmpty());
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) (table ? 5 : 0), ContainerType.NONE));
        }
    }

    private static ItemStackResponseContainerInfo returnSlot(final ContainerEnumName name, final int slot, final int amount, final int id) {
        return new ItemStackResponseContainerInfo(new FullContainerName(name, null),
                List.of(new ItemStackResponseSlotInfo((byte) slot, (byte) slot, (byte) amount, id, "", null, 0)));
    }

    @Test
    void personalGridMergesIntoTheLastFreeSpaceAndDropsOnlyOverflow() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        when(user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(true);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class)) {
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            when(user.get(ItemRewriter.class).maxStackSize(any())).thenReturn(64);
            inventory.setCurrentContainer(inventory.getInventoryContainer());
            requests.setPredictingClick(true);
            final var player = inventory.getInventoryContainer();
            for (int slot = 0; slot < player.size(); slot++) {
                final var stack = new BedrockItem(42, (short) 0, (byte) (slot == 0 ? 63 : 64));
                stack.setNetId(slot + 10);
                player.setItem(slot, stack);
            }
            final var input = new BedrockItem(42, (short) 0, (byte) 3);
            input.setNetId(6);
            inventory.getHudContainer().setItem(28, input);
            inventory.closeTemporaryPlayerInventory();
            final var sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            final var actions = sent.getValue()[0].actions();
            assertEquals(2, actions.size());
            final var merge = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, actions.getFirst());
            assertEquals(1, merge.count());
            assertEquals(10, merge.destination().stackNetworkId());
            final var drop = assertInstanceOf(ItemStackRequestAction.DropAction.class, actions.getLast());
            assertEquals(2, drop.count());
            assertEquals(28, drop.item().slot());
            assertEquals(64, player.getItem(0).amount());
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(any(), anyByte(), any()), never());
        }
    }

    @Test
    void closingThePlayerInventoryReturnsTheHeldCursorStackBeforeClosing() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        when(user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(true);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class)) {
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            when(((ItemRewriter) user.get(ItemRewriter.class)).maxStackSize(any())).thenReturn(64);
            inventory.setCurrentContainer(inventory.getInventoryContainer());
            final BedrockItem emeralds = new BedrockItem(388, (short) 0, (byte) 4);
            emeralds.setNetId(9);
            inventory.getHudContainer().setItem(0, emeralds);

            // Native 1.26.60.5 puts a stack picked up in the creative inventory back when the screen closes.
            requests.setPredictingClick(true);
            inventory.closeTemporaryPlayerInventory();
            final ArgumentCaptor<ItemStackRequestInfo[]> sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            final ItemStackRequestAction.PlaceAction place = (ItemStackRequestAction.PlaceAction) sent.getValue()[0].actions().getFirst();
            assertEquals(4, place.count());
            assertEquals(ContainerEnumName.CursorContainer, place.source().container().name());
            assertEquals(ContainerEnumName.CombinedHotbarAndInventoryContainer, place.destination().container().name());
            assertEquals(emeralds, inventory.getInventoryContainer().getItem(0));
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 0, ContainerType.NONE), times(1));
        }
    }

    enum Workstation {
        SMITHING(user -> new SmithingContainer(user, (byte) 5, null, null), 51, ContainerEnumName.SmithingTableInputContainer),
        GRINDSTONE(user -> new GrindstoneContainer(user, (byte) 5, null, null), 16, ContainerEnumName.GrindstoneInputContainer),
        ANVIL(user -> new AnvilContainer(user, (byte) 5, null, null), 1, ContainerEnumName.AnvilInputContainer),
        ENCHANTING(user -> new EnchantmentContainer(user, (byte) 5, null, null), 14, ContainerEnumName.EnchantingInputContainer);

        private final Function<UserConnection, Container> factory;
        private final int inputSlot;
        private final ContainerEnumName inputName;

        Workstation(final Function<UserConnection, Container> factory, final int inputSlot, final ContainerEnumName inputName) {
            this.factory = factory;
            this.inputSlot = inputSlot;
            this.inputName = inputName;
        }
    }

    @Test
    void closingLegacyGrindstoneReturnsLowerThenUpperInputWithoutStackIds() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class)) {
            final InventoryTracker inventory = new InventoryTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, new InventoryRequestTracker(user));
            storage.put(GameSessionStorage.class, mock(GameSessionStorage.class));
            user.get(InventoryRequestTracker.class).setPredictingClick(true);
            when(user.get(ItemRewriter.class).maxStackSize(any())).thenReturn(1);
            final var screen = new GrindstoneContainer(user, (byte) 5, null, null);
            inventory.setCurrentContainer(screen);
            screen.setItem(16, new BedrockItem(5, (short) 0, (byte) 1));
            screen.setItem(17, new BedrockItem(6, (short) 0, (byte) 1));
            screen.beginClose();

            final var sent = ArgumentCaptor.forClass(BedrockInventoryTransaction.class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryTransaction(eq(user), sent.capture()), times(2));
            assertEquals(List.of(0, 17, 1, 16), sent.getAllValues().stream()
                    .flatMap(transaction -> transaction.actions().stream()).map(action -> action.slot()).toList());
            assertEquals(6, inventory.getInventoryContainer().getItem(0).identifier());
            assertEquals(5, inventory.getInventoryContainer().getItem(1).identifier());
            assertTrue(screen.getItem(16).isEmpty());
            assertTrue(screen.getItem(17).isEmpty());
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 5, ContainerType.NONE));
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(any(), any()), never());
        }
    }

    @ParameterizedTest
    @EnumSource(Workstation.class)
    void closingWorkstationReturnsItsInputBeforeClosing(final Workstation workstation) {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class)) {
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            requests.setPredictingClick(true);
            when(((ItemRewriter) user.get(ItemRewriter.class)).maxStackSize(any())).thenReturn(64);
            when(user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(true);
            final Container screen = workstation.factory.apply(user);
            inventory.setCurrentContainer(screen);
            final BedrockItem sword = new BedrockItem(5, (short) 0, (byte) 1);
            sword.setNetId(9);
            screen.setItem(workstation.inputSlot, sword);

            // Native returns the input to the first free hotbar slot; the server keeps an unreturned item out of reach.
            ((InputContainer) screen).beginClose();
            final ArgumentCaptor<ItemStackRequestInfo[]> sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            final ItemStackRequestAction.PlaceAction place = (ItemStackRequestAction.PlaceAction) sent.getValue()[0].actions().getFirst();
            assertEquals(workstation.inputName, place.source().container().name());
            assertEquals(workstation.inputSlot, place.source().slot());
            assertEquals(0, place.destination().slot());
            assertEquals(sword, inventory.getInventoryContainer().getItem(0));
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(any(), anyByte(), any()), never());
        }
    }

    @Test
    void closingSmithingReturnsEquipmentMaterialAndTemplateTogetherInThatOrder() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        try (MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class)) {
            final InventoryTracker inventory = new InventoryTracker(user);
            final InventoryRequestTracker requests = new InventoryRequestTracker(user);
            storage.put(InventoryTracker.class, inventory);
            storage.put(InventoryRequestTracker.class, requests);
            requests.setPredictingClick(true);
            when(((ItemRewriter) user.get(ItemRewriter.class)).maxStackSize(any())).thenReturn(64);
            final var screen = new SmithingContainer(user, (byte) 5, null, null);
            inventory.setCurrentContainer(screen);
            for (int slot = 51; slot <= 53; slot++) {
                final var item = new BedrockItem(slot, (short) 0, (byte) 1);
                item.setNetId(slot);
                screen.setItem(slot, item);
            }

            screen.beginClose();
            final var sent = ArgumentCaptor.forClass(ItemStackRequestInfo[].class);
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), sent.capture()));
            assertEquals(3, sent.getValue().length);
            for (int i = 0; i < 3; i++) {
                final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, sent.getValue()[i].actions().getFirst());
                assertEquals(51 + i, place.source().slot());
                assertEquals(i, place.destination().slot());
                assertEquals(51 + i, inventory.getInventoryContainer().getItem(i).identifier());
            }
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(any(), anyByte(), any()), never());
        }
    }

}
