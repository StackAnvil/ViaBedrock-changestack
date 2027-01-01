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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.container.block.FurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.StonecutterContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.inventory.ItemStackRequestResultType;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Protocol2225InventoryTest {

    @Test
    void splitDragBracketsTheTransferRequestAndPreservesDistribution() {
        try (var fixture = new Fixture()) {
            final var container = fixture.inventory.getInventoryContainer();
            assertTrue(container.handleClick(1, (short) -999, (byte) 0, ContainerInput.QUICK_CRAFT));
            assertTrue(container.handleClick(1, (short) 9, (byte) 1, ContainerInput.QUICK_CRAFT));
            assertTrue(container.handleClick(1, (short) 10, (byte) 1, ContainerInput.QUICK_CRAFT));
            assertTrue(container.handleClick(1, (short) -999, (byte) 2, ContainerInput.QUICK_CRAFT));
            assertEquals(List.of("drag:0", "request", "drag:1"), fixture.events);
            assertEquals(2, container.getItem(9).amount());
            assertEquals(2, container.getItem(10).amount());
            assertEquals(1, fixture.inventory.getHudContainer().getItem(0).amount());
        }
    }

    @Test
    void screenRetirementAndInvalidDragPhasesStopExactlyOnce() {
        try (var fixture = new Fixture()) {
            final var container = fixture.inventory.getInventoryContainer();
            container.handleClick(1, (short) -999, (byte) 0, ContainerInput.QUICK_CRAFT);
            fixture.requests.clearQueuedScreenInteractions();
            fixture.requests.clearQueuedScreenInteractions();
            assertFalse(container.handleClick(1, (short) -999, (byte) 2, ContainerInput.QUICK_CRAFT));
            assertEquals(List.of("drag:0", "drag:1"), fixture.events);
            container.handleClick(1, (short) -999, (byte) 0, ContainerInput.QUICK_CRAFT);
            assertFalse(container.handleClick(1, (short) -1, (byte) 8, ContainerInput.QUICK_CRAFT));
            assertEquals(List.of("drag:0", "drag:1", "drag:0", "drag:1"), fixture.events);
        }
    }

    @Test
    void failedTransferStillEndsTheDrag() {
        try (var fixture = new Fixture()) {
            final var container = fixture.inventory.getInventoryContainer();
            container.handleClick(1, (short) -999, (byte) 0, ContainerInput.QUICK_CRAFT);
            container.handleClick(1, (short) 9, (byte) 1, ContainerInput.QUICK_CRAFT);
            container.handleClick(1, (short) 10, (byte) 1, ContainerInput.QUICK_CRAFT);
            fixture.failRequest = true;
            assertThrows(IllegalStateException.class,
                    () -> container.handleClick(1, (short) -999, (byte) 2, ContainerInput.QUICK_CRAFT));
            assertEquals(List.of("drag:0", "request", "drag:1"), fixture.events);
        }
    }

    @Test
    void rejectedCursorPlacementEndsTheDragWithoutMovingItems() {
        try (var fixture = new Fixture()) {
            final var furnace = new FurnaceContainer(fixture.user, (byte) 2, null, null);
            fixture.inventory.setCurrentContainer(furnace);
            assertFalse(furnace.handleClick(1, (short) 2, (byte) 0, ContainerInput.PICKUP));
            assertEquals(List.of("drag:0", "drag:1"), fixture.events);
            assertEquals(5, fixture.inventory.getHudContainer().getItem(0).amount());
            assertTrue(furnace.getItem(2).isEmpty());
        }
    }

    @Test
    void aCursorPressSpansTheSwapUntilTheMatchingMouseRelease() {
        try (var fixture = new Fixture()) {
            final var inventory = fixture.inventory.getInventoryContainer();
            fixture.inventory.setCurrentContainer(inventory);
            final var other = Fixture.item(2, 4);
            other.setNetId(20);
            inventory.setItem(9, other);
            fixture.inventory.cursorPress(inventory.javaContainerId(), true);
            assertEquals(List.of("drag:0"), fixture.events);
            assertTrue(inventory.handleClick(1, (short) 9, (byte) 0, ContainerInput.PICKUP));
            fixture.inventory.cursorPress((byte) 47, false);
            assertEquals(List.of("drag:0", "request"), fixture.events);
            fixture.inventory.cursorPress(inventory.javaContainerId(), false);
            assertEquals(List.of("drag:0", "request", "drag:1"), fixture.events);
        }
    }

    @Test
    void closingAfterRejectedPlacementEndsThePressEvenWithoutMouseUp() {
        try (var fixture = new Fixture()) {
            final var furnace = new FurnaceContainer(fixture.user, (byte) 2, null, null);
            fixture.inventory.setCurrentContainer(furnace);
            fixture.inventory.cursorPress(furnace.javaContainerId(), true);
            assertFalse(furnace.handleClick(1, (short) 2, (byte) 0, ContainerInput.PICKUP));
            assertEquals(List.of("drag:0"), fixture.events);
            fixture.inventory.setCurrentContainerClosed(false);
            fixture.inventory.cursorPress(furnace.javaContainerId(), false);
            assertEquals(List.of("drag:0", "drag:1"), fixture.events);
        }
    }

    @Test
    void cursorSwapBracketsTheRequestWithoutChangingItsAction() {
        try (var fixture = new Fixture()) {
            final var inventory = fixture.inventory.getInventoryContainer();
            final var other = Fixture.item(2, 4);
            other.setNetId(20);
            inventory.setItem(9, other);
            assertTrue(inventory.handleClick(1, (short) 9, (byte) 0, ContainerInput.PICKUP));
            assertEquals(List.of("drag:0", "request", "drag:1"), fixture.events);
            assertEquals(2, fixture.inventory.getHudContainer().getItem(0).identifier());
            assertEquals(1, inventory.getItem(9).identifier());
        }
    }

    @Test
    void movingStacksBetweenCursorAndHotbarNamesTheHotbarContainer() {
        try (var fixture = new Fixture()) {
            fixture.inventory.getHudContainer().setItem(0, BedrockItem.empty());
            final var inventory = fixture.inventory.getInventoryContainer();
            // Hotbar slot 1: the selected slot 0 would also send held-item updates.
            inventory.setItem(1, Fixture.item(1, 4));
            assertTrue(inventory.handleClick(1, (short) 37, (byte) 0, ContainerInput.PICKUP));
            final var hotbarTake = (ItemStackRequestAction.TakeAction) fixture.requestsSent.getLast().actions().getFirst();
            assertEquals(ContainerEnumName.HotbarContainer, hotbarTake.source().container().name());
            assertEquals(1, hotbarTake.source().slot());
            fixture.requests.removeRequest(fixture.requestsSent.getLast().requestId());
            assertTrue(inventory.handleClick(1, (short) 38, (byte) 0, ContainerInput.PICKUP));
            assertEquals(List.of("request", "drag:0", "request", "drag:1"), fixture.events);
            final var hotbarPlace = (ItemStackRequestAction.PlaceAction) fixture.requestsSent.getLast().actions().getFirst();
            assertEquals(ContainerEnumName.HotbarContainer, hotbarPlace.destination().container().name());
        }
    }

    @Test
    void stonecutterButtonsSendUnsignedContainerIdsAndServerSelectionsDoNotEcho() throws Exception {
        try (var fixture = new Fixture()) {
            final var stonecutter = fixture.stonecutter();
            assertTrue(stonecutter.handleButtonClick(1));
            assertEquals(12, stonecutter.getItem(50).identifier());
            final var sent = Unpooled.wrappedBuffer(fixture.sent.getFirst());
            try {
                assertEquals(354, BedrockTypes.UNSIGNED_VAR_INT.read(sent));
                assertEquals(201, sent.readUnsignedByte());
                assertEquals(1, BedrockTypes.VAR_INT.read(sent));
                assertFalse(sent.isReadable());
            } finally {
                sent.release();
            }
            assertTrue(stonecutter.handleButtonClick(1));
            assertEquals(2, fixture.sent.size());
            assertArrayEquals(fixture.sent.getFirst(), fixture.sent.getLast());
            assertFalse(stonecutter.handleButtonClick(-1));
            fixture.select(17, 201, 0);
            assertEquals(11, stonecutter.getItem(50).identifier());
            fixture.select(17, 201, -1);
            assertTrue(stonecutter.getItem(50).isEmpty());
            assertEquals(2, fixture.sent.size());
        }
    }

    @Test
    void shiftCutMergesAllSevenStoneIntoTheExistingCobblestoneStack() {
        try (var fixture = new Fixture()) {
            final var menu = fixture.stonecutter();
            menu.setItem(3, Fixture.item(1, 7));
            final var player = fixture.inventory.getInventoryContainer();
            final var stack = Fixture.item(11, 8);
            stack.setNetId(29);
            player.setItem(10, stack);
            fixture.inventory.getHudContainer().setItem(0, BedrockItem.empty());

            assertTrue(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
            assertEquals(List.of("request"), fixture.events);
            final var request = fixture.requestsSent.getFirst();
            assertEquals(new ItemStackRequestAction.CraftRecipeAction(111, 7), request.actions().getFirst());
            final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, request.actions().getLast());
            assertEquals(player.requestSlotInfo(10, 29), place.destination());
            assertEquals(7, place.count());
            assertTrue(menu.getItem(3).isEmpty());
            assertTrue(menu.getItem(50).isEmpty());
            assertTrue(player.getItem(0).isEmpty());
            assertEquals(15, player.getItem(10).amount());
        }
    }

    @Test
    void cuttingFiftyStoneIntoSlabsUsesTwoLinkedRequestsInOnePacket() {
        try (var fixture = new Fixture()) {
            final var menu = fixture.stonecutter();
            menu.setItem(3, Fixture.item(1, 50));
            assertTrue(menu.handleButtonClick(1));
            fixture.events.clear();
            fixture.inventory.getHudContainer().setItem(0, BedrockItem.empty());

            assertTrue(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
            assertEquals(List.of("request"), fixture.events);
            assertEquals(2, fixture.requestsSent.size());
            final var first = fixture.requestsSent.getFirst();
            final var second = fixture.requestsSent.getLast();
            assertEquals(new ItemStackRequestAction.CraftRecipeAction(112, 32), first.actions().getFirst());
            assertEquals(new ItemStackRequestAction.ConsumeAction(32, menu.requestSlotInfo(3, 19)), first.actions().get(1));
            assertEquals(new ItemStackRequestAction.CraftRecipeAction(112, 18), second.actions().getFirst());
            assertEquals(new ItemStackRequestAction.ConsumeAction(18, menu.requestSlotInfo(3, first.requestId())), second.actions().get(1));
            final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, second.actions().getLast());
            assertEquals(second.requestId(), place.source().stackNetworkId());
            assertEquals(36, place.count());
            final var player = fixture.inventory.getInventoryContainer();
            assertEquals(player.requestSlotInfo(1, 0), place.destination());
            assertEquals(64, player.getItem(0).amount());
            assertEquals(36, player.getItem(1).amount());
            assertTrue(menu.getItem(3).isEmpty());
        }
    }

    @Test
    void shiftCutSplitsSlabsAcrossSlotsAndRefillsThePredictedStack() {
        try (var fixture = new Fixture()) {
            final var menu = fixture.stonecutter();
            menu.setItem(3, Fixture.item(1, 50));
            assertTrue(menu.handleButtonClick(1));
            final var player = fixture.inventory.getInventoryContainer();
            final var existing = Fixture.item(12, 63);
            existing.setNetId(29);
            player.setItem(10, existing);
            fixture.inventory.getHudContainer().setItem(0, BedrockItem.empty());

            assertTrue(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
            final var first = fixture.requestsSent.getFirst();
            final var second = fixture.requestsSent.getLast();
            final var merge = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, first.actions().get(2));
            assertEquals(1, merge.count());
            assertEquals(player.requestSlotInfo(10, 29), merge.destination());
            final var refill = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, second.actions().get(2));
            assertEquals(1, refill.count());
            assertEquals(player.requestSlotInfo(0, first.requestId()), refill.destination());
            assertEquals(64, player.getItem(10).amount());
            assertEquals(64, player.getItem(0).amount());
            assertEquals(35, player.getItem(1).amount());
        }
    }

    @Test
    void shiftCutLeavesUnspentStoneWhenOnlyOnePairOfSlabsFits() {
        try (var fixture = new Fixture()) {
            final var menu = fixture.stonecutter();
            assertTrue(menu.handleButtonClick(1));
            final var player = fixture.inventory.getInventoryContainer();
            fixture.requests.setPredictingClick(true);
            try {
                for (int slot = 0; slot < player.size(); slot++) {
                    player.setItem(slot, Fixture.item(12, slot == 1 ? 61 : 64));
                }
            } finally {
                fixture.requests.setPredictingClick(false);
            }
            fixture.inventory.getHudContainer().setItem(0, BedrockItem.empty());

            assertTrue(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
            assertEquals(3, menu.getItem(3).amount());
            assertEquals(2, menu.getItem(50).amount());
            assertEquals(63, player.getItem(1).amount());
            assertEquals(1, fixture.requestsSent.size());
        }
    }

    @Test
    void cuttingOntoTheCursorKeepsAnExistingStackAndRefusesAnIncompleteCraft() {
        try (var fixture = new Fixture()) {
            final var menu = fixture.stonecutter();
            assertTrue(menu.handleButtonClick(1));
            final var hud = fixture.inventory.getHudContainer();
            hud.setItem(0, Fixture.item(12, 63));
            assertFalse(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.PICKUP));
            assertFalse(menu.canTakeItem(50, 1));
            assertTrue(fixture.requestsSent.isEmpty());
            assertEquals(4, menu.getItem(3).amount());
            hud.setItem(0, Fixture.item(12, 2));
            assertTrue(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.PICKUP));
            final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, fixture.requestsSent.getFirst().actions().getLast());
            assertEquals(hud.requestSlotInfo(0, 19), take.destination());
            assertEquals(2, take.count());
            assertEquals(4, hud.getItem(0).amount());
            assertEquals(3, menu.getItem(3).amount());
        }
    }

    @Test
    void numberKeyTakesStonecutterOutputIntoTheRequestedHotbarSlot() {
        try (var fixture = new Fixture()) {
            final var menu = fixture.stonecutter();
            final var player = fixture.inventory.getInventoryContainer();
            fixture.inventory.getHudContainer().setItem(0, BedrockItem.empty());
            player.setItem(2, Fixture.item(13, 1));
            assertFalse(menu.handleClick(0, (short) 1, (byte) 2, ContainerInput.SWAP));
            assertTrue(fixture.requestsSent.isEmpty());
            assertTrue(menu.handleClick(0, (short) 1, (byte) 4, ContainerInput.SWAP));
            final var take = assertInstanceOf(ItemStackRequestAction.TakeAction.class, fixture.requestsSent.getFirst().actions().getLast());
            assertEquals(player.takeSlotInfo(4, 0), take.destination());
            assertEquals(11, player.getItem(4).identifier());
            assertTrue(fixture.inventory.getHudContainer().getItem(0).isEmpty());
        }
    }

    @Test
    void stonecutterReportsTheFirstRecipeTwiceBeforeAnInputChangeRequest() {
        try (var fixture = new Fixture()) {
            final var stonecutter = fixture.stonecutter();
            assertTrue(stonecutter.handleButtonClick(1));
            fixture.events.clear();
            assertTrue(stonecutter.handleClick(1, (short) 0, (byte) 0, ContainerInput.PICKUP));
            assertEquals(List.of("drag:0", "select:0", "select:0", "request", "drag:1"), fixture.events);
            assertTrue(stonecutter.handleButtonClick(0));
            assertEquals(List.of("drag:0", "select:0", "select:0", "request", "drag:1", "select:0"), fixture.events);
        }
    }

    @Test
    void stonecutterReportsTheFirstRecipeTwiceBeforeReturningItsInputOnClose() {
        try (var fixture = new Fixture()) {
            final var stonecutter = fixture.stonecutter();
            stonecutter.beginClose();
            assertEquals(List.of("select:0", "select:0", "request"), fixture.events);
            assertTrue(stonecutter.getItem(3).isEmpty());
            assertEquals(4, fixture.inventory.getInventoryContainer().getItem(0).amount());
        }
    }

    @Test
    void stonecutterIgnoresForeignPlayersContainersAndInvalidIndexes() throws Exception {
        try (var fixture = new Fixture()) {
            final var stonecutter = fixture.stonecutter();
            assertTrue(stonecutter.handleButtonClick(0));
            fixture.select(18, 201, 1);
            fixture.select(17, 202, 1);
            fixture.select(17, 201, Integer.MAX_VALUE);
            fixture.select(17, 201, -2);
            assertEquals(11, stonecutter.getItem(50).identifier());
            fixture.inventory.markPendingClose(stonecutter);
            fixture.select(17, 201, 1);
            assertEquals(11, stonecutter.getItem(50).identifier());
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final UserConnection user = mock(UserConnection.class);
        private final InventoryTracker inventory = new InventoryTracker(this.user);
        private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
        private final List<String> events = new ArrayList<>();
        private final List<byte[]> sent = new ArrayList<>();
        private final List<ItemStackRequestInfo> requestsSent = new ArrayList<>();
        private final MockedStatic<PacketWrapper> wrappers = mockStatic(PacketWrapper.class);
        private final MockedStatic<PacketFactory> packets = mockStatic(PacketFactory.class);
        private boolean failRequest;

        private Fixture() {
            when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
            when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
            final var rewriter = mock(ItemRewriter.class);
            when(this.user.get(ItemRewriter.class)).thenReturn(rewriter);
            when(rewriter.maxStackSize(any())).thenReturn(64);
            when(rewriter.stackRequestResultType()).thenReturn(new ItemStackRequestResultType(id -> "minecraft:stone", 0));
            this.inventory.getHudContainer().setItem(0, item(1, 5));
            this.wrappers.when(() -> PacketWrapper.create(any(PacketType.class), eq(this.user))).thenAnswer(invocation -> {
                final var wrapper = spy(new PacketWrapperImpl(invocation.getArgument(0, PacketType.class), null, this.user));
                doAnswer(send -> {
                    if (wrapper.getPacketType() != ServerboundBedrockPackets.CURSOR_ITEM_DRAG
                            && wrapper.getPacketType() != ServerboundBedrockPackets.STONECUTTER_SET_RECIPE) {
                        return null;
                    }
                    final var buffer = Unpooled.buffer();
                    try {
                        wrapper.writeToBuffer(buffer);
                        final byte[] bytes = new byte[buffer.readableBytes()];
                        buffer.getBytes(0, bytes);
                        this.sent.add(bytes);
                        if (wrapper.getPacketType() == ServerboundBedrockPackets.CURSOR_ITEM_DRAG) {
                            assertEquals(358, BedrockTypes.UNSIGNED_VAR_INT.read(buffer));
                            this.events.add("drag:" + buffer.readUnsignedByte());
                            assertFalse(buffer.isReadable());
                        } else if (wrapper.getPacketType() == ServerboundBedrockPackets.STONECUTTER_SET_RECIPE) {
                            BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
                            buffer.readUnsignedByte();
                            this.events.add("select:" + BedrockTypes.VAR_INT.read(buffer));
                        }
                    } finally {
                        buffer.release();
                    }
                    return null;
                }).when(wrapper).sendToServer(BedrockProtocol.class);
                return wrapper;
            });
            this.packets.when(() -> PacketFactory.sendBedrockCursorItemDrag(eq(this.user), anyBoolean())).thenCallRealMethod();
            this.packets.when(() -> PacketFactory.sendBedrockStonecutterSelection(eq(this.user), anyByte(), anyInt())).thenCallRealMethod();
            this.packets.when(() -> PacketFactory.sendBedrockInventoryRequest(eq(this.user), any(ItemStackRequestInfo[].class)))
                    .thenAnswer(invocation -> {
                        invocation.callRealMethod();
                        this.requestsSent.addAll(List.of(invocation.getArgument(1, ItemStackRequestInfo[].class)));
                        this.events.add("request");
                        if (this.failRequest) {
                            throw new IllegalStateException();
                        }
                        return null;
                    });
        }

        private StonecutterContainer stonecutter() {
            final var entities = mock(EntityTracker.class);
            final var player = mock(ClientPlayerEntity.class);
            when(this.user.get(EntityTracker.class)).thenReturn(entities);
            when(entities.getClientPlayer()).thenReturn(player);
            when(player.uniqueId()).thenReturn(17L);
            final var recipes = mock(CraftingDataTracker.class);
            when(this.user.get(CraftingDataTracker.class)).thenReturn(recipes);
            final var ingredient = mock(ItemDescriptor.class);
            when(ingredient.matchesItem(eq(this.user), any())).thenReturn(true);
            when(ingredient.amount()).thenReturn(1);
            when(this.user.get(ItemRewriter.class).canMerge(any(), any())).thenAnswer(invocation ->
                    !invocation.getArgument(0, BedrockItem.class).isDifferent(invocation.getArgument(1)));
            final List<CraftingDataStorage> available = new ArrayList<>();
            for (final int id : new int[]{11, 12}) {
                final var data = mock(CraftingDataStorage.class);
                when(data.networkId()).thenReturn(id + 100);
                when(data.recipe()).thenReturn(new ShapelessRecipe("recipe" + id, UUID.randomUUID(), "stonecutter", 0,
                        List.of(ingredient), List.of(item(id, id == 12 ? 2 : 1))));
                available.add(data);
            }
            when(recipes.getCraftingDataList()).thenReturn(available);
            final var container = new StonecutterContainer(this.user, (byte) 201, null, null);
            container.setItem(3, item(1, 4));
            this.inventory.setCurrentContainer(container);
            return container;
        }

        private void select(final long player, final int container, final int recipe) throws Exception {
            final var buffer = Unpooled.buffer();
            try {
                BedrockTypes.VAR_LONG.write(buffer, player);
                buffer.writeByte(container);
                BedrockTypes.VAR_INT.write(buffer, recipe);
                final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.STONECUTTER_SET_RECIPE, buffer, this.user);
                InventoryPackets.handleStonecutterSelection(wrapper);
                assertTrue(wrapper.isCancelled());
                assertFalse(buffer.isReadable());
            } finally {
                buffer.release();
            }
        }

        private static BedrockItem item(final int id, final int amount) {
            final var item = new BedrockItem(id);
            item.setAmount(amount);
            item.setNetId(19);
            return item;
        }

        @Override
        public void close() {
            this.packets.close();
            this.wrappers.close();
        }
    }

}
