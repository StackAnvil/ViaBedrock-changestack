/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.block.EnchantmentContainer;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.container.player.OffhandContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class ContainerTest {

    @Test
    void offhandSwapPreservesBothNetworkIdsAndUsesEquipmentSlot() {
        final InventoryContainer inventory = new InventoryContainer(null);
        final OffhandContainer offhand = new OffhandContainer(null);
        final BedrockItem shield = new BedrockItem(1);
        shield.setNetId(19);
        final BedrockItem totem = new BedrockItem(2);
        totem.setNetId(23);

        final ItemStackRequestAction.SwapAction swap = assertInstanceOf(
                ItemStackRequestAction.SwapAction.class,
                Container.swapAction(inventory, 8, shield, offhand, 0, totem));
        assertEquals(ContainerEnumName.OffhandContainer, swap.source().container().name());
        assertEquals(1, swap.source().slot());
        assertEquals(23, swap.source().stackNetworkId());
        assertEquals(ContainerEnumName.CombinedHotbarAndInventoryContainer, swap.destination().container().name());
        assertEquals(8, swap.destination().slot());
        assertEquals(19, swap.destination().stackNetworkId());

        final ItemStackRequestAction.PlaceAction equip = assertInstanceOf(
                ItemStackRequestAction.PlaceAction.class,
                Container.swapAction(inventory, 8, shield, offhand, 0, BedrockItem.empty()));
        assertEquals(8, equip.source().slot());
        assertEquals(19, equip.source().stackNetworkId());
        assertEquals(1, equip.destination().slot());
        assertEquals(0, equip.destination().stackNetworkId());

        final ItemStackRequestAction.PlaceAction remove = assertInstanceOf(
                ItemStackRequestAction.PlaceAction.class,
                Container.swapAction(inventory, 8, BedrockItem.empty(), offhand, 0, totem));
        assertEquals(1, remove.source().slot());
        assertEquals(23, remove.source().stackNetworkId());
        assertEquals(8, remove.destination().slot());
        assertEquals(0, remove.destination().stackNetworkId());
    }

    @Test
    void leftDragLeavesRemainderOnCursorWhileRightDragPlacesOnePerSlot() {
        assertEquals(2, Container.quickCraftAmount(5, 2, 0));
        assertEquals(1, Container.quickCraftAmount(5, 2, 1));
        assertEquals(0, Container.quickCraftAmount(2, 3, 0));
        assertEquals(0, Container.quickCraftAmount(0, 3, 1));
    }

    @Test
    void pickupAllScansEachContainerSlotAfterTheClickedStackIsRemoved() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(
                UserConnection.class.getClassLoader(), new Class<?>[]{UserConnection.class},
                (proxy, method, args) -> null);
        final InventoryTracker tracker = new InventoryTracker(user);
        final Container chest = new Container(user, (byte) 2, ContainerType.CONTAINER,
                null, null, 27) {
            @Override
            public FullContainerName getFullContainerName(final int slot) {
                return new FullContainerName(ContainerEnumName.LevelEntityContainer, null);
            }
        };

        assertSame(chest, chest.resolveJavaSlot(tracker, (short) 1).container());
        assertEquals(1, chest.resolveJavaSlot(tracker, (short) 1).bedrockSlot());
        assertEquals(2, chest.resolveJavaSlot(tracker, (short) 2).bedrockSlot());

        final EnchantmentContainer enchantment = new EnchantmentContainer(user, (byte) 3, null, null);
        assertEquals(14, ((Container) enchantment).resolveJavaSlot(tracker, (short) 0).bedrockSlot());
        assertEquals(15, ((Container) enchantment).resolveJavaSlot(tracker, (short) 1).bedrockSlot());
    }

}
