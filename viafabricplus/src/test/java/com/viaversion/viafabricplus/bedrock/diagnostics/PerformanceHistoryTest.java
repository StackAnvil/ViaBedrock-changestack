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
package com.viaversion.viafabricplus.bedrock.diagnostics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PerformanceHistoryTest {

    private static final long MS = 1_000_000L;

    @Test
    void aSecondSummarizesItsFramesCpuAndCollections() {
        final var history = new PerformanceHistory(60);
        final var start = new PerformanceHistory.Counters(0, 4, 30, 100L << 20, 512L << 20);
        final var end = new PerformanceHistory.Counters(500 * MS, 6, 42, 300L << 20, 512L << 20);
        history.frame(0, 0, () -> start);
        // Nine 10 ms frames, one 120 ms hitch, then frames until the second closes.
        long now = 0;
        for (int i = 0; i < 9; i++) {
            history.frame(now += 10 * MS, now / MS, () -> end);
        }
        history.frame(now += 120 * MS, now / MS, () -> end);
        while (now < 1000 * MS) {
            history.frame(now += 10 * MS, now / MS, () -> end);
        }

        final var second = history.seconds().getFirst();
        assertEquals(1, history.seconds().size());
        assertEquals(89, second.frames());
        assertEquals(89.0, second.fps());
        assertEquals(10.0, second.p50Ms());
        assertEquals(120.0, second.maxMs());
        assertEquals(1, second.slowFrames());
        assertEquals(.5, second.cpuCores());
        assertEquals(2, second.gcCount());
        assertEquals(12, second.gcMillis());
        assertEquals(300, second.heapUsedMb());
        assertEquals(List.of(new PerformanceHistory.SlowFrame(210, 120.0)), history.slowFrames());
    }

    @Test
    void onlyTheConfiguredWindowIsKept() {
        final var history = new PerformanceHistory(3);
        final var counters = new PerformanceHistory.Counters(0, 0, 0, 0, 0);
        history.event(0, "screen", "TitleScreen");
        long now = 0;
        history.frame(now, 0, () -> counters);
        // Two 500 ms frames per second for ten seconds.
        while (now < 10_000 * MS) {
            history.frame(now += 500 * MS, now / MS, () -> counters);
        }
        history.event(now / MS, "screen", "LevelLoadingScreen");

        assertEquals(3, history.seconds().size());
        assertEquals(10_000, history.seconds().getLast().epochMillis());
        assertEquals(List.of(new PerformanceHistory.Event(10_000, "screen", "LevelLoadingScreen")), history.events());
        assertEquals(7_000, history.slowFrames().getFirst().epochMillis());
        assertEquals(7, history.slowFrames().size());
    }

}
