/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
    void heldRestartRunsOnlyOnTheServerCompletion() {
        // Native sends its next bread use right after CompletedUsingItem; Java restarts one completion earlier.
        final FoodUseFeed feed = new FoodUseFeed();
        feed.start(0x1050000);
        final List<String> sent = new ArrayList<>();
        assertTrue(feed.active());
        feed.holdRestart(() -> sent.add("restart"));
        assertEquals(List.of(), sent);
        final Runnable restart = feed.complete();
        assertFalse(feed.active());
        restart.run();
        assertEquals(List.of("restart"), sent);
        feed.start(0x1050000);
        feed.holdRestart(() -> sent.add("dropped"));
        feed.stop();
        assertNull(feed.complete());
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
    void releasingTheUseStopsFeed() {
        final FoodUseFeed feed = new FoodUseFeed();
        feed.start(0x1050000);
        for (int tick = 1; tick < 8; tick++) {
            feed.tick();
        }
        feed.stop();
        assertNull(feed.tick());
    }

}
