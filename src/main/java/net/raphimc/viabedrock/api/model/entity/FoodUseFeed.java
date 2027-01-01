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

/**
 * The native client sends ActorEvent FEED for its own food use on input ticks 8, 12, 16 and so on after the use
 * starts, until the use ends. Servers rebroadcast the event so other clients draw the eating crumbs.
 */
public final class FoodUseFeed {

    static final int FIRST_TICK = 8;
    static final int INTERVAL = 4;

    private int data;
    private int ticks = -1;
    private Runnable restart;
    private Runnable queuedRestart;

    /**
     * Starts a food use.
     *
     * @param data the eaten item as {@code runtime id << 16 | aux}, the FEED event data
     */
    public void start(final int data) {
        // A new use can arrive between completion and the next input tick.
        this.restart = null;
        this.queuedRestart = null;
        this.data = data;
        this.ticks = 0;
    }

    /**
     * Starts the use that follows a server completion. Native begins counting it one input tick later than a fresh
     * use: its first FEED comes eight ticks after the completion, against seven after a fresh start.
     */
    public void restart(final int data) {
        this.data = data;
        this.ticks = -2;
    }

    /** Ends the use without a server completion, dropping a held restart. */
    public void stop() {
        this.ticks = -1;
        this.restart = null;
        this.queuedRestart = null;
    }

    /** Whether the server has not yet completed or ended the current use. */
    public boolean active() {
        return this.ticks >= 0 || this.ticks == -2;
    }

    /** Returns whether Java is already rendering this food and auxiliary value. */
    public boolean matches(final int data) {
        return this.active() && this.data == data;
    }

    /** Holds a use start until the server completes the current use. */
    public void holdRestart(final Runnable restart) {
        this.restart = restart;
    }

    /**
     * Ends the use on the server's completion and queues the held restart for the next input tick. The server sends
     * the consumed stack, with a new stack network id, right after the completion, and a restart built from the stack
     * before it is ignored.
     *
     * @param itemId the signed runtime ID from CompletedUsingItem
     * @return whether Java should finish the current use
     */
    public boolean complete(final int itemId) {
        if (this.queuedRestart != null || this.active() && (this.data >> 16) != itemId) {
            return false;
        }
        final Runnable held = this.restart;
        this.stop();
        this.queuedRestart = held;
        return held == null;
    }

    /** Returns the restart queued by the last completion once, or null. */
    public Runnable takeQueuedRestart() {
        final Runnable queued = this.queuedRestart;
        this.queuedRestart = null;
        return queued;
    }

    /** Advances one input tick and returns the FEED data to send on this tick, or null. */
    public Integer tick() {
        if (this.ticks == -2) {
            this.ticks = 0;
            return null;
        }
        if (this.ticks < 0) {
            return null;
        }
        this.ticks++;
        return this.ticks >= FIRST_TICK && this.ticks % INTERVAL == 0 ? this.data : null;
    }

}
