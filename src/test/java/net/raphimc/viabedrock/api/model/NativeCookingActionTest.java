/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class NativeCookingActionTest {

    @Test
    void snapshotIdentitiesRoundTripWithoutNarrowingAndRejectIncompleteEnvelopes() {
        for (final var mode : NativeCookingAction.Mode.values()) {
            for (final var action : List.of(new NativeCookingAction(0, 1, 1, 0, 0, 0, 0, mode, 1),
                    new NativeCookingAction(255, Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE,
                            Long.MAX_VALUE, Long.MAX_VALUE, Integer.MAX_VALUE, mode, Long.MAX_VALUE))) {
                final var wire = Unpooled.buffer();
                try {
                    NativeCookingAction.TYPE.write(wire, action);
                    for (int length = 0; length < wire.readableBytes(); length++) {
                        final var partial = wire.copy(0, length);
                        try {
                            assertThrows(RuntimeException.class, () -> NativeCookingAction.TYPE.read(partial));
                        } finally {
                            partial.release();
                        }
                    }
                    final var valid = wire.copy();
                    try {
                        assertEquals(action, NativeCookingAction.TYPE.read(valid));
                        assertFalse(valid.isReadable());
                    } finally {
                        valid.release();
                    }
                    wire.writeByte(0);
                    assertThrows(IllegalArgumentException.class, () -> NativeCookingAction.TYPE.read(wire));
                    wire.readerIndex(0);
                    wire.writerIndex(wire.writerIndex() - 1);
                    wire.setByte(0, 2);
                    assertThrows(IllegalArgumentException.class, () -> NativeCookingAction.TYPE.read(wire));
                    wire.clear();
                    Types.VAR_INT.writePrimitive(wire, 3);
                    Types.VAR_INT.writePrimitive(wire, 0);
                    assertThrows(IllegalArgumentException.class, () -> NativeCookingAction.TYPE.read(wire));
                    wire.clear();
                    wire.writeZero(82);
                    assertThrows(IllegalArgumentException.class, () -> NativeCookingAction.TYPE.read(wire));
                } finally {
                    wire.release();
                }
            }
        }
    }

    @Test
    void invalidWireIdentitiesNeverBecomeSelections() {
        for (final long[] identity : List.of(new long[]{-1, 1, 1, 0, 0, 0, 0, 1},
                new long[]{256, 1, 1, 0, 0, 0, 0, 1}, new long[]{0, 0, 1, 0, 0, 0, 0, 1},
                new long[]{0, 1, 0, 0, 0, 0, 0, 1}, new long[]{0, 1, 1, -1, 0, 0, 0, 1},
                new long[]{0, 1, 1, 0, -1, 0, 0, 1}, new long[]{0, 1, 1, 0, 0, -1, 0, 1},
                new long[]{0, 1, 1, 0, 0, 0, -1, 1},
                new long[]{0, 1, 1, 0, 0, 0, 0, 0}, new long[]{0, 1, 1, 0, 0, 0, 0, -1})) {
            final var wire = Unpooled.buffer();
            try {
                Types.VAR_INT.writePrimitive(wire, 3);
                Types.VAR_INT.writePrimitive(wire, net.raphimc.viabedrock.protocol.data.ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
                Types.VAR_INT.writePrimitive(wire, (int) identity[0]);
                for (int field = 1; field < 6; field++) {
                    Types.VAR_LONG.writePrimitive(wire, identity[field]);
                }
                Types.VAR_INT.writePrimitive(wire, (int) identity[6]);
                wire.writeByte(0);
                Types.VAR_LONG.writePrimitive(wire, identity[7]);
                assertThrows(IllegalArgumentException.class, () -> NativeCookingAction.TYPE.read(wire));
            } finally {
                wire.release();
            }
        }
    }

    @Test
    void unknownOrMissingInputModesCannotBecomePrimaryActions() {
        final var action = new NativeCookingAction(0, 1, 1, 0, 0, 0, 0, NativeCookingAction.Mode.PRIMARY, 1);
        for (final int mode : new int[]{3, 255}) {
            final var wire = Unpooled.buffer();
            try {
                NativeCookingAction.TYPE.write(wire, action);
                wire.setByte(wire.writerIndex() - 2, mode);
                assertThrows(IllegalArgumentException.class, () -> NativeCookingAction.TYPE.read(wire));
            } finally {
                wire.release();
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new NativeCookingAction(0, 1, 1, 0, 0, 0, 0, null, 1));
    }

}
