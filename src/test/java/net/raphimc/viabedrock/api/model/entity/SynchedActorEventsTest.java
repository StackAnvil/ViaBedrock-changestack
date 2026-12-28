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
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.api.model.ActorSpatialCommand;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SynchedActorEventsTest {

    private static final Position3f TARGET = new Position3f(6, 0, 0);
    private final SynchedActorEvents events = new SynchedActorEvents();
    private final List<Integer> delivered = new ArrayList<>();

    @Test
    void delaysOnlyMatchingDestinationsAndLetsOtherEventsPass() {
        this.move(Position3f.ZERO, 3, 1);
        this.events.enqueue((short) 2, 1, TARGET.add(0, 0.5F, 0));
        this.events.enqueue((short) 2, 2, TARGET.add(0, 0.501F, 0));
        this.events.enqueue((short) 2, 3, TARGET);
        assertFalse(this.tick());
        assertEquals(List.of(2), this.delivered);
        for (int tick = 0; tick < 3; tick++) {
            assertFalse(this.tick());
        }
        assertEquals(List.of(2), this.delivered);
        assertTrue(this.tick());
        assertEquals(List.of(2, 1, 3), this.delivered);
    }

    @Test
    void interruptedPlayerMovementKeepsTheOriginalEventDelay() {
        final var initial = new ActorSpatialCommand(ActorSpatialCommand.Action.MOVE, 1, new UUID(0, 1), new UUID(0, 2),
                false, 0, Position3f.ZERO, (short) 0, 0, false, true, false, 0);
        this.events.movePlayer(initial, Position3f.ZERO, TARGET);
        this.events.enqueue((short) 21, 1, TARGET);
        this.tick();
        this.events.clearInterpolation();
        this.events.enqueue((short) 21, 2, Position3f.ZERO);
        this.tick();
        this.tick();
        this.tick();
        assertEquals(List.of(2), this.delivered);
        assertTrue(this.tick());
        assertEquals(List.of(2, 1), this.delivered);
    }

    @Test
    void nearbyActorsDoNotWaitAndOverflowDropsOnlyTheOldest() {
        this.move(TARGET.add(-0.5F, 0, 0), 5, 1);
        for (int id = 0; id <= 10; id++) {
            this.events.enqueue((short) 2, id, TARGET);
        }
        this.tick();
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), this.delivered);
        this.events.clearInterpolation();
        assertTrue(this.tick());
        assertEquals(10, this.delivered.size());
    }

    @Test
    void extendsAnActiveDelayButNeverRestartsAnExpiredOne() {
        this.move(Position3f.ZERO, 3, 1);
        this.events.enqueue((short) 2, -42, TARGET);
        this.tick();
        this.move(Position3f.ZERO, 4, 2);
        this.tick();
        for (int tick = 0; tick < 4; tick++) {
            this.tick();
        }
        assertTrue(this.delivered.isEmpty());
        this.move(Position3f.ZERO, 6, 3);
        this.tick();
        assertEquals(List.of(-42), this.delivered);
    }

    private boolean tick() {
        return this.events.tick(entry -> this.delivered.add(entry.data));
    }

    private void move(final Position3f position, final int steps, final long revision) {
        this.events.move(new ActorSpatialCommand(ActorSpatialCommand.Action.MOVE, 1, new UUID(0, 1), new UUID(0, 2),
                false, revision, TARGET, (short) 0, steps, false, true, false, 0), position);
    }

}
