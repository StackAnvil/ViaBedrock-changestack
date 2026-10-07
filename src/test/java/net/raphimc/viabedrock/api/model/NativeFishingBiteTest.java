/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.model.Position3f;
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

    @Test
    void preservesNativeSurfaceFloorAndUnnormalizedWidthVector() {
        final float[] minY = {-3.75F, -3F, -0.01F, 0F, 0.99F, 4.25F};
        final float[] surface = {-3F, -2F, 0F, 1F, 1F, 5F};
        final float[] width = {0.125F, 0.25F, 0.5F, 1F, 2F};
        final float[] directionX = {3.5F, 6F, 11F, 21F, 41F};
        final Position3f position = new Position3f(12.5F, 7F, -21.25F);
        for (int height = 0; height < minY.length; height++) {
            final Position3f origin = NativeFishingBite.particleOrigin(position, minY[height]);
            assertEquals(new Position3f(position.x(), surface[height], position.z()), origin);
            for (int size = 0; size < width.length; size++) {
                assertEquals(new Position3f(directionX[size], 0F, width[size]), NativeFishingBite.particleDirection(width[size]));
            }
        }
    }

}
