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

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmoteStorageTest {

    @Test
    void playbackExpiresStopsAndKeepsWheelOwnershipSeparate() {
        final var clock = new AtomicLong(Long.MAX_VALUE - 100_000_000L);
        final var state = new EmoteStorage(clock::get);
        final UUID emote = UUID.randomUUID();
        assertFalse(state.isEmoting());
        assertFalse(state.contains(emote));
        state.available(List.of(emote));
        assertTrue(state.contains(emote));
        state.play(4);
        assertTrue(state.isEmoting());
        clock.addAndGet(199_999_999L);
        assertTrue(state.isEmoting());
        clock.incrementAndGet();
        assertFalse(state.isEmoting());
        state.play(20);
        state.available(List.of());
        assertFalse(state.contains(emote));
        assertTrue(state.isEmoting());
        state.stop();
        assertFalse(state.isEmoting());
        state.play(0);
        clock.addAndGet(1_000_000_000_000L);
        assertTrue(state.isEmoting());
        state.stop();
        assertFalse(state.isEmoting());
    }

}
