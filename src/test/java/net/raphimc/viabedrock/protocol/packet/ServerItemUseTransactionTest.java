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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemReleaseActionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseActionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseClientCooldownState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseOnActorActionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUsePredictedResult;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseTriggerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.model.inventory.LegacySetItemSlotData;
import net.raphimc.viabedrock.protocol.rewriter.InventoryTransactionRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackDescriptorType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackFixtures;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ServerItemUseTransactionTest {

    @Test
    void repeatedDebitSkipsTheBatchAndConflictingCountsRequestFreshContents() throws Exception {
        final var fixture = new Fixture();
        final var inventory = fixture.inventory.getInventoryContainer();
        final var source = new InventorySource(InventorySourceType.Container_Inventory, 0, InventorySourceFlags.No_Flag);
        final var remaining = new BedrockItem(261, (short) 0, (byte) 7);
        final var debit = new InventoryActionData(source, 0, fixture.before, remaining);
        final var next = new InventoryActionData(source, 1, fixture.before, remaining);
        final var batch = new BedrockInventoryTransaction(0, List.of(), List.of(debit, next),
                ComplexInventoryTransaction_Type.NormalTransaction, new InventoryTransactionData.NormalTransactionData());
        inventory.setItem(0, remaining.copy());
        inventory.setItem(1, fixture.before.copy());
        final var refresh = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, fixture.user)).thenReturn(refresh);
            fixture.receive(batch);
            assertEquals(8, inventory.getItem(1).amount());
            verifyNoInteractions(refresh);

            inventory.setItem(0, new BedrockItem(261, (short) 0, (byte) 4));
            fixture.receive(batch);
            assertEquals(4, inventory.getItem(0).amount());
            assertEquals(8, inventory.getItem(1).amount());
            verify(refresh).sendToServer(BedrockProtocol.class);
        }
        inventory.setItem(0, fixture.before.copy());
        fixture.receive(batch);
        assertEquals(7, inventory.getItem(0).amount());
        assertEquals(7, inventory.getItem(1).amount());
    }

    @Test
    void stopsNegotiatedUseAfterApplyingAuthorityWithoutRepeatingConsumption() throws Exception {
        for (boolean negotiated : new boolean[]{false, true}) {
            for (int requestId : new int[]{0, -4}) {
                for (ItemReleaseActionType action : ItemReleaseActionType.values()) {
                    final var fixture = new Fixture();
                    if (negotiated) {
                        fixture.channels.addChannels(List.of("viabedrock:item_use_stop"));
                    }
                    final PacketWrapper stop = mock(PacketWrapper.class);
                    try (var packets = mockStatic(PacketWrapper.class)) {
                        packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, fixture.user)).thenReturn(stop);
                        doAnswer(invocation -> {
                            assertEquals(7, fixture.inventory.getInventoryContainer().getSelectedHotbarItem().amount());
                            return null;
                        }).when(stop).send(BedrockProtocol.class);
                        assertEquals(7, fixture.receive(requestId, ComplexInventoryTransaction_Type.ItemReleaseTransaction,
                                new InventoryTransactionData.ReleaseItemTransactionData(action, 0, fixture.before, Position3f.ZERO, HandSlot.Mainhand)));
                        if (negotiated && action == ItemReleaseActionType.Use) {
                            verify(stop).write(Types.STRING, "viabedrock:item_use_stop");
                            verify(stop).send(BedrockProtocol.class);
                            verifyNoMoreInteractions(stop);
                        } else {
                            verifyNoInteractions(stop);
                        }
                    }
                }
            }
        }
    }

    @Test
    void offhandUseRequiresPlayerLifeAndOffhandParity() throws Exception {
        final var fixture = new Fixture();
        final var use = new InventoryTransactionData.UseItemTransactionData(
                ItemUseActionType.Use, ItemUseTriggerType.Player_Input, new BlockPosition(0, 0, 0), 0,
                0, HandSlot.Offhand, fixture.before, Position3f.ZERO, Position3f.ZERO, 0,
                ItemUsePredictedResult.Success, ItemUseClientCooldownState.Off);
        assertEquals(8, fixture.receive(-4, ComplexInventoryTransaction_Type.ItemUseTransaction, use));
        when(fixture.game.isOffhandParity()).thenReturn(true);
        assertEquals(7, fixture.receive(-4, ComplexInventoryTransaction_Type.ItemUseTransaction, use));
        when(fixture.player.isDead()).thenReturn(true);
        assertEquals(8, fixture.receive(-4, ComplexInventoryTransaction_Type.ItemUseTransaction, use));
    }

    @Test
    void actorInteractionRequiresTrackedTargetBeforeApplyingCorrection() throws Exception {
        final var fixture = new Fixture();
        final var interaction = new InventoryTransactionData.UseItemOnEntityTransactionData(
                123, ItemUseOnActorActionType.Interact, 0, HandSlot.Mainhand, fixture.before, Position3f.ZERO, Position3f.ZERO);
        assertEquals(8, fixture.receive(0, ComplexInventoryTransaction_Type.ItemUseOnEntityTransaction, interaction));
        when(fixture.entities.getEntityByRid(123)).thenReturn(mock(ClientPlayerEntity.class));
        assertEquals(7, fixture.receive(0, ComplexInventoryTransaction_Type.ItemUseOnEntityTransaction, interaction));
    }

    private static final class Fixture {
        private final UserConnection user = mock(UserConnection.class);
        private final InventoryTracker inventory = new InventoryTracker(this.user);
        private final ChannelStorage channels = new ChannelStorage();
        private final InventoryTransactionRewriter transactions = new InventoryTransactionRewriter(this.user);
        private final EntityTracker entities = mock(EntityTracker.class);
        private final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
        private final GameSessionStorage game = mock(GameSessionStorage.class);
        private final BedrockItem before = new BedrockItem(261, (short) 0, (byte) 8);

        private Fixture() {
            final Map<Class<?>, Object> stores = new HashMap<>();
            final var requests = new InventoryRequestTracker(this.user);
            requests.setPredictingClick(true);
            stores.put(InventoryRequestTracker.class, requests);
            stores.put(InventoryTracker.class, this.inventory);
            stores.put(ChannelStorage.class, this.channels);
            stores.put(InventoryTransactionRewriter.class, this.transactions);
            stores.put(GameSessionStorage.class, this.game);
            stores.put(EntityTracker.class, this.entities);
            when(this.entities.getClientPlayer()).thenReturn(this.player);
            final var items = mock(ItemRewriter.class);
            when(items.newItemType()).thenReturn(new NetworkItemStackDescriptorType(0, true, NetworkItemStackFixtures.CONTEXT));
            stores.put(ItemRewriter.class, items);
            ConnectionFixtures.bindStorage(this.user, stores);
        }

        private int receive(final int requestId, final ComplexInventoryTransaction_Type type, final InventoryTransactionData data) throws Exception {
            this.inventory.getInventoryContainer().setItem(0, this.before.copy());
            final var update = new InventoryActionData(new InventorySource(InventorySourceType.Container_Inventory, 0,
                    InventorySourceFlags.No_Flag), 0, this.before, new BedrockItem(261, (short) 0, (byte) 7));
            final var transaction = new BedrockInventoryTransaction(requestId, requestId == 0 ? List.of()
                    : List.of(new LegacySetItemSlotData(ContainerEnumName.InventoryContainer, new byte[]{0})), List.of(update), type, data);
            return this.receive(transaction);
        }

        private int receive(final BedrockInventoryTransaction transaction) throws Exception {
            final var input = Unpooled.buffer();
            try (var contents = mockStatic(PacketFactory.class)) {
                this.transactions.getInventoryTransactionType().write(input, transaction);
                final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.INVENTORY_TRANSACTION, input, this.user);
                new TestProtocol().translate(packet);
                assertTrue(packet.isCancelled());
                assertFalse(input.isReadable());
                return this.inventory.getInventoryContainer().getSelectedHotbarItem().amount();
            } finally {
                input.release();
            }
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            InteractionPackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }
    }

}
