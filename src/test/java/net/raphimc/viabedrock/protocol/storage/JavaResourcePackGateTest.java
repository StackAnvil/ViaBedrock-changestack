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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JavaResourcePackGateTest {

    @Test
    void waitsForTheBaseAndTheSupplementFromTheSameReload() {
        final List<String> completed = new ArrayList<>();
        final JavaResourcePackGate gate = new JavaResourcePackGate((base, blocks) -> completed.add(base + "/" + blocks));
        final UUID base = UUID.randomUUID();
        final UUID supplement = UUID.randomUUID();
        assertFalse(gate.complete(base, true));
        gate.expect(base, supplement);
        assertFalse(gate.complete(UUID.randomUUID(), true));
        assertTrue(gate.complete(base, true));
        assertFalse(gate.complete(base, true));
        assertEquals(List.of(), completed);
        assertTrue(gate.complete(supplement, false));
        assertFalse(gate.complete(supplement, true));
        assertEquals(List.of("true/false"), completed);
    }

    @Test
    void aFailedBaseAlsoDisablesTheBlocks() {
        final List<String> completed = new ArrayList<>();
        final JavaResourcePackGate gate = new JavaResourcePackGate((base, blocks) -> completed.add(base + "/" + blocks));
        final UUID base = UUID.randomUUID();
        final UUID supplement = UUID.randomUUID();
        gate.expect(base, supplement);
        gate.complete(supplement, true);
        gate.complete(base, false);
        assertEquals(List.of("false/false"), completed);
    }

    @Test
    void aJoinWithoutCustomBlocksWaitsOnlyForTheBase() {
        final List<String> completed = new ArrayList<>();
        final JavaResourcePackGate gate = new JavaResourcePackGate((base, blocks) -> completed.add(base + "/" + blocks));
        final UUID base = UUID.randomUUID();
        gate.expect(base, null);
        assertTrue(gate.complete(base, true));
        assertEquals(List.of("true/true"), completed);
    }

}
