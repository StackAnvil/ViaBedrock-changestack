/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.model;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnimateEntityTest {

    @Test
    void matchesNativeFieldOrderAndRetainsUnsignedRuntimeIds() {
        final var buffer = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(buffer, "animation.fixture.raise");
            BedrockTypes.STRING.write(buffer, "default");
            BedrockTypes.STRING.write(buffer, "q.state_time > 2");
            buffer.writeIntLE(1);
            BedrockTypes.STRING.write(buffer, "fixture.slot");
            buffer.writeFloatLE(1.25F);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(buffer, 3);
            for (long id : new long[]{9, Long.MIN_VALUE, -1}) {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(buffer, id);
            }
            final byte[] expected = new byte[buffer.readableBytes()];
            buffer.getBytes(0, expected);
            final var decoded = AnimateEntity.TYPE.read(buffer);
            assertEquals(List.of(9L, Long.MIN_VALUE, -1L), decoded.runtimeIds());
            assertEquals(1, decoded.command().stopExpressionVersion());
            assertEquals(1.25F, decoded.command().blendOutTime());
            assertFalse(buffer.isReadable());
            buffer.clear();
            AnimateEntity.TYPE.write(buffer, decoded);
            final byte[] actual = new byte[buffer.readableBytes()];
            buffer.readBytes(actual);
            assertArrayEquals(expected, actual);
            for (int length = 0; length < expected.length; length++) {
                buffer.clear().writeBytes(expected, 0, length);
                assertThrows(RuntimeException.class, () -> AnimateEntity.TYPE.read(buffer));
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsImpossibleTargetCountsAndCopiesTheCallerList() {
        final var command = new ActorAnimationCommand("", "", "", -1, "", -0F);
        final List<Long> ids = new ArrayList<>(List.of(1L));
        final var value = new AnimateEntity(command, ids);
        ids.clear();
        assertEquals(List.of(1L), value.runtimeIds());
        final var buffer = Unpooled.buffer();
        try {
            ActorAnimationCommand.TYPE.write(buffer, command);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(buffer, Integer.MAX_VALUE);
            assertThrows(IllegalArgumentException.class, () -> AnimateEntity.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

}
