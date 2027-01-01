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

import net.pistonmaster.stackanvil.chunks.DeferredContainerOpens;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeferredContainerOpensTest {

    @Test
    void releasesOnlyOpensWhoseSubchunkLoadedInArrivalOrder() {
        final DeferredContainerOpens opens = new DeferredContainerOpens();
        final byte[] first = {1};
        final byte[] waiting = {2};
        final byte[] second = {3};
        final byte[] otherChunk = {4};
        opens.defer(0, 4, 0, first);
        opens.defer(0, 5, 0, waiting);
        opens.defer(0, 4, 0, second);
        opens.defer(1, 4, 0, otherChunk);

        final List<byte[]> loaded = opens.takeLoaded(0, 0, subChunkY -> subChunkY == 4);
        assertEquals(2, loaded.size());
        assertSame(first, loaded.get(0));
        assertSame(second, loaded.get(1));
        assertTrue(opens.takeLoaded(0, 0, subChunkY -> subChunkY == 4).isEmpty());
        assertSame(waiting, opens.takeLoaded(0, 0, subChunkY -> true).getFirst());
        assertSame(otherChunk, opens.takeLoaded(1, 0, subChunkY -> true).getFirst());
    }

    @Test
    void unloadingTheChunkDropsItsWaitingOpens() {
        final DeferredContainerOpens opens = new DeferredContainerOpens();
        opens.defer(0, 4, 0, new byte[]{1});
        opens.forgetChunk(0, 0);
        assertTrue(opens.takeLoaded(0, 0, subChunkY -> true).isEmpty());
    }

    @Test
    void anUnloadedSubchunkDropsOnlyItsWaitingOpens() {
        final DeferredContainerOpens opens = new DeferredContainerOpens();
        opens.defer(0, 4, 0, new byte[]{1});
        opens.defer(0, 5, 0, new byte[]{2});
        opens.defer(1, 4, 0, new byte[]{3});

        opens.forgetSubChunk(0, 4, 0);
        assertTrue(opens.takeLoaded(0, 0, subChunkY -> subChunkY == 4).isEmpty());
        assertEquals(1, opens.takeLoaded(0, 0, subChunkY -> subChunkY == 5).size());
        assertEquals(1, opens.takeLoaded(1, 0, subChunkY -> subChunkY == 4).size());
    }

}
