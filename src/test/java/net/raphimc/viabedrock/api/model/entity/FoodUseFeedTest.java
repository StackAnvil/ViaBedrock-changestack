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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class FoodUseFeedTest {

    @Test
    void potionCompletionAtTheRestartBoundaryDoesNotFinishTheNextDrink() {
        for (final int delay : List.of(0, 1)) {
            final FoodUseFeed feed = new FoodUseFeed();
            final int potion = 430 << 16;
            feed.startTimedUse(potion, 32, false);
            for (int tick = 1; tick <= 32; tick++) {
                feed.tick();
            }
            feed.startTimedUse(potion, 32, false);
            if (delay == 1) {
                assertNull(feed.tick());
            }
            assertFalse(feed.complete(430));
            for (int tick = 33 + delay; tick < 41; tick++) {
                assertNull(feed.tick());
            }
            assertEquals(potion, feed.tick());
            assertTrue(feed.complete(430));
            assertFalse(feed.active());
        }
    }

    @Test
    void heldMilkFinishesTheFirstDrinkWithoutCarryingDelayAcrossSubsequentUses() {
        for (final int restartAfter : List.of(31, 32)) {
            final FoodUseFeed feed = new FoodUseFeed();
            final int milk = 364 << 16;
            feed.startTimedUse(milk, 32, false);
            final List<Integer> events = new ArrayList<>();
            for (int tick = 1; tick <= 98; tick++) {
                if (tick == restartAfter + 1 || tick == 65) {
                    feed.startTimedUse(milk, 32, false);
                }
                if (feed.tick() != null) {
                    events.add(tick);
                }
            }
            assertEquals(List.of(8, 12, 16, 20, 24, 28, 32, 41, 45, 49, 53, 57, 61, 73, 77, 81, 85, 89, 93, 97), events);
            assertFalse(feed.active());
        }
    }

    @Test
    void theLastPredictedFeedCanReturnOnceAfterCompletionBeforeTheNextInputTick() {
        final FoodUseFeed feed = new FoodUseFeed();
        final int bread = 261 << 16;
        feed.start(bread);
        for (int tick = 1; tick <= 32; tick++) {
            final Integer sent = feed.tick();
            if (sent != null && tick < 32) {
                assertTrue(feed.suppressFeedback(sent));
            }
        }
        feed.holdRestart(() -> feed.restart(bread));
        assertFalse(feed.complete(261));
        assertFalse(feed.suppressFeedback(bread + 1));
        assertTrue(feed.suppressFeedback(bread));
        assertFalse(feed.suppressFeedback(bread));
        feed.takeQueuedRestart().run();
        assertTrue(feed.active());
    }

    @Test
    void aMissingEchoDoesNotHideLaterServerFeeding() {
        final FoodUseFeed feed = new FoodUseFeed();
        final int bread = 261 << 16;
        feed.start(bread);
        for (int tick = 1; tick <= 32; tick++) {
            feed.tick();
        }
        assertTrue(feed.complete(261));
        feed.tick();
        assertFalse(feed.suppressFeedback(bread));
    }

    @Test
    void aBreadUseSendsFeedEveryFourTicksFromTheEighth() {
        // A native 1.26.60.5 client eating bread sent FEED 0.39 s after the use and then every 0.2 s, seven times.
        final FoodUseFeed feed = new FoodUseFeed();
        feed.start(0x1050000);
        final List<Integer> ticks = new ArrayList<>();
        for (int tick = 1; tick <= 32; tick++) {
            if (feed.tick() != null) {
                ticks.add(tick);
            }
        }
        assertEquals(List.of(8, 12, 16, 20, 24, 28, 32), ticks);
    }

    @Test
    void heldRestartWaitsForTheStackTheCompletionLeaves() {
        // BDS sends the consumed stack, with a new network id, right after CompletedUsingItem. A restart built
        // before that update carries the old stack and the server ignores it.
        final FoodUseFeed feed = new FoodUseFeed();
        feed.start(0x1050000);
        final int[] heldCount = {6};
        final List<Integer> sent = new ArrayList<>();
        feed.holdRestart(() -> sent.add(heldCount[0]));
        assertNull(feed.takeQueuedRestart());
        assertFalse(feed.complete(0x105));
        assertFalse(feed.active());
        assertFalse(feed.complete(0x105)); // Duplicate before the next input tick.
        heldCount[0] = 5;
        assertEquals(List.of(), sent);
        feed.takeQueuedRestart().run();
        assertEquals(List.of(5), sent);
        assertNull(feed.takeQueuedRestart());
    }

    @Test
    void releaseBeforeTheNextInputTickDropsTheRestart() {
        final FoodUseFeed feed = new FoodUseFeed();
        feed.start(0x1050000);
        feed.holdRestart(() -> {
        });
        assertFalse(feed.complete(0x105));
        feed.stop();
        assertNull(feed.takeQueuedRestart());
        feed.start(0x1050000);
        assertTrue(feed.complete(0x105));
    }

    @Test
    void aUseRestartedOnCompletionFeedsOneTickLater() {
        // Native's next FEED after a held use completes comes 8 ticks after CompletedUsingItem.
        final FoodUseFeed feed = new FoodUseFeed();
        feed.restart(0x1050000);
        assertTrue(feed.active());
        int first = -1;
        for (int tick = 1; tick <= 12 && first < 0; tick++) {
            if (feed.tick() != null) {
                first = tick;
            }
        }
        assertEquals(9, first);
    }

    @Test
    void aLateUseFlagCannotReleaseTheSameDrinkTwice() {
        final FoodUseFeed feed = new FoodUseFeed();
        final int potion = 430 << 16;
        feed.startTimedUse(potion, 32, false);
        for (int tick = 1; tick < 8; tick++) {
            feed.tick();
        }
        assertTrue(feed.release());
        assertNull(feed.tick());
        assertNull(feed.tick());
        assertNull(feed.tick());
        assertFalse(feed.release());

        feed.startTimedUse(potion, 32, false);
        assertTrue(feed.release());
    }

}
