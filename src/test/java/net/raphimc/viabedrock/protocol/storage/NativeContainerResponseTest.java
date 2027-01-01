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
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.NativeContainerActionSession;
import net.raphimc.viabedrock.api.model.container.NativeContainerAutoPlacement;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.api.model.container.block.EnchantmentContainer;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemStackNetResult;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseContainerInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseSlotInfo;
import net.raphimc.viabedrock.protocol.model.recipe.EnchantData;
import net.raphimc.viabedrock.protocol.packet.InteractionPackets;
import net.raphimc.viabedrock.protocol.rewriter.InventoryTransactionRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackDescriptorType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackFixtures;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeContainerResponseTest {

    @Test
    void enchantingKeepsTheOfferedResultOnlyAfterTheServerConfirmsIt() throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        final var requests = new InventoryRequestTracker(user);
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        final var items = mock(ItemRewriter.class);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(InventoryRequestTracker.class)).thenReturn(requests);
        when(user.get(CraftingDataTracker.class)).thenReturn(mock(CraftingDataTracker.class));
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(entities.getClientPlayer()).thenReturn(player);
        when(player.javaGameMode()).thenReturn(GameMode.SURVIVAL);
        when(items.itemIdentifier(any(BedrockItem.class))).thenAnswer(call ->
                call.getArgument(0, BedrockItem.class).identifier() == 1 ? "minecraft:book" : "minecraft:lapis_lazuli");
        when(items.getItems()).thenReturn(Map.of("minecraft:book", 1, "minecraft:enchanted_book", 7));

        try (var mappings = new MappingOverrides();
             var packets = mockStatic(PacketFactory.class)) {
            mappings.set("bedrockToJavaEnchantments", Map.of(Enchant_Type.ProjectileProtection, "minecraft:projectile_protection"));
            mappings.set("javaRegistries", new CompoundTag(Map.of("minecraft:enchantment",
                    new CompoundTag(Map.of("minecraft:projectile_protection", new CompoundTag())))));
            final var table = new EnchantmentContainer(user, (byte) 6, null, null);
            inventory.setCurrentContainer(table);
            final var book = item(1, 21);
            final var display = new CompoundTag();
            display.putString("Name", "West");
            book.setTag(new CompoundTag(Map.of("display", display)));
            table.setItem(14, book);
            table.setItem(15, item(3, 22));
            table.setEnchantData(List.of(new EnchantData(5, List.of(
                    new EnchantData.Enchantment(4, 4), new EnchantData.Enchantment(19, 4)), 4825)));

            assertFalse(table.handleButtonClick(0));
            assertFalse(requests.hasPending());
            final var lapis = item(3, 23);
            lapis.setIdentifier(2);
            table.setItem(15, lapis);
            assertTrue(table.handleButtonClick(0));
            final var rejected = requests.getRequest(-3);
            rejected.capturePrediction(inventory);
            requests.removeRequest(-3);
            requests.restoreRejectedRequest(rejected);
            assertEquals(1, table.getItem(14).identifier());
            assertEquals("West", table.getItem(14).tag().getCompoundTag("display").getString("Name"));
            assertEquals(3, table.getItem(15).amount());

            assertTrue(table.handleButtonClick(0));
            final var accepted = requests.getRequest(-5);
            accepted.capturePrediction(inventory);
            requests.applySuccessfulResponse(new ItemStackResponseInfo(ItemStackNetResult.Success, -5, List.of(
                    ack(ContainerEnumName.EnchantingInputContainer, 14, 1, 31),
                    ack(ContainerEnumName.EnchantingMaterialContainer, 15, 2, 23))), accepted);
            final var result = table.getItem(14);
            assertEquals(7, result.identifier());
            assertEquals(31, result.netId());
            assertNull(result.tag().get("display"));
            assertNull(result.tag().get("Damage"));
            final var enchants = result.tag().getListTag("ench", CompoundTag.class);
            assertEquals(2, enchants.size());
            assertEquals(4, enchants.get(0).getShortTag("id").asInt());
            assertEquals(19, enchants.get(1).getShortTag("id").asInt());
            assertEquals(2, table.getItem(15).amount());
        }
    }

    @Test
    void mismatchCorrectionsSurviveRejectedPickupAndSupplyTheNextStackId() throws Exception {
        try (var via = mockStatic(ViaBedrock.class);
             var fixture = new Fixture(false)) {
            final var platform = mock(ViaBedrockPlatform.class);
            when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            final var source = new InventorySource(InventorySourceType.Container_Inventory, 6, InventorySourceFlags.No_Flag);
            final var transaction = new BedrockInventoryTransaction(0, List.of(), List.of(
                    new InventoryActionData(source, 9, item(2, 1008), item(3, 3001)),
                    new InventoryActionData(source, 17, item(6, 1009), item(7, 3002))),
                    ComplexInventoryTransaction_Type.InventoryMismatch, new InventoryTransactionData.MismatchTransactionData());
            final var input = Unpooled.buffer();
            try {
                fixture.user.get(InventoryTransactionRewriter.class).getInventoryTransactionType().write(input, transaction);
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.INVENTORY_TRANSACTION, input, fixture.user);
                new BedrockProtocol() {
                    void translate() throws Exception {
                        InteractionPackets.register(this);
                        final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                        mapping.applyType(packet);
                        mapping.handler().handle(packet);
                    }
                }.translate();
                assertFalse(input.isReadable());
                assertTrue(packet.isCancelled());
            } finally {
                input.release();
            }
            assertTrue(fixture.requests.hasPending());
            fixture.requests.handleResponse(new ItemStackResponseInfo(ItemStackNetResult.Error, fixture.requestId, List.of()));
            assertTrue(fixture.inventory.getHudContainer().getItem(0).isEmpty());
            assertEquals(3, fixture.menu.getItem(9).amount());
            assertEquals(7, fixture.menu.getItem(17).amount());
            assertEquals(3002, fixture.menu.getItem(17).netId());
            assertTrue(fixture.menu.handleClick(0, (short) 9, (byte) 0, ContainerInput.PICKUP));
            assertEquals(List.of(new ItemStackRequestAction.TakeAction(3, fixture.menu.requestSlotInfo(9, 3001),
                    fixture.inventory.getHudContainer().requestSlotInfo(0, 0))),
                    fixture.requests.getRequest(fixture.requestId).requestInfo().actions());
        }
    }

    @Test
    void cursorOnlySuccessDoesNotConfirmThePredictedTransfer() {
        try (var fixture = new Fixture()) {
            final var changed = fixture.respond(List.of(ack(ContainerEnumName.CursorContainer, 0, 0, 0)));
            assertEquals(4, fixture.menu.getItem(9).amount());
            assertEquals(1008, fixture.menu.getItem(9).netId());
            assertTrue(fixture.inventory.getInventoryContainer().getItem(0).isEmpty());
            assertTrue(fixture.inventory.getHudContainer().getItem(0).isEmpty());
            assertTrue(changed.contains(fixture.menu));
        }
    }

    @Test
    void completeResponsesRetainTheTransferAndUseAcknowledgedNetworkIds() {
        for (final ContainerEnumName inventoryName : List.of(ContainerEnumName.CombinedHotbarAndInventoryContainer,
                ContainerEnumName.HotbarContainer, ContainerEnumName.InventoryContainer)) {
            try (var fixture = new Fixture()) {
                fixture.respond(List.of(ack(ContainerEnumName.LevelEntityContainer, 9, 3, 1008),
                        ack(inventoryName, 0, 1, 2001)));
                assertEquals(3, fixture.menu.getItem(9).amount());
                assertEquals(1, fixture.inventory.getInventoryContainer().getItem(0).amount());
                assertEquals(2001, fixture.inventory.getInventoryContainer().getItem(0).netId());
                assertEquals(4, fixture.inventory.getHudContainer().getItem(0).amount());
            }
        }
    }

    @Test
    void partialResponsesRetainOnlyExplicitlyAcknowledgedSlotChanges() {
        for (final boolean sourceAcknowledged : new boolean[] {false, true}) {
            try (var fixture = new Fixture()) {
                fixture.respond(List.of(sourceAcknowledged
                        ? ack(ContainerEnumName.LevelEntityContainer, 9, 3, 1008)
                        : ack(ContainerEnumName.CombinedHotbarAndInventoryContainer, 0, 1, 2001)));
                assertEquals(sourceAcknowledged ? 3 : 4, fixture.menu.getItem(9).amount());
                assertEquals(sourceAcknowledged ? 0 : 1, fixture.inventory.getInventoryContainer().getItem(0).amount());
                assertEquals(4, fixture.inventory.getHudContainer().getItem(0).amount());
            }
        }
    }

    @Test
    void unconfirmedTransfersDiscardClicksQueuedAgainstThePredictedContents() {
        try (var fixture = new Fixture()) {
            final var applied = new AtomicInteger();
            assertTrue(fixture.requests.queueInteraction(new InventoryRequestTracker.QueuedInteraction() {
                @Override
                public Container container() {
                    return fixture.menu;
                }

                @Override
                public boolean apply() {
                    applied.incrementAndGet();
                    return true;
                }
            }));
            fixture.respond(List.of(ack(ContainerEnumName.CursorContainer, 0, 0, 0)));
            fixture.requests.removeRequest(fixture.requestId);
            fixture.requests.drainQueuedInteractions();
            assertEquals(0, applied.get());
            assertEquals(4, fixture.menu.getItem(9).amount());
        }
    }

    @Test
    void unrelatedSlotUpdatesDoNotConfirmAnOmittedTransfer() {
        try (var fixture = new Fixture()) {
            fixture.requests.setPredictingClick(true);
            fixture.menu.setServerItem(17, item(7, 3001));
            fixture.requests.setPredictingClick(false);
            fixture.respond(List.of(ack(ContainerEnumName.CursorContainer, 0, 0, 0)));

            assertEquals(item(4, 1008), fixture.menu.getItem(9));
            assertEquals(item(7, 3001), fixture.menu.getItem(17));
            assertTrue(fixture.inventory.getInventoryContainer().getItem(0).isEmpty());
        }
    }

    @Test
    void rejectedPickupClearsTheCursorAfterAnotherHudCellChanges() {
        try (var fixture = new Fixture(false)) {
            final var hud = fixture.inventory.getHudContainer();
            fixture.requests.setPredictingClick(true);
            hud.setServerItem(28, item(7, 3001));
            fixture.requests.restoreRejectedRequest(fixture.requests.getRequest(fixture.requestId));
            fixture.requests.setPredictingClick(false);

            assertTrue(hud.getItem(0).isEmpty());
            assertEquals(item(7, 3001), hud.getItem(28));
            assertEquals(item(4, 1008), fixture.menu.getItem(9));
        }
    }

    @Test
    void closedPlayerWindowRestoresOnlySlotsWithoutNewServerData() {
        try (var fixture = new Fixture()) {
            fixture.requests.removeRequest(fixture.requestId);
            fixture.inventory.setCurrentContainerClosed(false);
            final var player = fixture.inventory.getInventoryContainer();
            final var window = new InventoryContainer(fixture.user, (byte) 7, null, player);
            fixture.inventory.setCurrentContainer(window);
            fixture.requests.setPredictingClick(true);
            player.setItem(9, item(4, 101));
            player.markServerUpdate();
            final var request = new InventoryRequestStorage(new ItemStackRequestInfo(-3, List.of(), List.of(),
                    TextProcessingEventOrigin.unknown), 0, fixture.inventory.getHudContainer().copy(), List.of(window.copy()));
            window.setItem(9, BedrockItem.empty());
            window.setItem(10, item(4, 101));
            request.capturePrediction(fixture.inventory);
            fixture.inventory.setCurrentContainerClosed(false);
            player.setServerItem(10, item(3, 202));
            fixture.requests.restoreRejectedRequest(request);
            fixture.requests.setPredictingClick(false);

            assertEquals(item(4, 101), player.getItem(9));
            assertEquals(item(3, 202), player.getItem(10));
        }
    }

    @Test
    void rejectionKeepsReconfirmedWorkbenchInputAndHiddenHudUpdates() {
        try (var fixture = new Fixture()) {
            fixture.requests.removeRequest(fixture.requestId);
            fixture.inventory.setCurrentContainerClosed(false);
            final var table = new CraftingTableContainer(fixture.user, (byte) 7, null, null);
            fixture.inventory.setCurrentContainer(table);
            fixture.requests.setPredictingClick(true);
            final var hud = fixture.inventory.getHudContainer();
            table.setItem(32, item(4, 101));
            table.setItem(33, item(3, 102));
            final var request = new InventoryRequestStorage(new ItemStackRequestInfo(-3, List.of(), List.of(),
                    TextProcessingEventOrigin.unknown), 0, hud.copy(), List.of(table.copy()));
            table.setItem(32, item(2, 101));
            table.setItem(33, item(1, 102));
            request.capturePrediction(fixture.inventory);
            table.setServerItem(32, item(2, 101));
            assertFalse(hud.setServerItem(12, item(5, 202)));
            fixture.requests.restoreRejectedRequest(request);
            fixture.requests.setPredictingClick(false);

            assertEquals(item(2, 101), table.getItem(32));
            assertEquals(item(3, 102), table.getItem(33));
            assertEquals(item(5, 202), hud.getItem(12));
        }
    }

    @Test
    void omittedSlotsKeepNewerAuthoritativeContentsAndUnrelatedCells() {
        try (var fixture = new Fixture()) {
            fixture.requests.setPredictingClick(true);
            fixture.menu.setItem(9, item(7, 3001));
            fixture.menu.markServerUpdate();
            fixture.inventory.getInventoryContainer().setItem(0, item(2, 3002));
            fixture.inventory.getInventoryContainer().markServerUpdate();
            fixture.requests.setPredictingClick(false);
            fixture.respond(List.of(ack(ContainerEnumName.CursorContainer, 0, 0, 0)));
            assertEquals(7, fixture.menu.getItem(9).amount());
            assertEquals(3001, fixture.menu.getItem(9).netId());
            assertEquals(2, fixture.inventory.getInventoryContainer().getItem(0).amount());
            assertEquals(3002, fixture.inventory.getInventoryContainer().getItem(0).netId());
            assertEquals(6, fixture.menu.getItem(17).amount());
        }
    }

    @Test
    void rejectedPickupRestoresTheReboundChestWithoutUndoingNewerSlots() {
        try (var fixture = new Fixture(false)) {
            fixture.menu.rebindBedrockId((byte) 7);
            fixture.requests.setPredictingClick(true);
            fixture.menu.setServerItem(17, item(7, 3001));
            fixture.requests.restoreRejectedRequest(fixture.requests.getRequest(fixture.requestId));
            fixture.requests.setPredictingClick(false);

            assertTrue(fixture.inventory.getHudContainer().getItem(0).isEmpty());
            assertEquals(item(4, 1008), fixture.menu.getItem(9));
            assertEquals(item(7, 3001), fixture.menu.getItem(17));
        }
    }

    @Test
    void acknowledgedPickupKeepsThePredictedItemIdentityAfterChestRebind() {
        try (var fixture = new Fixture(false)) {
            fixture.menu.rebindBedrockId((byte) 7);
            fixture.requests.setPredictingClick(true);
            fixture.menu.setServerItem(9, BedrockItem.empty());
            fixture.requests.setPredictingClick(false);
            fixture.respond(List.of(ack(ContainerEnumName.LevelEntityContainer, 9, 2, 3001),
                    ack(ContainerEnumName.CursorContainer, 0, 2, 3002)));

            assertEquals(item(2, 3001), fixture.menu.getItem(9));
            assertEquals(item(2, 3002), fixture.inventory.getHudContainer().getItem(0));
        }
    }

    @Test
    void staleMenuResponsesCannotReplaceReusedMenusEvenWhenTheSameObjectReopens() {
        for (final boolean authored : new boolean[] {false, true}) {
            for (final boolean rejected : new boolean[] {false, true}) {
                for (final boolean sameObject : new boolean[] {false, true}) {
                    try (var fixture = new Fixture(authored)) {
                        fixture.inventory.setCurrentContainerClosed(false);
                        final var reopened = sameObject ? fixture.menu : new ChestContainer(fixture.user, (byte) 6, null, null, 27);
                        fixture.inventory.setCurrentContainer(reopened);
                        fixture.requests.setPredictingClick(true);
                        reopened.setItem(9, item(8, 3003));
                        fixture.requests.setPredictingClick(false);
                        if (rejected) {
                            fixture.requests.setPredictingClick(true);
                            fixture.requests.restoreRejectedRequest(fixture.requests.getRequest(fixture.requestId));
                            fixture.requests.setPredictingClick(false);
                        } else {
                            fixture.respond(List.of(ack(ContainerEnumName.LevelEntityContainer, 9, 3, 1008)));
                        }
                        assertEquals(8, reopened.getItem(9).amount());
                        assertEquals(3003, reopened.getItem(9).netId());
                        assertTrue(fixture.inventory.getInventoryContainer().getItem(0).isEmpty());
                    }
                }
            }
        }
    }

    @Test
    void screenChangesPreserveNewHudCellsWhileReconcilingPermanentInventoryAndCursor() {
        for (final var policy : InventoryRequestStorage.ResponsePolicy.values()) {
            for (final boolean rejected : new boolean[] {false, true}) {
                for (final boolean workstationOpen : new boolean[] {false, true}) {
                    final UserConnection user = mock(UserConnection.class);
                    final var inventory = new InventoryTracker(user);
                    final var requests = new InventoryRequestTracker(user);
                    when(user.get(InventoryTracker.class)).thenReturn(inventory);
                    when(user.get(InventoryRequestTracker.class)).thenReturn(requests);
                    when(user.get(CraftingDataTracker.class)).thenReturn(mock(CraftingDataTracker.class));
                    requests.setPredictingClick(true);
                    final var table = new CraftingTableContainer(user, (byte) 6, null, null);
                    if (workstationOpen) {
                        inventory.setCurrentContainer(table);
                    }
                    table.setItem(32, item(4, 1008));
                    final var request = new InventoryRequestStorage(new ItemStackRequestInfo(-3, List.of(), List.of(),
                            TextProcessingEventOrigin.unknown), 0, inventory.getHudContainer().copy(),
                            workstationOpen ? List.of(table.copy()) : List.of(), policy);
                    table.setItem(32, item(2, 1008));
                    inventory.getHudContainer().setItem(0, item(2, 5001));
                    request.capturePrediction(inventory);
                    inventory.setCurrentContainerClosed(false);
                    inventory.setCurrentContainer(new EnchantmentContainer(user, (byte) 6, null, null));
                    if (!workstationOpen) {
                        inventory.setCurrentContainerClosed(false);
                    }
                    inventory.getHudContainer().setItem(32, item(8, 3003));
                    inventory.getHudContainer().setItem(50, item(1, 3004));
                    inventory.getInventoryContainer().setItem(0, item(8, 3005));
                    if (rejected) {
                        requests.restoreRejectedRequest(request);
                        assertTrue(inventory.getHudContainer().getItem(0).isEmpty());
                        assertEquals(8, inventory.getInventoryContainer().getItem(0).amount());
                    } else {
                        requests.applySuccessfulResponse(new ItemStackResponseInfo(ItemStackNetResult.Success, -3, List.of(
                                ack(ContainerEnumName.CraftingInputContainer, 32, 2, 1008),
                                ack(ContainerEnumName.CreatedOutputContainer, 50, 0, 0),
                                ack(ContainerEnumName.CursorContainer, 0, 1, 5001),
                                ack(ContainerEnumName.CombinedHotbarAndInventoryContainer, 0, 6, 3005))), request);
                        assertEquals(1, inventory.getHudContainer().getItem(0).amount());
                        assertEquals(5001, inventory.getHudContainer().getItem(0).netId());
                        assertEquals(6, inventory.getInventoryContainer().getItem(0).amount());
                        assertEquals(3005, inventory.getInventoryContainer().getItem(0).netId());
                    }
                    assertEquals(8, inventory.getHudContainer().getItem(32).amount());
                    assertEquals(3003, inventory.getHudContainer().getItem(32).netId());
                    assertEquals(1, inventory.getHudContainer().getItem(50).amount());
                    assertEquals(3004, inventory.getHudContainer().getItem(50).netId());
                }
            }
        }
    }

    private static ItemStackResponseContainerInfo ack(final ContainerEnumName name, final int slot, final int count, final int networkId) {
        return new ItemStackResponseContainerInfo(new FullContainerName(name, null),
                List.of(new ItemStackResponseSlotInfo((byte) slot, (byte) slot, (byte) count, networkId, "", null, 0)));
    }

    private static BedrockItem item(final int count, final int networkId) {
        final var item = new BedrockItem(1);
        item.setAmount(count);
        item.setNetId(networkId);
        return item;
    }

    private static final class Fixture implements AutoCloseable {

        private final UserConnection user = mock(UserConnection.class);
        private final InventoryTracker inventory = new InventoryTracker(this.user);
        private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
        private final ChestContainer menu = new ChestContainer(this.user, (byte) 6, null, null, 27);
        private final MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class);
        private int requestId;

        private Fixture() {
            this(true);
        }

        private Fixture(final boolean authored) {
            final Map<Class<?>, Object> stores = new HashMap<>();
            final var game = mock(GameSessionStorage.class);
            final var items = mock(ItemRewriter.class);
            stores.put(InventoryTracker.class, this.inventory);
            stores.put(InventoryRequestTracker.class, this.requests);
            stores.put(GameSessionStorage.class, game);
            stores.put(ItemRewriter.class, items);
            stores.put(InventoryTransactionRewriter.class, new InventoryTransactionRewriter(this.user));
            when(items.newItemType()).thenReturn(new NetworkItemStackDescriptorType(0, true, NetworkItemStackFixtures.CONTEXT));
            stores.put(CraftingDataTracker.class, mock(CraftingDataTracker.class));
            ConnectionFixtures.bindStorage(this.user, stores);
            when(game.isInventoryServerAuthoritative()).thenReturn(true);
            when(items.maxStackSize(any())).thenReturn(64);
            this.inventory.setCurrentContainer(this.menu);
            this.requests.setPredictingClick(true);
            this.menu.setItem(9, item(4, 1008));
            this.menu.setItem(17, item(6, 1009));
            if (authored) {
                this.inventory.getHudContainer().setItem(0, item(4, 5001));
            }
            this.requests.setPredictingClick(false);
            this.packets.when(() -> PacketFactory.sendBedrockInventoryRequest(eq(this.user), any())).thenAnswer(call -> {
                final ItemStackRequestInfo[] sent = call.getArgument(1);
                assertEquals(1, sent.length);
                this.requestId = sent[0].requestId();
                this.requests.getRequest(this.requestId).capturePrediction(this.inventory);
                return null;
            });
            if (authored) {
                final var session = new NativeContainerActionSession(new NativeContainerAutoPlacement.Binding(
                        this.menu, this.inventory.currentContainerGeneration(), 8), 6, () -> Set.of(9));
                assertTrue(session.autoPlaceOne(this.user, 6, 8, 0, 9));
                assertEquals(3, this.menu.getItem(9).amount());
                assertEquals(1, this.inventory.getInventoryContainer().getItem(0).amount());
            } else {
                assertTrue(this.menu.handleClick(0, (short) 9, (byte) 1, ContainerInput.PICKUP));
                assertEquals(2, this.menu.getItem(9).amount());
                assertEquals(2, this.inventory.getHudContainer().getItem(0).amount());
            }
        }

        private Set<Container> respond(final List<ItemStackResponseContainerInfo> containers) {
            this.requests.setPredictingClick(true);
            try {
                return this.requests.applySuccessfulResponse(new ItemStackResponseInfo(ItemStackNetResult.Success,
                        this.requestId, containers), this.requests.getRequest(this.requestId));
            } finally {
                this.requests.setPredictingClick(false);
            }
        }

        @Override
        public void close() {
            this.packets.close();
        }

    }

}
