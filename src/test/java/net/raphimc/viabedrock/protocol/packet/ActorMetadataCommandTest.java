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
package net.raphimc.viabedrock.protocol.packet;

import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.ActorMetadataCommand;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.PlayerUpdateTiming;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ActorMetadataCommandTest {

    @Test
    void rewindsExpiredTicksButNeverBridgesMissingInputBindings() {
        final var predictions = history();
        assertEquals(21, predictions.metadataTiming(99).followingFrame());
        assertNull(predictions.metadataTiming(0));
        assertNull(predictions.metadataTiming(101));
        assertNull(predictions.metadataTiming(102));
        assertNull(predictions.metadataTiming(104));
        assertNull(predictions.metadataTiming(-1));
    }

    @Test
    void clearsOneFlagWordWithoutReplacingOtherHistoricalFieldsOrAnotherLifetime() {
        final var target = new PlayerUpdateTiming(1, UUID.randomUUID(), UUID.randomUUID(), history().metadataTiming(103));
        final var command = new ActorMetadataCommand(target, -1, 0L, null, null, .5F);
        final var buffer = Unpooled.buffer();
        try {
            ActorMetadataCommand.TYPE.write(buffer, command);
            final var received = ActorMetadataCommand.TYPE.read(buffer);
            final var before = new NativeActorMessage.Snapshot(target.uuid(), target.lifetime(), true, 1, "minecraft:player",
                    "test", 1F, Set.of(ActorFlags.HAS_GRAVITY, ActorFlags.CRAWLING), 0, 0, null, Map.of());
            final var after = received.apply(before);
            assertEquals(Set.of(ActorFlags.CRAWLING), after.flags());
            assertEquals(.5F, after.scale());
            assertTrue(before.flags().contains(ActorFlags.HAS_GRAVITY));
            final var stale = new NativeActorMessage.Snapshot(target.uuid(), UUID.randomUUID(), true, 1, "minecraft:player",
                    "test", 1F, Set.of(), 0, 0, null, Map.of());
            assertThrows(IllegalArgumentException.class, () -> received.apply(stale));
        } finally {
            buffer.release();
        }
    }

    private static PlayerPredictionStorage history() {
        final var predictions = new PlayerPredictionStorage();
        for (int frame = 20; frame <= 24; frame++) {
            predictions.remember(frame + 80, frame == 22 ? null : new PlayerPrediction(frame, Position3f.ZERO, Position3f.ZERO,
                    PlayerPosture.STANDING, false, false, false, false, 1F, false, false));
        }
        return predictions;
    }

}
