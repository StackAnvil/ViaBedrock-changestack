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
package net.raphimc.viabedrock.api.model.entity;

/**
 * Tracks the local FEED events rebroadcast by the server for eating and drinking.
 * Bread starts on input tick eight. Timed items use up to seven events counted back from completion.
 */
public final class FoodUseFeed {

    static final int FIRST_TICK = 8;
    static final int INTERVAL = 4;

    private int firstTick = FIRST_TICK;
    private int lastTick = Integer.MAX_VALUE;
    private boolean waitForCompletion;
    private boolean releaseHandled;
    private DrinkPhase drinkPhase = DrinkPhase.FRESH;
    private int data;
    private Integer pendingEcho;
    private int ticks = -1;
    private Runnable restart;
    private Runnable queuedRestart;

    /**
     * Starts a food use.
     *
     * @param data the eaten item as {@code runtime id << 16 | aux}, the FEED event data
     */
    public void start(final int data) {
        this.start(data, FIRST_TICK, Integer.MAX_VALUE, true);
    }

    /** Milk and potions finish locally. Food waits for the server and can queue a held restart. */
    public void startTimedUse(final int data, final int duration, final boolean food) {
        // A held use can reach us just before the final input of the previous drink.
        if (!food && !this.waitForCompletion && this.lastTick == duration && this.matches(data) && this.ticks >= duration - 1) {
            if (this.drinkPhase == DrinkPhase.REPEATED) {
                // A new use supersedes the delayed last event of a held repeat.
                this.ticks = -2;
            } else {
                this.drinkPhase = DrinkPhase.RESTART_PENDING;
            }
            return;
        }
        this.start(data, duration - 6 * INTERVAL, duration, food);
    }

    private void start(final int data, final int firstTick, final int lastTick, final boolean waitForCompletion) {
        this.firstTick = firstTick;
        this.lastTick = lastTick;
        this.waitForCompletion = waitForCompletion;
        this.releaseHandled = false;
        this.drinkPhase = DrinkPhase.FRESH;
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

    /** End a use on release or slot change. A late server flag can make Java release the same use again. */
    public void interrupt() {
        final boolean handled = this.releaseHandled || this.active() || this.awaitingDrink() || this.queuedRestart != null;
        this.stop();
        this.releaseHandled = handled;
    }

    /** Returns whether the release still belongs to the selected item. */
    public boolean release() {
        final boolean send = !this.releaseHandled;
        this.interrupt();
        return send;
    }

    /** Ends the use without a server completion, dropping a held restart. */
    public void stop() {
        this.releaseHandled = false;
        this.ticks = -1;
        this.drinkPhase = DrinkPhase.FRESH;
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

    /** The last predicted event can arrive just after the server completes the use. */
    public boolean suppressFeedback(final int data) {
        if (this.pendingEcho != null && this.pendingEcho == data) {
            this.pendingEcho = null;
            return true;
        }
        return this.matches(data);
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
        // A completion at the boundary belongs to the drink that just ended.
        // The next input still checks for a replacement bottle in the active hand.
        if (this.drinkPhase == DrinkPhase.RESTART_PENDING || this.drinkPhase == DrinkPhase.REPEATED && this.ticks <= 0) {
            return false;
        }
        final boolean repeatedDrink = this.drinkPhase == DrinkPhase.REPEATED;
        final Runnable held = this.restart;
        this.stop();
        if (repeatedDrink) {
            this.drinkPhase = DrinkPhase.AWAITING_RESET;
        }
        this.queuedRestart = held;
        return held == null;
    }

    public boolean awaitingDrink() {
        return this.drinkPhase == DrinkPhase.AWAITING_RESET || this.drinkPhase == DrinkPhase.AWAITING_RESUME;
    }

    /** A late completion can clear and restore USINGITEM without another local use transaction. */
    public void reconcileDrink(final int heldData, final boolean usingItem) {
        if (heldData != this.data) {
            this.stop();
        } else if (this.drinkPhase == DrinkPhase.AWAITING_RESET) {
            this.drinkPhase = usingItem ? DrinkPhase.FRESH : DrinkPhase.AWAITING_RESUME;
        } else if (this.drinkPhase == DrinkPhase.AWAITING_RESUME && usingItem) {
            this.startTimedUse(heldData, this.lastTick, false);
        }
    }

    /** Returns the restart queued by the last completion once, or null. */
    public Runnable takeQueuedRestart() {
        final Runnable queued = this.queuedRestart;
        this.queuedRestart = null;
        return queued;
    }

    /** Advances one input tick and returns the FEED data to send on this tick, or null. */
    public Integer tick() {
        this.pendingEcho = null;
        if (this.ticks == -2) {
            this.ticks = 0;
            return null;
        }
        if (this.ticks < 0) {
            return null;
        }
        if (this.ticks == this.lastTick) {
            if (this.drinkPhase == DrinkPhase.RESTART_PENDING) {
                this.drinkPhase = DrinkPhase.REPEATED;
                this.ticks = 0;
            } else if (!this.waitForCompletion) {
                this.stop();
            }
            return null;
        }
        this.ticks++;
        if (this.ticks >= this.firstTick && (this.ticks - this.firstTick) % INTERVAL == 0) {
            this.pendingEcho = this.data;
        }
        return this.pendingEcho;
    }

    private enum DrinkPhase {
        FRESH,
        RESTART_PENDING,
        REPEATED,
        AWAITING_RESET,
        AWAITING_RESUME
    }

}
