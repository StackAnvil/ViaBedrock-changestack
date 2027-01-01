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
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class NativeCookingActionResultTest {

    @Test
    void responsesPreserveRequestIdentityAndRequireCompleteStrictFlags() {
        for (final var mode : NativeCookingAction.Mode.values()) {
            for (final int phase : new int[]{0, 1, 2}) {
                final var action = new NativeCookingAction(255, Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE,
                        Long.MAX_VALUE, Long.MAX_VALUE, Integer.MAX_VALUE, mode, 1, phase, Long.MAX_VALUE);
                for (final boolean accepted : new boolean[]{false, true}) {
                    for (final boolean current : new boolean[]{false, true}) {
                        final var result = new NativeCookingActionResult(action, accepted, current);
                        final var wire = Unpooled.buffer();
                        try {
                            NativeCookingActionResult.TYPE.write(wire, result);
                            final var valid = wire.copy();
                            try {
                                assertEquals(result, NativeCookingActionResult.TYPE.read(valid));
                                assertFalse(valid.isReadable());
                            } finally {
                                valid.release();
                            }
                            for (int length = 0; length < wire.readableBytes(); length++) {
                                final var partial = wire.copy(0, length);
                                try {
                                    assertThrows(RuntimeException.class, () -> NativeCookingActionResult.TYPE.read(partial));
                                } finally {
                                    partial.release();
                                }
                            }
                            for (int flag = wire.writerIndex() - 2; flag < wire.writerIndex(); flag++) {
                                final var malformed = wire.copy();
                                try {
                                    malformed.setByte(flag, 2);
                                    assertThrows(IllegalArgumentException.class, () -> NativeCookingActionResult.TYPE.read(malformed));
                                } finally {
                                    malformed.release();
                                }
                            }
                            wire.writeByte(0);
                            assertThrows(RuntimeException.class, () -> NativeCookingActionResult.TYPE.read(wire));
                            wire.clear().writeZero(NativeCookingAction.MAX_ENCODED_BYTES + 3);
                            assertThrows(IllegalArgumentException.class, () -> NativeCookingActionResult.TYPE.read(wire));
                        } finally {
                            wire.release();
                        }
                    }
                }
            }
        }
    }

}
