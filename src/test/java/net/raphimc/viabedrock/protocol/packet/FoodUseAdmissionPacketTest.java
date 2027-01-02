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

import com.google.common.collect.ImmutableBiMap;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Difficulty;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.InteractionHand;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.ItemAirUseProperties;
import net.raphimc.viabedrock.protocol.model.ItemFoodProperties;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.rewriter.InventoryTransactionRewriter;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerInputStorage;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FoodUseAdmissionPacketTest {

    @ParameterizedTest
    @EnumSource(InteractionHand.class)
    void sendsRefusedFoodWithoutStartingUseAndKeepsOffhandResynchronization(final InteractionHand hand) throws Exception {
        final Map<Class<?>, Object> stores = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get") ? stores.get(args[0]) : null);
        final EntityTracker entities = new EntityTracker(user);
        stores.put(EntityTracker.class, entities);
        final var player = entities.addEntity(new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0)), false);
        stores.put(InventoryRequestTracker.class, new InventoryRequestTracker(user) {
            @Override
            public boolean isPredictingClick() {
                return true;
            }
        });
        final var inventory = new InventoryTracker(user);
        stores.put(InventoryTracker.class, inventory);
        stores.put(PlayerInputStorage.class, new PlayerInputStorage(user));
        final var held = new BedrockItem(261);
        held.setAmount(8);
        inventory.getInventoryContainer().setItem(0, held);
        inventory.getOffhandContainer().setItem(0, held);
        final var items = mock(ItemRewriter.class);
        when(items.getItems()).thenReturn(hand == InteractionHand.MAIN_HAND ? ImmutableBiMap.of("minecraft:bread", 261) : ImmutableBiMap.of());
        when(items.foodProperties(held)).thenReturn(new ItemFoodProperties(true, false, false, 0, 0F, "none"));
        stores.put(ItemRewriter.class, items);
        final var transactions = new InventoryTransactionRewriter(user);
        stores.put(InventoryTransactionRewriter.class, transactions);
        final var input = Unpooled.buffer();
        try (var packets = mockStatic(PacketFactory.class)) {
            Types.VAR_INT.writePrimitive(input, hand.ordinal());
            Types.VAR_INT.writePrimitive(input, 1);
            input.writeFloat(0F).writeFloat(0F);
            final var packet = new PacketWrapperImpl(ServerboundPackets26_3.USE_ITEM, input, user);
            new TestProtocol().translate(packet);
            assertEquals(hand == InteractionHand.OFF_HAND, packet.isCancelled());
            if (hand == InteractionHand.MAIN_HAND) {
                final var transaction = packet.get(transactions.getInventoryTransactionType(), 0);
                final var use = assertInstanceOf(InventoryTransactionData.UseItemTransactionData.class, transaction.transactionData());
                assertEquals(261, use.itemInHand().identifier());
                assertEquals(8, use.itemInHand().amount());
                assertEquals(0, use.hotbarSlot());
                assertEquals(0, transaction.legacyRequestId());
                assertTrue(transaction.actions() == null || transaction.actions().isEmpty());
            }
            assertFalse(input.isReadable());
            assertTrue(player.authInputData().isEmpty());
            assertEquals(8, held.amount());
            if (hand == InteractionHand.OFF_HAND) {
                packets.verify(() -> PacketFactory.sendJavaContainerSetContent(user, inventory.getInventoryContainer()));
            } else {
                packets.verifyNoInteractions();
            }
        } finally {
            input.release();
        }
    }

    @Test
    void confirmedDifficultyAndComponentUseAdmitFoodWithoutConsumingInventory() throws Exception {
        final var fixture = foodFixture();
        try (var packets = mockStatic(PacketFactory.class)) {
            final Difficulty[] difficulties = {Difficulty.Normal, Difficulty.Peaceful, Difficulty.Normal, Difficulty.Normal};
            for (int index = 0; index < difficulties.length; index++) {
                final Difficulty difficulty = difficulties[index];
                final boolean useModifiers = index == 3;
                fixture.entities.getClientPlayer().authInputData().clear();
                // Each attempt is a fresh use; a start during an unfinished server use waits for its completion.
                fixture.entities.getClientPlayer().foodUseFeed().stop();
                when(fixture.items.foodProperties(fixture.held)).thenReturn(new ItemFoodProperties(true, false, useModifiers, 0, 0F, "none"));
                final var update = Unpooled.buffer();
                final var input = Unpooled.buffer();
                try {
                    BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(update, difficulty.getValue());
                    fixture.protocol.clientbound(new PacketWrapperImpl(ClientboundBedrockPackets.SET_DIFFICULTY, update, fixture.user));
                    Types.VAR_INT.writePrimitive(input, InteractionHand.MAIN_HAND.ordinal());
                    Types.VAR_INT.writePrimitive(input, 1);
                    input.writeFloat(0F).writeFloat(0F);
                    final var packet = new PacketWrapperImpl(ServerboundPackets26_3.USE_ITEM, input, fixture.user);
                    fixture.protocol.translate(packet);
                    assertFalse(packet.isCancelled());
                    if (!packet.isCancelled()) {
                        final var transaction = packet.get(fixture.transactions.getInventoryTransactionType(), 0);
                        final var use = assertInstanceOf(InventoryTransactionData.UseItemTransactionData.class, transaction.transactionData());
                        assertEquals(8, use.itemInHand().amount());
                    }
                    assertEquals(8, fixture.held.amount());
                    assertEquals(difficulty == Difficulty.Peaceful || useModifiers, fixture.entities.getClientPlayer().authInputData().contains(PlayerAuthInputData.StartUsingItem));
                    assertFalse(input.isReadable());
                } finally {
                    update.release();
                    input.release();
                }
            }
            packets.verifyNoInteractions();
        }
    }

    @Test
    void freshFoodUseBeforeTheNextInputTickSupersedesTheQueuedRestart() throws Exception {
        final var fixture = foodFixture();
        final var player = fixture.entities.getClientPlayer();
        fixture.user.get(GameSessionStorage.class).setDifficulty(Difficulty.Peaceful);
        final var feed = player.foodUseFeed();
        feed.start(fixture.held.identifier() << 16);
        try (var packets = mockStatic(PacketFactory.class)) {
            assertFalse(fixture.use(1));
            assertFalse(feed.complete(fixture.held.identifier()));

            assertTrue(fixture.use(2));
            assertTrue(player.authInputData().contains(PlayerAuthInputData.StartUsingItem));
            assertNull(feed.takeQueuedRestart());
            assertTrue(feed.complete(fixture.held.identifier()));
            packets.verifyNoInteractions();
        }
    }

    @Test
    void eatingUsesTheServerHungerMaximumEvenWhenTheDefaultIsLower() throws Exception {
        try (var packets = mockStatic(PacketFactory.class)) {
            for (int current : new int[]{20, 25, 30}) {
                final var fixture = foodFixture();
                final var player = fixture.entities.getClientPlayer();
                fixture.user.get(GameSessionStorage.class).setDifficulty(Difficulty.Normal);
                final var hunger = new EntityAttribute("minecraft:player.hunger", current, 0, 30, 20, 0, 20, new EntityAttribute.Modifier[0]);
                player.attributes().put(hunger.name(), hunger);
                assertTrue(fixture.use(1));
                assertEquals(current < 30, player.authInputData().contains(PlayerAuthInputData.StartUsingItem));
                assertEquals(8, fixture.held.amount());
            }
        }
    }

    @Test
    void queuedUseStopsWhenPeacefulEndsAtFullHunger() throws Exception {
        final var fixture = foodFixture();
        final var player = fixture.entities.getClientPlayer();
        final var session = fixture.user.get(GameSessionStorage.class);
        session.setDifficulty(Difficulty.Peaceful);
        player.foodUseFeed().start(fixture.held.identifier() << 16);
        try (var packets = mockStatic(PacketFactory.class)) {
            assertFalse(fixture.use(2));
            assertFalse(player.foodUseFeed().complete(fixture.held.identifier()));
            session.setDifficulty(Difficulty.Normal);
            final Runnable restart = player.foodUseFeed().takeQueuedRestart();
            assertNotNull(restart);
            restart.run();
            assertFalse(player.foodUseFeed().active());
            assertFalse(player.authInputData().contains(PlayerAuthInputData.StartUsingItem));
            packets.verifyNoInteractions();
        }
    }

    @Test
    void milkAndPotionsFinishAfterSevenFeedEventsWithoutServerCompletion() throws Exception {
        checkDrink("minecraft:milk_bucket", 32, 0);
        checkDrink("minecraft:potion", 32, 21);
    }

    @Test
    void honeyWaitsUntilTheSixteenthInputTickBeforeSendingFeed() throws Exception {
        checkDrink("minecraft:honey_bottle", 40, 0);
    }

    @Test
    void aLatePotionCompletionResumesFeedingOnlyAfterTheServerRestartsUse() {
        final var fixture = foodFixture();
        final var player = fixture.entities.getClientPlayer();
        final var feed = player.foodUseFeed();
        final int data = fixture.held.identifier() << 16;
        final var using = new EntityData(0, EntityDataTypesBedrock.LONG, 1L << ActorFlags.USINGITEM.getValue());
        for (final boolean release : new boolean[]{false, true}) {
            player.entityData().put(ActorDataIds.RESERVED_0, using);
            feed.startTimedUse(data, 32, false);
            for (int tick = 0; tick < 32; tick++) {
                InteractionPackets.tickFoodUse(player);
            }
            feed.startTimedUse(data, 32, false);
            InteractionPackets.tickFoodUse(player);
            InteractionPackets.tickFoodUse(player);
            assertTrue(feed.complete(fixture.held.identifier()));
            player.entityData().put(ActorDataIds.RESERVED_0, new EntityData(0, EntityDataTypesBedrock.LONG, 0L));
            assertNull(InteractionPackets.tickFoodUse(player));
            if (release) {
                feed.release();
            }
            player.entityData().put(ActorDataIds.RESERVED_0, using);
            for (int tick = 1; tick < 8; tick++) {
                assertNull(InteractionPackets.tickFoodUse(player));
            }
            assertEquals(release ? null : Integer.valueOf(data), InteractionPackets.tickFoodUse(player));
            feed.stop();
        }
    }

    @Test
    void replacingTheDrinkStopsFeedingEvenIfTheOriginalReturnsBeforeTheNextEvent() {
        final var fixture = foodFixture();
        final var player = fixture.entities.getClientPlayer();
        final var inventory = fixture.user.get(InventoryTracker.class).getInventoryContainer();
        final int data = fixture.held.identifier() << 16;
        final var otherVariant = fixture.held.copy();
        otherVariant.setData(21);
        for (final var replacement : List.of(new BedrockItem(2), otherVariant, BedrockItem.empty())) {
            player.foodUseFeed().startTimedUse(data, 32, false);
            for (int tick = 1; tick < 8; tick++) {
                InteractionPackets.tickFoodUse(player);
            }
            assertEquals(data, InteractionPackets.tickFoodUse(player));
            inventory.setItem(0, replacement);
            InteractionPackets.tickFoodUse(player);
            inventory.setItem(0, fixture.held);
            for (int tick = 10; tick <= 16; tick++) {
                assertNull(InteractionPackets.tickFoodUse(player));
            }
        }
    }

    @Test
    void componentFoodCountsBackFromItsFinalInputEvenForShortOrUnevenDurations() throws Exception {
        final var fixture = foodFixture();
        when(fixture.items.itemIdentifier(fixture.held)).thenReturn("sample:tea");
        when(fixture.items.foodProperties(fixture.held)).thenReturn(new ItemFoodProperties(true, true, true, 1, .1F, "drink"));
        for (final int duration : List.of(5, 43)) {
            when(fixture.items.useDurationTicks("sample:tea")).thenReturn(duration);
            final var player = fixture.entities.getClientPlayer();
            try (var packets = mockStatic(PacketFactory.class)) {
                assertTrue(fixture.use(1));
            }
            final List<Integer> ticks = new ArrayList<>();
            for (int tick = 1; tick <= duration + 8; tick++) {
                if (InteractionPackets.tickFoodUse(player) != null) {
                    ticks.add(tick);
                }
            }
            assertEquals(duration == 5 ? List.of(1, 5) : List.of(19, 23, 27, 31, 35, 39, 43), ticks);
            player.foodUseFeed().stop();
        }
    }

    private static void checkDrink(final String identifier, final int duration, final int aux) throws Exception {
        final var fixture = foodFixture();
        fixture.held.setData(aux);
        final var registry = mock(ItemRegistry.class);
        when(fixture.items.getItemRegistry()).thenReturn(registry);
        when(fixture.items.itemIdentifier(fixture.held)).thenReturn(identifier);
        when(registry.airUseProperties(fixture.held)).thenReturn(new ItemAirUseProperties(false, true, false, duration, null));
        when(fixture.items.foodProperties(fixture.held)).thenReturn(duration == 40
                ? new ItemFoodProperties(true, true, false, 6, 0F, "drink") : ItemFoodProperties.NONE);
        try (var packets = mockStatic(PacketFactory.class)) {
            assertTrue(fixture.use(1));
        }
        final var feed = fixture.entities.getClientPlayer().foodUseFeed();
        final List<Integer> ticks = new ArrayList<>();
        for (int tick = 1; tick <= duration + 8; tick++) {
            final Integer event = InteractionPackets.tickFoodUse(fixture.entities.getClientPlayer());
            if (event != null) {
                assertEquals(fixture.held.identifier() << 16 | aux, event);
                ticks.add(tick);
            }
        }
        assertEquals(duration == 40, feed.active());
        assertEquals(duration == 40 ? List.of(16, 20, 24, 28, 32, 36, 40) : List.of(8, 12, 16, 20, 24, 28, 32), ticks);
    }

    private static FoodFixture foodFixture() {
        final Map<Class<?>, Object> stores = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get") ? stores.get(args[0]) : null);
        final var session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        stores.put(GameSessionStorage.class, session);
        final var entities = new EntityTracker(user);
        stores.put(EntityTracker.class, entities);
        entities.addEntity(new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0)), false);
        final var requests = new InventoryRequestTracker(user);
        requests.setPredictingClick(true);
        stores.put(InventoryRequestTracker.class, requests);
        final var inventory = new InventoryTracker(user);
        stores.put(InventoryTracker.class, inventory);
        stores.put(PlayerInputStorage.class, new PlayerInputStorage(user));
        final var held = new BedrockItem(1);
        held.setAmount(8);
        inventory.getInventoryContainer().setItem(0, held);
        final var items = mock(ItemRewriter.class);
        when(items.foodProperties(held)).thenReturn(new ItemFoodProperties(true, false, false, 0, 0F, "none"));
        stores.put(ItemRewriter.class, items);
        final var transactions = new InventoryTransactionRewriter(user);
        stores.put(InventoryTransactionRewriter.class, transactions);
        final var protocol = new TestProtocol();
        return new FoodFixture(user, entities, held, items, transactions, protocol);
    }

    private record FoodFixture(UserConnection user, EntityTracker entities, BedrockItem held, ItemRewriter items,
                               InventoryTransactionRewriter transactions, TestProtocol protocol) {
        private boolean use(final int sequence) throws Exception {
            final var input = Unpooled.buffer();
            try {
                Types.VAR_INT.writePrimitive(input, InteractionHand.MAIN_HAND.ordinal());
                Types.VAR_INT.writePrimitive(input, sequence);
                input.writeFloat(0F).writeFloat(0F);
                final var packet = new PacketWrapperImpl(ServerboundPackets26_3.USE_ITEM, input, this.user);
                this.protocol.translate(packet);
                return !packet.isCancelled();
            } finally {
                input.release();
            }
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            InteractionPackets.register(this);
            PlayPackets.register(this);
        }

        private void clientbound(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.serverboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}
