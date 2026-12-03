/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MatchmakingQueueTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void popupTimeCountsWholeSecondsFromTheLatestQueueState() {
        final MatchmakingQueue queue = new MatchmakingQueue();
        assertTrue(queue.enter("In queue: Bed Wars", 0));
        assertEquals("00:00", queue.timer());
        assertFalse(queue.tick(SECOND - 1), "the time changes only on a whole second");
        assertTrue(queue.tick(65 * SECOND));
        assertEquals("01:05", queue.timer());

        // A repeated in-queue state keeps the popup and restarts the clock, as the native state handler does.
        assertFalse(queue.enter("In queue: Sky Wars", 70 * SECOND));
        assertEquals("00:00", queue.timer());
        assertEquals("In queue: Sky Wars", queue.title());

        assertTrue(queue.leave());
        assertFalse(queue.tick(200 * SECOND), "the time stops once the queue ends");
        assertFalse(queue.leave());
    }

    @Test
    void timerPadsMinutesBelowTenAndSecondsBelowTen() {
        assertEquals("09:59", MatchmakingQueue.timer(599));
        assertEquals("10:00", MatchmakingQueue.timer(600));
        assertEquals("62:05", MatchmakingQueue.timer(3725));
    }

}
