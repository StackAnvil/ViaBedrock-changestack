/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NativeFishingBiteTest {

    @Test
    void preservesSpawnIdentityAndRejectsInvalidBodies() {
        final var expected = new NativeFishingBite(Integer.MAX_VALUE, UUID.randomUUID());
        final var buffer = Unpooled.buffer();
        try {
            NativeFishingBite.TYPE.write(buffer, expected);
            assertEquals(expected, NativeFishingBite.TYPE.read(buffer));
            buffer.clear();
            NativeFishingBite.TYPE.write(buffer, expected);
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeFishingBite.TYPE.read(buffer));
            buffer.clear();
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION + 1);
            assertThrows(IllegalArgumentException.class, () -> NativeFishingBite.TYPE.read(buffer));
            buffer.clear();
            Types.VAR_INT.writePrimitive(buffer, 2);
            assertThrows(IllegalArgumentException.class, () -> NativeFishingBite.TYPE.read(buffer));
            buffer.clear();
            buffer.writeZero(33);
            assertThrows(IllegalArgumentException.class, () -> NativeFishingBite.TYPE.read(buffer));
            assertThrows(IllegalArgumentException.class, () -> new NativeFishingBite(0, expected.uuid()));
            assertThrows(IllegalArgumentException.class, () -> new NativeFishingBite(-1, expected.uuid()));
        } finally {
            buffer.release();
        }
    }

    @Test
    void matchesNativeFloatAdditionForExistingMotion() {
        final double[] input = {0D, -0D, 0.4D, -0.4D, 1D, -1D, 0.00001D, -0.00001D};
        final int[] nativeBits = {0xBF000000, 0xBF000000, 0xBDCCCCCC, 0xBF666666,
            0x3F000000, 0xBFC00000, 0xBEFFFEB0, 0xBF0000A8};
        for (int index = 0; index < input.length; index++) {
            assertEquals(nativeBits[index], Float.floatToRawIntBits(NativeFishingBite.verticalVelocity(input[index])));
        }
    }

}
