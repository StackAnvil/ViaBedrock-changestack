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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.model.container.block.BeaconContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BeaconRequestTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private BeaconContainer menu;
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void open() {
        this.packets = mockStatic(PacketFactory.class);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(InventoryRequestTracker.class)).thenReturn(this.requests);
        when(this.user.get(ChunkTracker.class)).thenReturn(mock(ChunkTracker.class));
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        when(items.maxStackSize(any(BedrockItem.class))).thenReturn(64);
        when(items.canMerge(any(), any())).thenAnswer(call -> !call.getArgument(0, BedrockItem.class).isDifferent(call.getArgument(1)));
        when(items.itemIdentifier(any())).thenAnswer(call -> switch (call.getArgument(0, BedrockItem.class).identifier()) {
            case 1 -> "minecraft:iron_ingot";
            case 2 -> "minecraft:copper_ingot";
            default -> null;
        });
        this.menu = new BeaconContainer(this.user, (byte) 2, null, new BlockPosition(2, 70, 5)) {
            @Override
            public void refreshPowerLevel() {
                // The fixture only models the payment slot.
            }
        };
        this.inventory.setCurrentContainer(this.menu);
    }

    @AfterEach
    void close() {
        this.packets.close();
    }

    @Test
    void shiftingIronPaysOneIngotAndLeavesTheRestInTheSourceSlot() {
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(1, 18, 30));
        assertTrue(this.menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(17, player.getItem(9).amount());
        assertEquals(1, this.menu.getItem(27).amount());
        final var request = this.requests.getRequest(-3).requestInfo();
        assertEquals(new ItemStackRequestAction.PlaceAction(1, player.requestSlotInfo(9, 30),
                this.menu.requestSlotInfo(27, 0)), request.actions().getFirst());
    }

    @Test
    void anotherPaymentMovesToTheHotbarInsteadOfGrowingThePaymentStack() {
        final var player = this.inventory.getInventoryContainer();
        this.menu.setItem(27, stack(1, 1, 41));
        player.setItem(9, stack(1, 3, 32));
        assertTrue(this.menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(1, this.menu.getItem(27).amount());
        assertEquals(3, player.getItem(0).amount());
        assertTrue(player.getItem(9).isEmpty());
    }

    @Test
    void copperShiftsOutOfTheHotbarButCannotPayEvenFromTheCursor() {
        final var player = this.inventory.getInventoryContainer();
        player.setItem(3, stack(2, 10, 32));
        assertTrue(this.menu.handleClick(0, (short) 31, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(10, player.getItem(9).amount());
        assertTrue(player.getItem(3).isEmpty());
        assertTrue(this.menu.getItem(27).isEmpty());
        this.inventory.getHudContainer().setItem(0, stack(2, 1, 33));
        assertFalse(this.menu.handleClick(0, (short) 0, (byte) 0, ContainerInput.PICKUP));
        assertEquals(1, this.inventory.getHudContainer().getItem(0).amount());
    }

    @Test
    void aCursorStackCannotReplaceTheSinglePayment() {
        this.menu.setItem(27, stack(1, 1, 41));
        this.inventory.getHudContainer().setItem(0, stack(1, 12, 33));
        assertFalse(this.menu.handleClick(0, (short) 0, (byte) 0, ContainerInput.PICKUP));
        assertEquals(1, this.menu.getItem(27).amount());
        assertEquals(12, this.inventory.getHudContainer().getItem(0).amount());
        assertFalse(this.requests.hasPending());
    }

    private static BedrockItem stack(final int id, final int amount, final int netId) {
        final var item = new BedrockItem(id);
        item.setAmount(amount);
        item.setNetId(netId);
        return item;
    }

}
