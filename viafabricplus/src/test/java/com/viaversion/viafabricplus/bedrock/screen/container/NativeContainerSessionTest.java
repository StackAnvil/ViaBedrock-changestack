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
package com.viaversion.viafabricplus.bedrock.screen.container;

import net.pistonmaster.stackanvil.containers.NativeContainerSession;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeContainerSessionTest {

    @Test
    void rejectsLatePresentationsAndReusedMenuNumbers() {
        final var session = new NativeContainerSession<Object, Object>();
        final Object owner = new Object();
        final Object first = new Object();
        final Object replacement = new Object();
        assertTrue(session.accept(owner, first, 7, 7, 1));
        assertFalse(session.accept(owner, first, 7, 7, 1));
        assertFalse(session.accept(owner, first, 7, 7, 0));
        assertFalse(session.current(owner, replacement, 7));
        session.close();
        assertFalse(session.current(owner, first, 7));
        assertFalse(session.accept(owner, replacement, 7, 7, 1));
        assertTrue(session.accept(owner, replacement, 7, 7, 2));
        assertTrue(session.current(owner, replacement, 7));
    }

    @Test
    void onlyNewConnectionsResetSequenceAndMismatchesCannotConsumeIt() {
        final var session = new NativeContainerSession<Object, Object>();
        final Object first = new Object();
        final Object second = new Object();
        final Object menu = new Object();
        assertTrue(session.accept(first, menu, 3, 3, 100));
        assertFalse(session.accept(first, menu, 3, 4, 200));
        assertTrue(session.accept(first, menu, 3, 3, 101));
        assertTrue(session.accept(second, menu, 3, 3, 1));
        assertFalse(session.current(first, menu, 3));
        session.clear();
        assertFalse(session.current(second, menu, 3));
    }

}
