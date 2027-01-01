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

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

/**
 * Keeps the most recent client performance history: one summary per second, slow frames, and screen, loading and
 * connection events. It holds only timers and JVM counters, so a saved report carries no chat, addresses or packets.
 */
final class PerformanceHistory {

    static final long SLOW_FRAME_NANOS = 50_000_000L;
    private static final long SECOND = 1_000_000_000L;
    private static final int MAX_EVENTS = 256;
    private static final int MAX_SLOW_FRAMES = 64;

    private final int seconds;
    private final Deque<Second> summaries = new ArrayDeque<>();
    private final Deque<SlowFrame> slowFrames = new ArrayDeque<>();
    private final Deque<Event> events = new ArrayDeque<>();
    private long[] intervals = new long[256];
    private int count;
    private boolean started;
    private long previousFrame;
    private long windowStart;
    private Counters windowCounters;

    PerformanceHistory(final int seconds) {
        this.seconds = seconds;
    }

    /** Records one presented frame. Counters are read only when a one-second summary closes. */
    void frame(final long nanos, final long epochMillis, final Supplier<Counters> counters) {
        if (!this.started) {
            this.started = true;
            this.previousFrame = nanos;
            this.windowStart = nanos;
            this.windowCounters = counters.get();
            return;
        }
        final long interval = nanos - this.previousFrame;
        this.previousFrame = nanos;
        if (this.count == this.intervals.length) {
            this.intervals = Arrays.copyOf(this.intervals, this.count * 2);
        }
        this.intervals[this.count++] = interval;
        if (interval > SLOW_FRAME_NANOS) {
            this.slowFrames.addLast(new SlowFrame(epochMillis, millis(interval)));
            if (this.slowFrames.size() > MAX_SLOW_FRAMES) {
                this.slowFrames.removeFirst();
            }
        }
        if (nanos - this.windowStart >= SECOND) {
            this.close(nanos, epochMillis, counters.get());
        }
        this.prune(epochMillis);
    }

    void event(final long epochMillis, final String kind, final String detail) {
        this.events.addLast(new Event(epochMillis, kind, detail));
        if (this.events.size() > MAX_EVENTS) {
            this.events.removeFirst();
        }
        this.prune(epochMillis);
    }

    List<Second> seconds() {
        return List.copyOf(this.summaries);
    }

    List<SlowFrame> slowFrames() {
        return List.copyOf(this.slowFrames);
    }

    List<Event> events() {
        return List.copyOf(this.events);
    }

    private void close(final long nanos, final long epochMillis, final Counters now) {
        final long[] sorted = Arrays.copyOf(this.intervals, this.count);
        Arrays.sort(sorted);
        int slow = 0;
        for (final long interval : sorted) {
            if (interval > SLOW_FRAME_NANOS) {
                slow++;
            }
        }
        final long elapsed = nanos - this.windowStart;
        final Counters start = this.windowCounters;
        this.summaries.addLast(new Second(epochMillis, this.count, Math.round(this.count * 10D * SECOND / elapsed) / 10D,
            millis(percentile(sorted, .5)), millis(percentile(sorted, .99)), millis(sorted.length == 0 ? 0 : sorted[sorted.length - 1]),
            slow, Math.round((now.cpuNanos() - start.cpuNanos()) * 100D / elapsed) / 100D, now.heapUsedBytes() >> 20,
            now.heapCommittedBytes() >> 20, now.gcCount() - start.gcCount(), now.gcMillis() - start.gcMillis()));
        while (this.summaries.size() > this.seconds) {
            this.summaries.removeFirst();
        }
        this.count = 0;
        this.windowStart = nanos;
        this.windowCounters = now;
    }

    private void prune(final long epochMillis) {
        final long oldest = epochMillis - this.seconds * 1000L;
        while (!this.slowFrames.isEmpty() && this.slowFrames.peekFirst().epochMillis() < oldest) {
            this.slowFrames.removeFirst();
        }
        while (!this.events.isEmpty() && this.events.peekFirst().epochMillis() < oldest) {
            this.events.removeFirst();
        }
    }

    private static long percentile(final long[] sorted, final double fraction) {
        if (sorted.length == 0) {
            return 0;
        }
        return sorted[Math.min(sorted.length - 1, (int) Math.ceil(fraction * sorted.length) - 1)];
    }

    private static double millis(final long nanos) {
        return Math.round(nanos / 1_000D) / 1_000D;
    }

    record Counters(long cpuNanos, long gcCount, long gcMillis, long heapUsedBytes, long heapCommittedBytes) {
    }

    record Second(long epochMillis, int frames, double fps, double p50Ms, double p99Ms, double maxMs, int slowFrames,
                  double cpuCores, long heapUsedMb, long heapCommittedMb, long gcCount, long gcMillis) {
    }

    record SlowFrame(long epochMillis, double ms) {
    }

    record Event(long epochMillis, String kind, String detail) {
    }

}
