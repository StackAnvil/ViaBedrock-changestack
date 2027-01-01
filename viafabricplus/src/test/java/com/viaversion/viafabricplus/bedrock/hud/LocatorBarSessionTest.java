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
package com.viaversion.viafabricplus.bedrock.hud;

import java.util.Map;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.LocatorBarSnapshot;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocatorBarSessionTest {

    @Test
    void queuedSnapshotCannotRestoreStateAfterDisconnect() {
        final var state = new LocatorBarSession();
        final long beforeExit = state.generation();
        final var populated = new LocatorBarSnapshot(Map.of(UUID.randomUUID(), LocatorBarWaypoint.EMPTY));
        assertTrue(state.accept(beforeExit, populated));
        state.clear();
        assertFalse(state.accept(beforeExit, populated));
        assertNull(state.snapshot());
        final var empty = new LocatorBarSnapshot(Map.of());
        assertTrue(state.accept(state.generation(), empty));
        assertSame(empty, state.snapshot());
    }

    @Test
    void staleRemovalCannotMakeTheReconnectedMarkerSnapToItsTarget() {
        final var state = new LocatorBarSession();
        final UUID id = UUID.randomUUID();
        final var empty = new LocatorBarSnapshot(Map.of());
        final var populated = new LocatorBarSnapshot(Map.of(id, LocatorBarWaypoint.EMPTY));
        final long old = state.generation();
        state.accept(old, populated);
        state.motion.advance(id, new Vec3(-10, 0, 0), Vec3.ZERO, 0);
        state.clear();

        state.accept(state.generation(), populated);
        assertEquals(Vec3.ZERO, state.motion.advance(id, Vec3.ZERO, Vec3.ZERO, 0));
        state.accept(old, empty);
        final var target = new Vec3(10, 0, 0);
        assertEquals(6.32120559, state.motion.advance(id, target, Vec3.ZERO, 0.05F).x, 0.00001);

        state.accept(state.generation(), empty);
        state.accept(state.generation(), populated);
        assertEquals(target, state.motion.advance(id, target, Vec3.ZERO, 0));
    }

}
