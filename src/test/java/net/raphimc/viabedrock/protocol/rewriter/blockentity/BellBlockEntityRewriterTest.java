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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class BellBlockEntityRewriterTest {

    @Test
    void aNewRingSwingsTowardTheNativeHorizontalDirection() {
        final Direction south = BellBlockEntityRewriter.ringDirection(bell(false, 0, 0), bell(true, 0, 0));
        assertEquals(Direction.SOUTH, south);
        assertEquals(3, south.verticalId()); // Java Direction.SOUTH data value
        assertEquals(Direction.EAST, BellBlockEntityRewriter.ringDirection(null, bell(true, 1, 3)));
    }

    @Test
    void laterDataForTheSameRingDoesNotRestartTheSwing() {
        assertNull(BellBlockEntityRewriter.ringDirection(bell(true, 4, 1), bell(true, 9, 1)));
        assertEquals(Direction.WEST, BellBlockEntityRewriter.ringDirection(bell(true, 30, 1), bell(true, 0, 1)));
    }

    @Test
    void silentBellsAndUnknownDirectionsDoNotSwing() {
        assertNull(BellBlockEntityRewriter.ringDirection(bell(true, 10, 2), bell(false, 0, 2)));
        assertNull(BellBlockEntityRewriter.ringDirection(null, bell(true, 0, 4)));
    }

    private static CompoundTag bell(final boolean ringing, final int ticks, final int direction) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("id", "Bell");
        tag.putBoolean("Ringing", ringing);
        tag.putInt("Ticks", ticks);
        tag.putInt("Direction", direction);
        return tag;
    }

}
