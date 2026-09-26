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
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ContainerTest {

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
