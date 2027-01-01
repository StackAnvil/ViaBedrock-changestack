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
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.container.block.BeaconContainer;
import net.raphimc.viabedrock.api.model.container.block.BrewingStandContainer;
import net.raphimc.viabedrock.api.model.container.block.EnchantmentContainer;
import net.raphimc.viabedrock.api.model.container.block.FurnaceContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class WorkstationInputTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final InventoryRequestTracker requests = new InventoryRequestTracker(this.user);
    private final MappingOverrides mappings = new MappingOverrides();
    private MockedStatic<PacketFactory> packets;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        this.mappings.set("bedrockFurnaceFuels", Set.of("minecraft:pale_oak_log"));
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
            case 3 -> "minecraft:lapis_lazuli";
            case 4 -> "minecraft:book";
            case 5 -> "minecraft:blaze_powder";
            case 6 -> "minecraft:potion";
            case 7 -> "minecraft:glass_bottle";
            case 8 -> "minecraft:pale_oak_log";
            case 9 -> "minecraft:bucket";
            case 10 -> "minecraft:warped_planks";
            case 30011 -> "test:pellet";
            default -> null;
        });
    }

    private BeaconContainer openBeacon() {
        final var menu = new BeaconContainer(this.user, (byte) 2, null, new BlockPosition(2, 70, 5)) {
            @Override
            public void refreshPowerLevel() {
                // The fixture only models the payment slot.
            }
        };
        this.inventory.setCurrentContainer(menu);
        return menu;
    }

    private EnchantmentContainer openTable() {
        final var menu = new EnchantmentContainer(this.user, (byte) 3, null, null);
        this.inventory.setCurrentContainer(menu);
        return menu;
    }

    private BrewingStandContainer openStand() {
        final var recipes = new CraftingDataTracker(this.user);
        recipes.updateBrewingReagents(List.of(new BedrockItem(5)), true);
        when(this.user.get(CraftingDataTracker.class)).thenReturn(recipes);
        final var stand = new BrewingStandContainer(this.user, (byte) 4, null, null);
        this.inventory.setCurrentContainer(stand);
        return stand;
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        this.mappings.close();
        this.packets.close();
    }

    @Test
    void shiftingIronPaysOneIngotAndLeavesTheRestInTheSourceSlot() {
        final var menu = this.openBeacon();
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(1, 18, 30));
        assertTrue(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(17, player.getItem(9).amount());
        assertEquals(1, menu.getItem(27).amount());
        final var request = this.requests.getRequest(-3).requestInfo();
        assertEquals(new ItemStackRequestAction.PlaceAction(1, player.requestSlotInfo(9, 30),
                menu.requestSlotInfo(27, 0)), request.actions().getFirst());
    }

    @Test
    void anotherPaymentMovesToTheHotbarInsteadOfGrowingThePaymentStack() {
        final var menu = this.openBeacon();
        final var player = this.inventory.getInventoryContainer();
        menu.setItem(27, stack(1, 1, 41));
        player.setItem(9, stack(1, 3, 32));
        assertTrue(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(1, menu.getItem(27).amount());
        assertEquals(3, player.getItem(0).amount());
        assertTrue(player.getItem(9).isEmpty());
    }

    @Test
    void copperShiftsOutOfTheHotbarButCannotPayEvenFromTheCursor() {
        final var menu = this.openBeacon();
        final var player = this.inventory.getInventoryContainer();
        player.setItem(3, stack(2, 10, 32));
        assertTrue(menu.handleClick(0, (short) 31, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(10, player.getItem(9).amount());
        assertTrue(player.getItem(3).isEmpty());
        assertTrue(menu.getItem(27).isEmpty());
        this.inventory.getHudContainer().setItem(0, stack(2, 1, 33));
        assertFalse(menu.handleClick(0, (short) 0, (byte) 0, ContainerInput.PICKUP));
        assertEquals(1, this.inventory.getHudContainer().getItem(0).amount());
    }

    @Test
    void aCursorStackCannotReplaceTheSinglePayment() {
        final var menu = this.openBeacon();
        menu.setItem(27, stack(1, 1, 41));
        this.inventory.getHudContainer().setItem(0, stack(1, 12, 33));
        assertFalse(menu.handleClick(0, (short) 0, (byte) 0, ContainerInput.PICKUP));
        assertEquals(1, menu.getItem(27).amount());
        assertEquals(12, this.inventory.getHudContainer().getItem(0).amount());
        assertFalse(this.requests.hasPending());
    }

    @Test
    void shiftingLapisFillsTheMaterialSlotFirstAndLeavesExcessInTheSource() {
        final var menu = this.openTable();
        final var player = this.inventory.getInventoryContainer();
        menu.setItem(15, stack(3, 10, 40));
        player.setItem(9, stack(3, 64, 30));
        assertTrue(menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(64, menu.getItem(15).amount());
        assertTrue(menu.getItem(14).isEmpty());
        assertEquals(10, player.getItem(9).amount());
    }

    @Test
    void shiftingBooksMovesOnlyOneToTheTableAndNeverUsesTheLapisSlot() {
        final var menu = this.openTable();
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(4, 10, 30));
        assertTrue(menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(1, menu.getItem(14).amount());
        assertEquals(9, player.getItem(9).amount());
        assertTrue(menu.getItem(15).isEmpty());
    }

    @Test
    void aFullLapisSlotLetsOnePieceEnterTheEmptyInput() {
        final var menu = this.openTable();
        final var player = this.inventory.getInventoryContainer();
        menu.setItem(15, stack(3, 64, 40));
        player.setItem(9, stack(3, 10, 30));
        assertTrue(menu.handleClick(0, (short) 2, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(1, menu.getItem(14).amount());
        assertEquals(9, player.getItem(9).amount());
    }

    @Test
    void anOccupiedEnchantingInputRoutesOtherItemsToTheOppositeInventorySection() {
        final var menu = this.openTable();
        final var player = this.inventory.getInventoryContainer();
        menu.setItem(14, stack(1, 1, 41));
        player.setItem(3, stack(4, 10, 30));
        assertTrue(menu.handleClick(0, (short) 32, (byte) 0, ContainerInput.QUICK_MOVE));
        assertTrue(menu.getItem(15).isEmpty());
        assertEquals(10, player.getItem(9).amount());
        assertTrue(player.getItem(3).isEmpty());
    }

    @Test
    void rejectedMaterialStaysOnTheCursor() {
        final var menu = this.openTable();
        this.inventory.getHudContainer().setItem(0, stack(1, 18, 30));
        assertFalse(menu.handleClick(0, (short) 1, (byte) 0, ContainerInput.PICKUP));
        assertTrue(menu.getItem(15).isEmpty());
        assertEquals(18, this.inventory.getHudContainer().getItem(0).amount());
        assertFalse(this.requests.hasPending());
    }

    @Test
    void shiftingBlazePowderTopsUpFuelWithoutSpillingIntoTheIngredient() {
        final var stand = this.openStand();
        final var player = this.inventory.getInventoryContainer();
        stand.setItem(4, stack(5, 5, 40));
        player.setItem(9, stack(5, 64, 30));
        assertTrue(stand.handleClick(0, (short) 5, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(64, stand.getItem(4).amount());
        assertTrue(stand.getItem(0).isEmpty());
        assertEquals(5, player.getItem(9).amount());
    }

    @Test
    void aFullFuelSlotRoutesBlazePowderToTheIngredient() {
        final var stand = this.openStand();
        final var player = this.inventory.getInventoryContainer();
        stand.setItem(4, stack(5, 64, 40));
        player.setItem(9, stack(5, 5, 30));
        assertTrue(stand.handleClick(0, (short) 5, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(5, stand.getItem(0).amount());
        assertTrue(player.getItem(9).isEmpty());
    }

    @Test
    void aFourthPotionShiftsToTheHotbar() {
        final var stand = this.openStand();
        final var player = this.inventory.getInventoryContainer();
        for (int slot = 1; slot <= 3; slot++) {
            stand.setItem(slot, stack(6, 1, 40 + slot));
        }
        player.setItem(9, stack(6, 1, 30));
        assertTrue(stand.handleClick(0, (short) 5, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(6, player.getItem(0).identifier());
        assertTrue(player.getItem(9).isEmpty());
        assertEquals(1, stand.getItem(1).amount());
    }

    @Test
    void theStandKeepsEmptyBottlesAndInvalidIngredientsOnTheCursor() {
        final var stand = this.openStand();
        final var cursor = this.inventory.getHudContainer();
        cursor.setItem(0, stack(7, 17, 30));
        assertFalse(stand.handleClick(0, (short) 0, (byte) 0, ContainerInput.PICKUP));
        assertEquals(17, cursor.getItem(0).amount());
        cursor.setItem(0, stack(1, 18, 31));
        assertFalse(stand.handleClick(0, (short) 3, (byte) 0, ContainerInput.PICKUP));
        assertFalse(stand.handleClick(0, (short) 4, (byte) 0, ContainerInput.PICKUP));
        assertEquals(18, cursor.getItem(0).amount());
        assertFalse(this.requests.hasPending());
    }

    private FurnaceContainer openFurnace() {
        final var fuel = new CompoundTag();
        fuel.putFloat("duration", 10F);
        final var components = new CompoundTag();
        components.put("minecraft:fuel", fuel);
        final var data = new CompoundTag();
        data.put("components", components);
        when(this.user.get(ItemRewriter.class).getItemRegistry()).thenReturn(new ItemRegistry(new ItemEntry[]{
            new ItemEntry("test:pellet", 30011, true, ItemVersion.DataDriven, data)}));
        final var furnace = new FurnaceContainer(this.user, (byte) 5, null, null);
        this.inventory.setCurrentContainer(furnace);
        return furnace;
    }

    @Test
    void shiftingLogsRefillsFuelBeforeTheInputAndLeavesExcessInTheSource() {
        final var furnace = this.openFurnace();
        final var player = this.inventory.getInventoryContainer();
        furnace.setItem(1, stack(8, 13, 40));
        player.setItem(9, stack(8, 64, 30));
        assertTrue(furnace.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(64, furnace.getItem(1).amount());
        assertTrue(furnace.getItem(0).isEmpty());
        assertEquals(13, player.getItem(9).amount());
    }

    @Test
    void aFullFuelSlotLetsLogsEnterTheEmptyInput() {
        final var furnace = this.openFurnace();
        final var player = this.inventory.getInventoryContainer();
        furnace.setItem(1, stack(8, 64, 40));
        player.setItem(9, stack(8, 29, 30));
        assertTrue(furnace.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(29, furnace.getItem(0).amount());
        assertTrue(player.getItem(9).isEmpty());
    }

    @Test
    void aBlockedInputSendsNonFuelToTheHotbarInsteadOfTheFuelSlot() {
        final var furnace = this.openFurnace();
        final var player = this.inventory.getInventoryContainer();
        furnace.setItem(0, stack(2, 1, 40));
        player.setItem(9, stack(1, 17, 30));
        assertTrue(furnace.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(17, player.getItem(0).amount());
        assertTrue(furnace.getItem(1).isEmpty());
    }

    @Test
    void theFuelSlotKeepsNonBurningPlanksOnTheCursor() {
        final var furnace = this.openFurnace();
        final var cursor = this.inventory.getHudContainer();
        cursor.setItem(0, stack(10, 11, 30));
        assertFalse(furnace.handleClick(0, (short) 1, (byte) 0, ContainerInput.PICKUP));
        assertEquals(11, cursor.getItem(0).amount());
        assertFalse(this.requests.hasPending());
    }

    @Test
    void aServerDefinedFuelCanEnterTheFuelSlotFromTheCursor() {
        final var furnace = this.openFurnace();
        final var cursor = this.inventory.getHudContainer();
        cursor.setItem(0, stack(30011, 3, 30));
        assertTrue(furnace.handleClick(0, (short) 1, (byte) 0, ContainerInput.PICKUP));
        assertTrue(cursor.getItem(0).isEmpty());
        assertEquals(3, furnace.getItem(1).amount());
    }

    @Test
    void shiftingEmptyBucketsPlacesJustOneInTheFuelSlot() {
        final var furnace = this.openFurnace();
        final var player = this.inventory.getInventoryContainer();
        player.setItem(9, stack(9, 7, 30));
        assertTrue(furnace.handleClick(0, (short) 3, (byte) 0, ContainerInput.QUICK_MOVE));
        assertEquals(1, furnace.getItem(1).amount());
        assertEquals(6, player.getItem(9).amount());
        assertTrue(furnace.getItem(0).isEmpty());
    }

    private static BedrockItem stack(final int id, final int amount, final int netId) {
        final var item = new BedrockItem(id);
        item.setAmount(amount);
        item.setNetId(netId);
        return item;
    }

}
