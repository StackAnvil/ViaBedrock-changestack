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

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;

import org.junit.jupiter.api.Test;

final class NativeContainerActionTest {

    @Test
    void bindsEachActionToItsMenuLifetimeAndRejectsPartialOrExtraFields() {
        for (final var mode : NativeContainerAction.Mode.values()) {
            final var action =
                    new NativeContainerAction(
                            6,
                            30,
                            7,
                            mode,
                            mode == NativeContainerAction.Mode.AUTO_PLACE_ONE ? 9 : -1);
            final var buffer = Unpooled.buffer();
            try {
                NativeContainerAction.TYPE.write(buffer, action);
                final int length = buffer.readableBytes();
                final var valid = buffer.copy();
                try {
                    assertEquals(action, NativeContainerAction.TYPE.read(valid));
                } finally {
                    valid.release();
                }
                for (int size = 0; size < length; size++) {
                    final var partial = buffer.copy(0, size);
                    try {
                        assertThrows(
                                RuntimeException.class,
                                () -> NativeContainerAction.TYPE.read(partial));
                    } finally {
                        partial.release();
                    }
                }
                buffer.writeByte(0);
                assertThrows(
                        IllegalArgumentException.class,
                        () -> NativeContainerAction.TYPE.read(buffer));
            } finally {
                buffer.release();
            }
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> new NativeContainerAction(6, 0, 0, NativeContainerAction.Mode.ACTIVATE, -1));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new NativeContainerAction(
                                6, 1, 0, NativeContainerAction.Mode.AUTO_PLACE_ONE,
                                ContainerUi.Kind.MAX_LOGICAL_SLOTS));
        // Logical slots keep their full index on this channel; the core encodes the request byte.
        assertEquals(487, new NativeContainerAction(6, 1, 0, NativeContainerAction.Mode.AUTO_PLACE_ONE, 487).sourceSlot());
    }

    @Test
    void acknowledgmentCannotCarryAnUnknownBooleanOrAnotherFormat() {
        final var status = new NativeContainerStatus(6, 30, false);
        final var buffer = Unpooled.buffer();
        try {
            NativeContainerStatus.TYPE.write(buffer, status);
            final var valid = buffer.copy();
            try {
                assertEquals(status, NativeContainerStatus.TYPE.read(valid));
            } finally {
                valid.release();
            }
            buffer.setByte(buffer.writerIndex() - 1, 2);
            assertThrows(
                    IllegalArgumentException.class, () -> NativeContainerStatus.TYPE.read(buffer));
            buffer.readerIndex(0);
            buffer.setByte(0, 2);
            assertThrows(
                    IllegalArgumentException.class, () -> NativeContainerStatus.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

}
