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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import net.raphimc.viabedrock.api.model.container.block.AnvilContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class AnvilRequestTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final AnvilContainer menu = new AnvilContainer(this.user, (byte) 6, null, new BlockPosition(-3, 80, 7));
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void open() {
        this.packets = mockStatic(PacketFactory.class);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        when(this.user.get(CraftingDataTracker.class)).thenReturn(mock(CraftingDataTracker.class));
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        final var ids = Map.of(1, "minecraft:diamond_sword", 2, "minecraft:diamond", 3, "minecraft:paper");
        when(items.itemIdentifier(any(BedrockItem.class))).thenAnswer(call -> ids.get(call.getArgument(0, BedrockItem.class).identifier()));
        when(items.maxStackSize(any(BedrockItem.class))).thenAnswer(call -> call.getArgument(0, BedrockItem.class).identifier() == 1 ? 1 : 64);
        this.inventory.setCurrentContainer(this.menu);
    }

    @AfterEach
    void close() {
        this.packets.close();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void takingTheResultSignalsWearOnlyForClientManagedAnvils(final boolean serverManaged) {
        final GameSessionStorage game = mock(GameSessionStorage.class);
        when(this.user.get(GameSessionStorage.class)).thenReturn(game);
        when(game.isInventoryServerAuthoritative()).thenReturn(serverManaged);
        this.repairSword();
        final PacketWrapper damage = mock(PacketWrapper.class);
        try (var wrappers = mockStatic(PacketWrapper.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.ANVIL_DAMAGE, this.user)).thenReturn(damage);
            assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
            assertFalse(this.menu.handleClick(1, (short) 2, (byte) 0, ContainerInput.PICKUP));
            if (serverManaged) {
                verifyNoInteractions(damage);
            } else {
                verify(damage).write(BedrockTypes.BLOCK_POSITION, new BlockPosition(-3, 80, 7));
                verify(damage).sendToServer(BedrockProtocol.class);
                verifyNoMoreInteractions(damage);
            }
        }
    }

    @Test
    void repairingWithoutEditingKeepsTheCustomNameAndChargesOnlyForTheRepair() {
        this.repairSword();
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));

        final var request = this.requests.getRequest(-3).requestInfo();
        assertEquals(TextProcessingEventOrigin.AnvilText, request.origin());
        assertEquals(List.of("North"), request.toFilter());
        assertEquals(new ItemStackRequestAction.ConsumeAction(3, this.menu.requestSlotInfo(2, 20)), request.actions().get(1));
        assertEquals(2, this.menu.getItem(2).amount());
        final var result = this.inventory.getHudContainer().getItem(0);
        assertEquals("North", result.tag().getCompoundTag("display").getString("Name"));
        assertEquals(0, result.tag().getInt("Damage"));
    }

    @Test
    void shiftClickMovesTheWholeRenamedStackAndRollbackRestoresTheInputs() {
        final var paper = stack(3, 4, 14);
        this.menu.setItem(1, paper);
        this.menu.setRenameText("pages");
        final var player = this.inventory.getInventoryContainer();
        player.setSelectedHotbarSlot(8);
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));

        final var pending = this.requests.getRequest(-3);
        final var request = pending.requestInfo();
        assertEquals(List.of("pages"), request.toFilter());
        assertEquals(new ItemStackRequestAction.ConsumeAction(4, this.menu.requestSlotInfo(1, 14)), request.actions().get(1));
        final var place = assertInstanceOf(ItemStackRequestAction.PlaceAction.class, request.actions().getLast());
        assertEquals(player.requestSlotInfo(0, 0), place.destination());
        assertEquals(4, place.count());
        assertEquals(4, player.getItem(0).amount());
        assertEquals("pages", player.getItem(0).tag().getCompoundTag("display").getString("Name"));
        assertTrue(this.inventory.getHudContainer().getItem(0).isEmpty());

        pending.capturePrediction(this.inventory);
        this.requests.removeRequest(-3);
        this.requests.restoreRejectedRequest(pending);
        assertEquals(paper, this.menu.getItem(1));
        assertTrue(player.getItem(0).isEmpty());
    }

    @Test
    void rightClickCanExplicitlyRemoveTheNameWhenRepairing() {
        this.repairSword();
        this.menu.setRenameText("");
        assertTrue(this.menu.handleClick(0, (short) 2, (byte) 1, ContainerInput.PICKUP));
        final var request = this.requests.getRequest(-3).requestInfo();
        assertEquals(List.of(""), request.toFilter());
        assertEquals(TextProcessingEventOrigin.AnvilText, request.origin());
        assertNull(this.inventory.getHudContainer().getItem(0).tag().getCompoundTag("display"));
    }

    @Test
    void invalidDestinationsAndOrdinaryTransfersCannotSpendAnvilInputs() {
        this.repairSword();
        final var held = stack(2, 1, 4);
        this.inventory.getHudContainer().setItem(0, held);
        assertFalse(this.menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.PICKUP));
        assertFalse(this.menu.canTakeItem(50, 1));
        assertFalse(this.menu.canPlaceItem(50, held, 1));
        assertFalse(this.requests.hasPending());
        assertEquals(5, this.menu.getItem(2).amount());
        assertEquals(841, this.menu.getItem(1).tag().getInt("Damage"));
    }

    private void repairSword() {
        final var sword = stack(1, 1, 10);
        final var tag = new CompoundTag();
        tag.putInt("Damage", 841);
        final var display = new CompoundTag();
        display.putString("Name", "North");
        tag.put("display", display);
        sword.setTag(tag);
        this.menu.setItem(1, sword);
        this.menu.setItem(2, stack(2, 5, 20));
    }

    private static BedrockItem stack(final int id, final int amount, final int netId) {
        final var item = new BedrockItem(id);
        item.setAmount(amount);
        item.setNetId(netId);
        return item;
    }

}
