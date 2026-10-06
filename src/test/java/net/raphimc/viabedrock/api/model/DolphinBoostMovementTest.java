/*
 * This file is part of ViaBedrock - https://github.com/ViaVersionAddons/ViaBedrock
 * Copyright (C) 2026 ViaVersion and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DolphinBoostMovementTest {

    @Test
    void matchesNativeBoostedSpeedAcrossEnchantmentLimitsAndAttributes() {
        final float[] speeds = {0.04F, 0.04F, 0.04F, 0.04F, 0.04F, 0.04F, 1.950672F, 20F};
        final int[] levels = {-100, 0, 1, 2, 3, 100, 0, 1};
        final int[] expected = {0x3D656041, 0x3D656041, 0x3D83126F, 0x3D9374BC, 0x3DA3D70A, 0x3DA3D70A, 0x402EC7BC, 0x42000000};
        for (int i = 0; i < speeds.length; i++) {
            assertEquals(expected[i], Float.floatToRawIntBits(DolphinBoostMovement.acceleration(speeds[i], levels[i])));
        }
    }

    @Test
    void matchesNativeDampingAndPreservesSignedZero() {
        final Position3f motion = new Position3f(0.125F, -0.5F, -1.25F);
        final Position3f standing = DolphinBoostMovement.damp(motion, false, 0.8F);
        assertEquals(0x3DCCCCCD, Float.floatToRawIntBits(standing.x()));
        assertEquals(0xBECCCCCD, Float.floatToRawIntBits(standing.y()));
        assertEquals(0xBF800000, Float.floatToRawIntBits(standing.z()));
        final Position3f sprinting = DolphinBoostMovement.damp(motion, true, 0F);
        assertEquals(0x3DE66666, Float.floatToRawIntBits(sprinting.x()));
        assertEquals(0xBECCCCCD, Float.floatToRawIntBits(sprinting.y()));
        assertEquals(0xBF900000, Float.floatToRawIntBits(sprinting.z()));
        assertEquals(0x80000000, Float.floatToRawIntBits(DolphinBoostMovement.damp(motion, false, 0F).z()));
    }

}
