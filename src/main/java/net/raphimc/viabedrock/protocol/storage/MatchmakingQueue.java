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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;

/**
 * A frontend installs this storage when joining a server with a matchmaking context.
 * An incoming state packet cannot establish that context on a direct connection.
 *
 * The native MatchmakingQueueState. The Matchmaking state handler (0x1421f7810) stores the in-queue title and restarts
 * the queue clock. The toast controller (0x14523fe92) shows the whole seconds since that start while the state is
 * in queue.
 */
public final class MatchmakingQueue implements StorableObject {

    private final StockNotice notice = new StockNotice();

    private String title = "";
    private boolean queued;
    private long startNanos;
    private int seconds;

    public StockNotice notice() {
        return this.notice;
    }

    /** Enters the queue or restarts its clock. Returns true when the popup was hidden. */
    public boolean enter(final String title, final long nowNanos) {
        final boolean hidden = !this.queued;
        this.queued = true;
        this.title = title;
        this.startNanos = nowNanos;
        this.seconds = 0;
        return hidden;
    }

    /** Leaves the queue. Returns true when the popup was shown. The popup slides out with its last title and time. */
    public boolean leave() {
        final boolean shown = this.queued;
        this.queued = false;
        return shown;
    }

    /** Returns true when the shown elapsed time changed. */
    public boolean tick(final long nowNanos) {
        if (!this.queued) {
            return false;
        }
        final int seconds = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, (nowNanos - this.startNanos) / 1_000_000_000L));
        if (seconds == this.seconds) {
            return false;
        }
        this.seconds = seconds;
        return true;
    }

    public boolean inQueue() {
        return this.queued;
    }

    public String title() {
        return this.title;
    }

    /** The native MM:SS subtitle. Minutes keep growing past an hour. */
    public String timer() {
        return timer(this.seconds);
    }

    static String timer(final int seconds) {
        final int minutes = seconds / 60;
        final int rest = seconds % 60;
        return (seconds < 600 ? "0" : "") + minutes + ":" + (rest < 10 ? "0" : "") + rest;
    }

}
