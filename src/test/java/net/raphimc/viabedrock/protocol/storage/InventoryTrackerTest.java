/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;

import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.model.FullContainerName;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertSame;

class InventoryTrackerTest {

    @Test
    void craftingInputResponseUsesOpenTableInsteadOfPlayerGrid() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(
                UserConnection.class.getClassLoader(), new Class<?>[]{UserConnection.class},
                (proxy, method, args) -> null);
        final InventoryTracker tracker = new InventoryTracker(user);
        final FullContainerName craftingInput = new FullContainerName(ContainerEnumName.CraftingInputContainer, null);

        assertSame(tracker.getHudContainer(), tracker.getContainerFromName(craftingInput, 28));
        final CraftingTableContainer table = new CraftingTableContainer(user, (byte) 5, null, null);
        tracker.setCurrentContainer(table);
        assertSame(table, tracker.getContainerFromName(craftingInput, 32));
        assertSame(tracker.getHudContainer(), tracker.getContainerFromName(craftingInput, 28));
    }

}
