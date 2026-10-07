/*
 * This file is part of ViaBedrock - https://github.com/ViaVersionAddons/ViaBedrock
 * Copyright (C) 2026 ViaVersion and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MovementEffectTest {

    @Test
    void expiresAgainstTheOriginalFrameInsteadOfReceiptTime() {
        final MovementEffect effect = new MovementEffect(10, 0, 20, 81, 7);
        assertFalse(effect.activeAt(6));
        assertTrue(effect.activeAt(7));
        assertTrue(effect.activeAt(26));
        assertFalse(effect.activeAt(27));
        assertFalse(effect.activeAt(100));
        assertFalse(new MovementEffect(10, 0, 20, 81, -1).activeAt(7));
        assertTrue(new MovementEffect(10, 0, -1, 81, 7).activeAt(Long.MAX_VALUE));
        assertTrue(new MovementEffect(10, 0, -1, 81, -1).activeAt(Long.MAX_VALUE));
        assertFalse(new MovementEffect(10, 0, 0, 81, 7).activeAt(7));
        assertFalse(new MovementEffect(10, 0, -2, 81, 7).activeAt(7));
    }

    @Test
    void preservesSignedDurationsUnsignedTickBitsAndMissingFrameBindings() {
        final var buffer = Unpooled.buffer();
        try {
            for (int type : new int[]{0, 1, 2, 900}) {
                for (int duration : new int[]{-1, 0, 1, Integer.MAX_VALUE}) {
                    for (long tick : new long[]{0, 127, 128, Long.MIN_VALUE, -1}) {
                        for (long frame : new long[]{-1, 0, Long.MAX_VALUE}) {
                            final MovementEffect effect = new MovementEffect(99, type, duration, tick, frame);
                            MovementEffect.TYPE.write(buffer, effect);
                            assertEquals(effect, MovementEffect.TYPE.read(buffer));
                            assertFalse(buffer.isReadable());
                            buffer.clear();
                        }
                    }
                }
            }
        } finally {
            buffer.release();
        }
    }

}
