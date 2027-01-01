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

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandBlockSessionTest {

    @Test
    void commandWindowIdentityAndCloseStateLimitEdits() {
        final BlockPosition position = new BlockPosition(4, 75, 8);
        final CommandBlockSession session = new CommandBlockSession((byte) 7, position);
        assertTrue(session.matches((byte) 7));
        assertFalse(session.matches((byte) 8));
        assertTrue(session.canEdit(position));
        assertFalse(session.canEdit(new BlockPosition(5, 75, 8)));
        session.beginClose();
        assertFalse(session.canEdit(position));
        assertTrue(session.matches((byte) 7));
    }

}
