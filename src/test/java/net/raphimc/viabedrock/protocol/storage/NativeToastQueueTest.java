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
package net.raphimc.viabedrock.protocol.storage;

import net.raphimc.viabedrock.api.resourcepack.ui.HudToastUi;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeToastQueueTest {

    private static final NativeToastQueue.RecipeEntry STICK =
            new NativeToastQueue.RecipeEntry("minecraft:stick", "recipeToast.newUnlock.descriptionCraftingTable");
    private static final NativeToastQueue.RecipeEntry COOKED_BEEF =
            new NativeToastQueue.RecipeEntry("minecraft:cooked_beef", "recipeToast.newUnlock.descriptionFurnace");
    private static final NativeToastQueue.RecipeEntry LADDER =
            new NativeToastQueue.RecipeEntry("minecraft:ladder", "recipeToast.newUnlock.descriptionCraftingTable");

    @Test
    void toastsShowInOrderForThreeSecondsEachAndThenSlideOut() {
        final NativeToastQueue queue = new NativeToastQueue();
        final var first = new NativeToastQueue.Toast("first", "");
        final var second = new NativeToastQueue.Toast("second", "body");

        assertEquals(new NativeToastQueue.Step(first, HudToastUi.Phase.IN), queue.add(first));
        assertNull(queue.add(second), "a second toast waits for the first");
        for (int tick = 1; tick < 60; tick++) {
            assertNull(queue.tick());
        }
        assertEquals(new NativeToastQueue.Step(first, HudToastUi.Phase.OUT), queue.tick());
        for (int tick = 1; tick <= 8; tick++) {
            assertNull(queue.tick(), "the slide-out finishes before the next toast");
        }
        assertEquals(new NativeToastQueue.Step(second, HudToastUi.Phase.IN), queue.tick());
    }

    @Test
    void oneRecipeShowsForTheMinimumRecipeToastTimeWithoutCycling() {
        final NativeToastQueue queue = new NativeToastQueue();
        final var recipes = new NativeToastQueue.RecipeUnlock(List.of(STICK));

        // 3195 ms ends after the 64th tick.
        assertEquals(new NativeToastQueue.Step(recipes, HudToastUi.Phase.IN, false, 72), queue.add(recipes));
        for (int tick = 1; tick < 64; tick++) {
            assertNull(queue.tick());
        }
        assertEquals(new NativeToastQueue.Step(recipes, HudToastUi.Phase.OUT), queue.tick());
    }

    @Test
    void recipesUnlockedWhileTheRecipeToastShowsJoinItAndRestartItsCycle() {
        final NativeToastQueue queue = new NativeToastQueue();
        final var recipes = new NativeToastQueue.RecipeUnlock(List.of(STICK, COOKED_BEEF));
        queue.add(recipes);
        for (int tick = 1; tick <= 17; tick++) {
            final var step = queue.tick();
            if (tick < 17) {
                assertNull(step);
            } else {
                assertTrue(step.update(), "the icon changes after more than 800 ms");
            }
        }
        assertEquals(1, recipes.index());

        final var merged = queue.add(new NativeToastQueue.RecipeUnlock(List.of(LADDER)));
        assertNotNull(merged);
        assertEquals(recipes, merged.toast());
        assertTrue(merged.update(), "a merge keeps the slide-in");
        assertEquals(17 + 64 + NativeToastQueue.SLIDE_OUT_TICKS, merged.ticks(), "the scene lifetime counts from the slide-in");
        assertEquals(List.of(STICK, COOKED_BEEF, LADDER), recipes.items());
        assertEquals(0, recipes.index());
        for (int tick = 1; tick < 64; tick++) {
            final var step = queue.tick();
            assertTrue(step == null || step.update());
        }
        assertEquals(HudToastUi.Phase.OUT, queue.tick().phase());
    }

    @Test
    void recipeToastsWaitingBehindAnotherToastBecomeOne() {
        final NativeToastQueue queue = new NativeToastQueue();
        queue.add(new NativeToastQueue.Toast("first", ""));
        final var waiting = new NativeToastQueue.RecipeUnlock(List.of(STICK));
        assertNull(queue.add(waiting));
        assertNull(queue.add(new NativeToastQueue.RecipeUnlock(List.of(COOKED_BEEF))));
        for (int tick = 0; tick < NativeToastQueue.DISPLAY_TICKS + NativeToastQueue.SLIDE_OUT_TICKS; tick++) {
            queue.tick();
        }
        final var shown = queue.tick();
        assertEquals(waiting, shown.toast());
        assertEquals(List.of(STICK, COOKED_BEEF), waiting.items());
    }

    @Test
    void moreThanThirtyRecipesStopOnTheThirtyFirstEntryAndShowTheRest() {
        final NativeToastQueue queue = new NativeToastQueue();
        final var recipes = new NativeToastQueue.RecipeUnlock(Collections.nCopies(35, STICK));
        // 35 entries cycle every 400 ms for 14 s, past the 12 s cap, so the toast shows for 13.5 s.
        assertEquals(271 + NativeToastQueue.SLIDE_OUT_TICKS, queue.add(recipes).ticks());
        for (int tick = 1; tick < 271; tick++) {
            queue.tick();
        }
        assertEquals(30, recipes.index());
        assertEquals(5, recipes.moreRecipes());
        assertEquals(HudToastUi.Phase.OUT, queue.tick().phase());
    }

}
