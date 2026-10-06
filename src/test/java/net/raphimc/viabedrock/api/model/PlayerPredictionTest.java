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
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import org.junit.jupiter.api.Test;

import static net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData.*;
import static org.junit.jupiter.api.Assertions.*;

class PlayerPredictionTest {

    @Test
    void preservesMotionAndPoseAcrossTheVersionedWireFormat() {
        final var buffer = Unpooled.buffer();
        try {
            final var frame = new PlayerPrediction(new Position3f(-6.5F, 101.86157F, 1.5F),
                    new Position3f(0.125F, -0.022315647F, -0.25F), true, true, false, true);
            PlayerPrediction.TYPE.write(buffer, frame);
            assertEquals(frame, PlayerPrediction.TYPE.read(buffer));
            assertFalse(buffer.isReadable());
            for (final int revision : new int[]{1, 2, 4}) {
                buffer.clear();
                Types.VAR_INT.writePrimitive(buffer, revision);
                Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
                assertThrows(IllegalArgumentException.class, () -> PlayerPrediction.TYPE.read(buffer));
            }
            buffer.clear();
            Types.VAR_INT.writePrimitive(buffer, 3);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION + 1);
            assertThrows(IllegalArgumentException.class, () -> PlayerPrediction.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsNonFiniteMotionAndUnknownPoseFlags() {
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new PlayerPrediction(Position3f.ZERO,
                    new Position3f(0F, invalid, 0F), false, false, false, false));
            assertThrows(IllegalArgumentException.class, () -> new PlayerPrediction(
                    new Position3f(invalid, 0F, 0F), Position3f.ZERO, false, false, false, false));
        }
        final var buffer = Unpooled.buffer();
        try {
            PlayerPrediction.TYPE.write(buffer, frame(Position3f.ZERO, false));
            buffer.setByte(buffer.writerIndex() - 1, 16);
            assertThrows(IllegalArgumentException.class, () -> PlayerPrediction.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void preservesIndependentPoseCollisionAndJumpEventsInStationaryFrames() {
        final var buffer = Unpooled.buffer();
        try {
            for (int flags = 0; flags < 16; flags++) {
                final var frame = new PlayerPrediction(Position3f.ZERO, Position3f.ZERO,
                        (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0);
                PlayerPrediction.TYPE.write(buffer, frame);
                assertEquals(frame, PlayerPrediction.TYPE.read(buffer));
                buffer.clear();
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    void consumesOnlyOneMatchingFrameAndDiscardsTeleportStaleness() {
        final var storage = new PlayerPredictionStorage();
        final var frame = new PlayerPrediction(new Position3f(0.5F, 101F, 0.5F), Position3f.ZERO,
                false, false, false, true);
        storage.record(frame);
        assertEquals(frame, storage.take(frame.position().add(0F, 0.00001F, 0F)));
        assertNull(storage.take(frame.position()));
        storage.record(frame);
        assertNull(storage.take(frame.position().add(0F, 5F, 0F)));
        assertNull(storage.take(frame.position()));
        final var replacement = frame(frame.position(), false);
        storage.record(frame);
        storage.record(replacement);
        assertEquals(replacement, storage.take(frame.position()));
    }

    @Test
    void emitsSwimmingEdgesOnceAndKeepsConnectionsIndependent() {
        final var storage = new PlayerPredictionStorage();
        assertNull(storage.swimmingTransition(false));
        assertEquals(StartSwimming, storage.swimmingTransition(true));
        assertNull(storage.swimmingTransition(true));
        assertEquals(StopSwimming, storage.swimmingTransition(false));
        assertNull(new PlayerPredictionStorage().swimmingTransition(false));
    }

    private static PlayerPrediction frame(final Position3f position, final boolean swimming) {
        return new PlayerPrediction(position, new Position3f(0F, -0.022315647F, 0F), swimming, false, false, false);
    }

}
