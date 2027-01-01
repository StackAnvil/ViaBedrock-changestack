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
package com.viaversion.viafabricplus.bedrock.appearance;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkinChangeSessionTest {

    @Test
    void matchesBothRequestAndActualConnectionAndRetiresReplacedSelections() {
        final var session = new SkinChangeSession<Object>();
        final Object owner = new Object();
        final UUID firstId = UUID.randomUUID();
        final var first = session.begin(owner, firstId);
        final UUID nextId = UUID.randomUUID();
        final var next = session.begin(owner, nextId);
        assertFalse(first.join());
        session.complete(owner, firstId, true);
        session.complete(new Object(), nextId, true);
        session.disconnect(new Object());
        assertFalse(next.isDone());
        session.complete(owner, nextId, true);
        assertTrue(next.join());
    }

    @Test
    void rejectsRetiredConnectionRepliesAndDoesNotLetTimeoutCleanupEraseTheNewerRequest() {
        final var session = new SkinChangeSession<Object>();
        final Object oldOwner = new Object();
        final UUID oldId = UUID.randomUUID();
        final var old = session.begin(oldOwner, oldId);
        old.complete(false); // The same conditional cleanup runs after a timeout.
        final Object owner = new Object();
        final UUID id = UUID.randomUUID();
        final var next = session.begin(owner, id);
        session.complete(oldOwner, oldId, true);
        session.disconnect(oldOwner);
        assertFalse(next.isDone());
        session.disconnect(owner);
        assertFalse(next.join());
        session.complete(owner, id, true);
        assertFalse(next.join());
    }

}
