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

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SharedContainerIdSnapshotTest {

    @Test
    void aMenuOpenedWithThePlayerUiIdKeepsItsOwnSnapshotOwner() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final var user = mock(UserConnection.class);
        ConnectionFixtures.mockMissingStorage(user, storage);
        final var inventory = new InventoryTracker(user);
        storage.put(InventoryTracker.class, inventory);
        final byte uiId = (byte) ContainerID.CONTAINER_ID_PLAYER_ONLY_UI.getValue();
        final var table = new CraftingTableContainer(user, uiId, null, null);
        inventory.setCurrentContainer(table);

        assertSame(table, InventoryRequestStorage.resolveSnapshotContainer(inventory, table.copy()));
        assertSame(inventory.getHudContainer(),
                InventoryRequestStorage.resolveSnapshotContainer(inventory, inventory.getHudContainer().copy()));
    }

}
