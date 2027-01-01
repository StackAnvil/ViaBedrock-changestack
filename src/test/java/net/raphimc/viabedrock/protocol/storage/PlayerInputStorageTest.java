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
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.ItemUsePrediction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

final class PlayerInputStorageTest {

    @Test
    void itemPredictionIsConsumedOnceAndCannotLeakBetweenSequences() {
        final PlayerInputStorage input = new PlayerInputStorage(mock(UserConnection.class));
        final ByteBuf payload = Unpooled.buffer();
        try {
            ItemUsePrediction.TYPE.write(payload, new ItemUsePrediction(7, false));
            input.recordItemUsePrediction(ItemUsePrediction.TYPE.read(payload));
            assertFalse(input.takeItemUsePrediction(7).consumed());
            assertNull(input.takeItemUsePrediction(7));
        } finally {
            payload.release();
        }
        input.recordItemUsePrediction(new ItemUsePrediction(8, true));
        assertNull(input.takeItemUsePrediction(9));
        assertNull(input.takeItemUsePrediction(8));
        input.recordItemUsePrediction(new ItemUsePrediction(0, true));
        assertTrue(input.takeItemUsePrediction(0).consumed());
        input.recordItemUsePrediction(new ItemUsePrediction(1, true));
        input.clearItemUsePrediction();
        assertNull(input.takeItemUsePrediction(1));
    }

}
