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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.model.ActorAnimationCommand;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeAnimationMessageTest {

    @Test
    void retainsCommandsAndActorLifetimesWithImmutableTargets() {
        final List<NativeAnimationMessage.Target> targets = new ArrayList<>(List.of(
                new NativeAnimationMessage.Target(UUID.randomUUID(), UUID.randomUUID(), true),
                new NativeAnimationMessage.Target(UUID.randomUUID(), UUID.randomUUID(), false)));
        final var command = new ActorAnimationCommand("fixture", "next", "q.state_time > 2", 1, "slot", .75F);
        final var message = new NativeAnimationMessage(command, targets);
        targets.clear();
        assertEquals(2, message.targets().size());
        final var buffer = Unpooled.buffer();
        try {
            NativeAnimationMessage.TYPE.write(buffer, message);
            final byte[] valid = new byte[buffer.readableBytes()];
            buffer.getBytes(0, valid);
            assertEquals(message, NativeAnimationMessage.TYPE.read(buffer));
            assertFalse(buffer.isReadable());
            for (int length = 0; length < valid.length; length++) {
                buffer.clear().writeBytes(valid, 0, length);
                assertThrows(RuntimeException.class, () -> NativeAnimationMessage.TYPE.read(buffer));
            }
            buffer.clear().writeBytes(valid).writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeAnimationMessage.TYPE.read(buffer));
            buffer.clear().writeBytes(valid).setByte(0, 2);
            assertThrows(IllegalArgumentException.class, () -> NativeAnimationMessage.TYPE.read(buffer));
            buffer.clear().writeBytes(valid).setByte(1, 0);
            assertThrows(IllegalArgumentException.class, () -> NativeAnimationMessage.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
        assertThrows(UnsupportedOperationException.class, () -> message.targets().clear());
        assertThrows(IllegalArgumentException.class, () -> new NativeAnimationMessage(command,
                Collections.nCopies(NativeAnimationMessage.MAX_TARGETS + 1, message.targets().getFirst())));
    }

}
