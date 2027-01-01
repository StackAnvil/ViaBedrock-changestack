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
import net.raphimc.viabedrock.api.model.BlockUsePrediction;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseActionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUsePredictedResult;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseTriggerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class BlockItemUseTransactionTest {

    @Test
    void stackedPickupFillsTheFirstVacancyOrRefreshesWhenTheServerMustDropTheBucket() {
        final var inventory = mock(InventoryTracker.class);
        final var container = mock(InventoryContainer.class);
        when(inventory.getInventoryContainer()).thenReturn(container);
        when(inventory.nextLegacyRequestId()).thenReturn(-4);
        final var items = mock(ItemRewriter.class);
        when(items.getItems()).thenReturn(Map.of("minecraft:water_bucket", 365));
        final var water = BlockState.fromString("water[liquid_depth=0]");
        final BedrockItem[] contents = BedrockItem.emptyArray(36);
        when(container.getItems()).thenReturn(contents);
        contents[0] = new BedrockItem(363, (short) 0, (byte) 3);
        for (int i = 1; i < 9; i++) {
            contents[i] = new BedrockItem(1, (short) 0, (byte) 1);
        }
        final var pickup = InteractionPackets.bucketPickup(inventory, items, water, 0, contents[0]);
        assertFalse(pickup.refreshInventory());
        assertArrayEquals(new byte[]{9, 0}, pickup.slots().getFirst().slots());
        assertEquals(9, pickup.actions().getFirst().slot());
        assertEquals(365, pickup.actions().getFirst().toItem().identifier());
        assertEquals(0, pickup.actions().getLast().slot());
        assertEquals(2, pickup.actions().getLast().toItem().amount());
        assertEquals(3, contents[0].amount());

        for (int i = 9; i < contents.length; i++) {
            contents[i] = new BedrockItem(1, (short) 0, (byte) 1);
        }
        final var drop = InteractionPackets.bucketPickup(inventory, items, water, 0, contents[0]);
        assertTrue(drop.refreshInventory());
        assertEquals(1, drop.actions().size());
        assertEquals(0, drop.actions().getFirst().slot());
        assertEquals(2, drop.remainder().amount());
    }

    @Test
    void sourcePickupReplacesOnlyTheSelectedBucketAndLeavesFlowingWaterAlone() {
        final var inventory = new InventoryTracker(mock(UserConnection.class));
        final var items = mock(ItemRewriter.class);
        when(items.getItems()).thenReturn(Map.of("minecraft:water_bucket", 365));
        final var bucket = new BedrockItem(363, (short) 0, (byte) 1);
        for (final String block : new String[]{"water[liquid_depth=2]", "lava[liquid_depth=0]", "stone"}) {
            final var ignored = InteractionPackets.bucketPickup(inventory, items, BlockState.fromString(block), 3, bucket);
            assertTrue(ignored.actions().isEmpty());
            assertEquals(0, ignored.requestId());
        }
        final var pickup = InteractionPackets.bucketPickup(inventory, items, BlockState.fromString("water[liquid_depth=0]"), 3, bucket);
        assertTrue(pickup.requestId() < -1);
        assertEquals(1, pickup.actions().size());
        final var action = pickup.actions().getFirst();
        assertEquals(3, action.slot());
        assertEquals(363, action.fromItem().identifier());
        assertEquals(365, action.toItem().identifier());
        assertEquals(1, action.toItem().amount());
    }

    @Test
    void followsUseOnWithTheNativeNonPlacementPhaseAndPredictedItemSnapshot() {
        final var item = new BedrockItem(96);
        item.setAmount(64);
        final var position = new Position3f(1, 65.62F, 3);
        final var transaction = InteractionPackets.blockItemUseTransaction(HandSlot.Mainhand, 2, item, position);
        assertTrue(transaction.actions().isEmpty());
        final var use = (InventoryTransactionData.UseItemTransactionData) transaction.transactionData();
        assertEquals(ItemUseActionType.Use, use.actionType());
        assertEquals(ItemUseTriggerType.Unknown, use.triggerType());
        assertEquals(ItemUsePredictedResult.Failure, use.predictedResult());
        assertEquals(-1, use.face());
        assertEquals(2, use.hotbarSlot());
        assertSame(item, use.itemInHand());
        assertEquals(64, use.itemInHand().amount());
        assertEquals(position, use.playerPosition());
        assertEquals(new Position3f(0, 0, 0), use.clickPosition());
    }

    @Test
    void survivalPlacementPredictsOneItemAndUsesItsRemainderInTheFollowingUsePhase() {
        final var inventory = new InventoryTracker(mock(UserConnection.class));
        final var item = new BedrockItem(96);
        item.setAmount(64);
        item.setBlockRuntimeId(123);
        final var prediction = InteractionPackets.blockPlacementPrediction(inventory, GameMode.SURVIVAL,
                BlockUsePrediction.Result.PLACED, HandSlot.Mainhand, 2, item);
        assertTrue(prediction.requestId() < -1);
        assertEquals(0, prediction.requestId() & 1);
        assertEquals(ContainerEnumName.InventoryContainer, prediction.slots().getFirst().container());
        assertArrayEquals(new byte[]{2}, prediction.slots().getFirst().slots());
        assertEquals(1, prediction.actions().size());
        assertEquals(2, prediction.actions().getFirst().slot());
        assertEquals(64, prediction.actions().getFirst().fromItem().amount());
        assertEquals(63, prediction.actions().getFirst().toItem().amount());
        final var transaction = InteractionPackets.blockItemUseTransaction(HandSlot.Mainhand, 2, prediction.remainder(), Position3f.ZERO);
        assertEquals(63, ((InventoryTransactionData.UseItemTransactionData) transaction.transactionData()).itemInHand().amount());
        assertTrue(transaction.actions().isEmpty());
        assertEquals(64, item.amount());
        final var next = InteractionPackets.blockPlacementPrediction(inventory, GameMode.SURVIVAL,
                BlockUsePrediction.Result.PLACED, HandSlot.Mainhand, 2, prediction.remainder());
        assertTrue(next.requestId() < prediction.requestId());
        assertEquals(62, next.remainder().amount());
        item.setAmount(1);
        final var last = InteractionPackets.blockPlacementPrediction(inventory, GameMode.SURVIVAL,
                BlockUsePrediction.Result.PLACED, HandSlot.Mainhand, 2, item);
        assertEquals(0, last.requestId());
        assertTrue(last.slots().isEmpty());
        assertTrue(last.remainder().isEmpty());
        assertTrue(last.actions().getFirst().toItem().isEmpty());
    }

    @Test
    void offhandPlacementDebitsOnlyTheOffhandAndKeepsTheHotbarSelectionForUse() {
        final var inventory = new InventoryTracker(mock(UserConnection.class));
        final var item = new BedrockItem(96);
        item.setAmount(5);
        item.setBlockRuntimeId(123);
        final var prediction = InteractionPackets.blockPlacementPrediction(inventory, GameMode.SURVIVAL,
                BlockUsePrediction.Result.PLACED, HandSlot.Offhand, 6, item);
        assertEquals(ContainerEnumName.OffhandContainer, prediction.slots().getFirst().container());
        assertArrayEquals(new byte[]{1}, prediction.slots().getFirst().slots());
        assertEquals(1, prediction.actions().size());
        final var debit = prediction.actions().getFirst();
        assertEquals(ContainerID.CONTAINER_ID_OFFHAND.getValue(), debit.source().containerId());
        assertEquals(0, debit.slot());
        assertEquals(4, debit.toItem().amount());
        final var transaction = InteractionPackets.blockItemUseTransaction(HandSlot.Offhand, 6,
                prediction.remainder(), Position3f.ZERO);
        final var use = (InventoryTransactionData.UseItemTransactionData) transaction.transactionData();
        assertEquals(HandSlot.Offhand, use.handSlot());
        assertEquals(6, use.hotbarSlot());
        assertEquals(4, use.itemInHand().amount());
    }

    @Test
    void creativeInteractionsFailuresAndNonBlockItemsDoNotPredictPlacementConsumption() {
        final var inventory = new InventoryTracker(mock(UserConnection.class));
        final var item = new BedrockItem(96);
        item.setAmount(64);
        item.setBlockRuntimeId(123);
        for (final var mode : new GameMode[]{GameMode.CREATIVE, GameMode.SURVIVAL}) {
            for (final var result : BlockUsePrediction.Result.values()) {
                if (mode == GameMode.SURVIVAL && result == BlockUsePrediction.Result.PLACED) {
                    continue;
                }
                final var prediction = InteractionPackets.blockPlacementPrediction(inventory, mode, result, HandSlot.Mainhand, 0, item);
                assertEquals(0, prediction.requestId());
                assertTrue(prediction.actions().isEmpty());
                assertTrue(prediction.slots().isEmpty());
                assertEquals(64, prediction.remainder().amount());
            }
        }
        item.setBlockRuntimeId(null);
        assertTrue(InteractionPackets.blockPlacementPrediction(inventory, GameMode.SURVIVAL,
                BlockUsePrediction.Result.PLACED, HandSlot.Mainhand, 0, item).actions().isEmpty());
    }

}
