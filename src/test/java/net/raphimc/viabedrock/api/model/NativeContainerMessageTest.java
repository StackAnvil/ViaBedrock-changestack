/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeContainerMessageTest {

    @Test
    void roundTripsNegotiatedMenuFamiliesAndUnicodeWithoutInventorySnapshots() {
        for (final var kind : ContainerUi.Kind.values()) {
            final var message = new NativeContainerMessage(7, Long.MAX_VALUE, kind, "§aTitle 😀", "{\"definitions\":{}}", kind.initialData());
            final var buffer = Unpooled.buffer();
            try {
                NativeContainerMessage.WORKSTATIONS_TYPE.write(buffer, message);
                assertEquals(message, NativeContainerMessage.WORKSTATIONS_TYPE.read(buffer));
                assertFalse(buffer.isReadable());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void rejectsAdditionalFamiliesBeforeWritingToOlderChannels() {
        for (final var kind : ContainerUi.Kind.values()) {
            final var message = new NativeContainerMessage(7, 1, kind, "", "{}", kind.initialData());
            for (final var entry : Map.of(1, NativeContainerMessage.TYPE, 2, NativeContainerMessage.CURRENT_TYPE,
                    3, NativeContainerMessage.FAMILIES_TYPE).entrySet()) {
                final var codec = entry.getValue();
                final var buffer = Unpooled.buffer();
                try {
                    if (kind.minimumFormat() <= entry.getKey()) {
                        codec.write(buffer, message);
                        assertEquals(message, codec.read(buffer));
                    } else {
                        assertThrows(IllegalArgumentException.class, () -> codec.write(buffer, message));
                        assertEquals(0, buffer.readableBytes());
                    }
                } finally {
                    buffer.release();
                }
            }
        }
    }

    @Test
    void rejectsEveryTruncationTrailingBytesAndWrongProtocol() {
        final var source = Unpooled.buffer();
        try {
            NativeContainerMessage.TYPE.write(source, new NativeContainerMessage(7, 1, ContainerUi.Kind.CHEST_3_ROWS, "Title", "{}", List.of()));
            for (int length = 0; length < source.readableBytes(); length++) {
                final var truncated = source.copy(0, length);
                try {
                    assertThrows(RuntimeException.class, () -> NativeContainerMessage.TYPE.read(truncated));
                } finally {
                    truncated.release();
                }
            }
            source.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeContainerMessage.TYPE.read(source));
            source.readerIndex(0);
            source.setByte(0, 2);
            assertThrows(IllegalArgumentException.class, () -> NativeContainerMessage.TYPE.read(source));
            source.readerIndex(0);
            source.setByte(0, 1);
            source.setByte(1, 0);
            assertThrows(IllegalArgumentException.class, () -> NativeContainerMessage.TYPE.read(source));
        } finally {
            source.release();
        }
    }

    @Test
    void invalidIdentitiesAndCombinedUtfBudgetFailBeforeWriting() {
        final var buffer = Unpooled.buffer();
        try {
            assertThrows(IllegalArgumentException.class, () -> new NativeContainerMessage(-1, 1, ContainerUi.Kind.CHEST_3_ROWS, "", "{}", List.of()));
            assertThrows(IllegalArgumentException.class, () -> new NativeContainerMessage(7, 0, ContainerUi.Kind.CHEST_3_ROWS, "", "{}", List.of()));
            assertThrows(IllegalArgumentException.class, () -> NativeContainerMessage.TYPE.write(buffer,
                    new NativeContainerMessage(7, 1, ContainerUi.Kind.CHEST_3_ROWS, "é".repeat(4097), "{}", List.of())));
            assertThrows(IllegalArgumentException.class, () -> NativeContainerMessage.TYPE.write(buffer,
                    new NativeContainerMessage(7, 1, ContainerUi.Kind.CHEST_3_ROWS, "Title", "é".repeat(NativeContainerMessage.MAX_PAYLOAD_BYTES / 2), List.of())));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

}
