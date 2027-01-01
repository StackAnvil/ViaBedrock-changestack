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
package net.raphimc.viabedrock.api.model;

import io.netty.buffer.Unpooled;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiHurtStateTest {

    @Test
    void consumesRapidChecksWithoutDeferringThemUntilTheSharedCounterExpires() {
        final var state = new NativeUiHurtState();
        final var hurt = new NativeUiHurtEvent(UUID.randomUUID(), 2, 14);
        state.accept(hurt);
        assertTrue(state.tick(true));
        for (int tick = 0; tick < 98; tick++) {
            assertFalse(state.tick(true));
        }
        state.accept(hurt);
        assertFalse(state.tick(true));
        assertFalse(state.tick(true));
        state.accept(hurt);
        assertTrue(state.tick(true));
    }

    @Test
    void falsePolicyStillStartsTheCounterAndPlayerRetirementClearsIt() {
        final var state = new NativeUiHurtState();
        final var hurt = new NativeUiHurtEvent(UUID.randomUUID(), 2, 2);
        state.accept(hurt);
        assertFalse(state.tick(false));
        state.accept(hurt);
        assertFalse(state.tick(true));
        state.clear();
        assertFalse(state.tick(true));
        state.accept(hurt);
        assertTrue(state.tick(true));
    }

    @Test
    void filtersOriginalCausesForBothNativeHurtEvents() {
        final var state = new NativeUiHurtState();
        final UUID lifetime = UUID.randomUUID();
        for (final int event : new int[]{2, 81}) {
            for (final int cause : new int[]{6, 10, 35, -1, Integer.MAX_VALUE}) {
                state.accept(new NativeUiHurtEvent(lifetime, event, cause));
                assertFalse(state.tick(true));
            }
            for (final int cause : new int[]{2, 3, 11, 14, 31, 34}) {
                state.clear();
                state.accept(new NativeUiHurtEvent(lifetime, event, cause));
                assertTrue(state.tick(true));
            }
            state.clear();
        }
    }

    @Test
    void wireRetainsActorLifetimeAndRawCauseAndRejectsTrailingOrNonHurtEvents() {
        final var buffer = Unpooled.buffer();
        try {
            final var event = new NativeUiHurtEvent(UUID.randomUUID(), 81, -1);
            NativeUiHurtEvent.TYPE.write(buffer, event);
            assertEquals(event, NativeUiHurtEvent.TYPE.read(buffer));
            buffer.clear();
            NativeUiHurtEvent.TYPE.write(buffer, event);
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeUiHurtEvent.TYPE.read(buffer));
            assertThrows(IllegalArgumentException.class, () -> new NativeUiHurtEvent(event.lifetime(), 3, 14));
        } finally {
            buffer.release();
        }
    }

}
