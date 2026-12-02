/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.api.model.container.entity.MerchantContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.TradeOffer;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.packet.InventoryPackets;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InputContainerCloseTest {

    @Test
    void forcedCloseDuringDeferredDragCloseStillClosesTheMenu() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        when(user.get(any())).thenAnswer(call -> storage.computeIfAbsent(call.getArgument(0), key -> mock(key)));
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
                    List.of(new TradeOffer(4925, 0, new TradeOffer.Ingredient(new BedrockItem(1, (short) 0, (byte) 24), true, 24),
                            null, new BedrockItem(3), 0, 16, 2)));
            inventory.setCurrentContainer(merchant);
            final int pending = requests.nextRequestId();
            requests.addRequest(new InventoryRequestStorage(new ItemStackRequestInfo(pending, List.of(), List.of(),
                    TextProcessingEventOrigin.unknown), 0, inventory.getHudContainer(), List.of(inventory.getInventoryContainer())));
            // A native drag starts while a request is in flight, then the Java screen closes.
            assertTrue(requests.queueClick(merchant, 0, (short) 3, (byte) 0, ContainerInput.QUICK_CRAFT));
            InventoryPackets.handleContainerClose(user, merchant);
            assertTrue(requests.isWaitingForDragClose());

            // The trader walks away before the drag settles.
            merchant.beginClose();
            requests.removeRequest(pending);
            requests.drainQueuedInteractions();

            assertFalse(requests.isWaitingForDragClose());
            assertSame(merchant, inventory.getPendingCloseContainer());
            assertNull(inventory.getCurrentContainer());
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 2, ContainerType.NONE), times(1));
        }
    }

    @Test
    void closingCraftingTableReturnsGridItemsBeforeClosing() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = mock(UserConnection.class);
        when(user.get(any())).thenAnswer(call -> storage.computeIfAbsent(call.getArgument(0), key -> mock(key)));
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

            table.handleResponse(request.requestId(), true);
            requests.removeRequest(request.requestId());
            requests.drainQueuedInteractions();
            packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 5, ContainerType.NONE), times(1));
        }
    }

}
