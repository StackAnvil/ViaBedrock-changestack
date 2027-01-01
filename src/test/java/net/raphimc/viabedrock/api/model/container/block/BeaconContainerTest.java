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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BeaconContainerTest {

    private static final BlockPosition BEACON = new BlockPosition(-26, 209, 10);

    @Test
    void staleConfirmationLeavesMissingOrUnidentifiedPaymentAlone() {
        final UserConnection user = mock(UserConnection.class);
        final InventoryRequestTracker requests = mock(InventoryRequestTracker.class);
        when(user.get(ChunkTracker.class)).thenReturn(mock(ChunkTracker.class));
        when(user.get(InventoryRequestTracker.class)).thenReturn(requests);
        final BeaconContainer beacon = new BeaconContainer(user, (byte) 2, null, BEACON) {
            @Override
            public void refreshPowerLevel() {
                // No world or client connection in this inventory test.
            }
        };

        beacon.updateEffects(0, -1);
        final BedrockItem payment = new BedrockItem(1, (short) 0, (byte) 1);
        beacon.setItem(27, payment);
        beacon.updateEffects(0, -1);
        payment.setNetId(0);
        beacon.updateEffects(0, -1);

        assertSame(payment, beacon.getItem(27));
        assertEquals(1, payment.amount());
        verifyNoInteractions(requests);
    }

    @Test
    void pyramidLevelStopsAtTheFirstIncompleteLayer() {
        // Two full layers, then a third layer with one missing corner.
        assertEquals(2, BeaconContainer.pyramidLevel(BEACON, position -> BEACON.y() - position.y() <= 2
                || position.x() != BEACON.x() + 3 || position.z() != BEACON.z() + 3));
        assertEquals(4, BeaconContainer.pyramidLevel(BEACON, position -> true));
        assertEquals(0, BeaconContainer.pyramidLevel(BEACON, position -> false));
    }

}
