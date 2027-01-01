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
package com.viaversion.viafabricplus.bedrock.screen.container;

import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeLoomPatternsTest {

    // Java's no_item_required tag order, which Java's loom offers once a banner and dye are present.
    private static final List<String> TAG = List.of("square_bottom_left", "triangles_top", "border", "triangle_top", "diagonal_up_left", "circle");

    @Test
    void emptyLoomListsFreePatternsAndSelectsTheFirst() {
        // Native 1.26.60.5 shows the full sorted grid with the first cell selected before any input is placed.
        final List<String> shown = NativeLoomPatterns.shown(List.of(), TAG, Function.identity());
        assertEquals(List.of("border", "circle", "diagonal_up_left", "square_bottom_left", "triangle_top", "triangles_top"), shown);
        final String selected = NativeLoomPatterns.selected(shown, List.of(), false, null);
        assertEquals("border", selected);
        assertEquals(-1, NativeLoomPatterns.button(List.of(), selected));
    }

    @Test
    void selectionReachesJavaThroughTheSamePatternOnceBothInputsArePresent() {
        final List<String> shown = NativeLoomPatterns.shown(TAG, TAG, Function.identity());
        assertEquals(2, NativeLoomPatterns.button(TAG, NativeLoomPatterns.selected(shown, TAG, false, null)));
        assertEquals(4, NativeLoomPatterns.button(TAG, shown.get(2)));
        // Native keeps a pattern chosen before the inputs arrived.
        assertEquals("triangle_top", NativeLoomPatterns.selected(shown, TAG, false, "triangle_top"));
    }

    @Test
    void patternItemJoinsTheSortedGridAndAnotherChoiceReturnsIt() {
        // Native: a creeper pattern item sorts between circle and cross and is selected; picking border returns it.
        final List<String> offered = List.of("creeper");
        final List<String> shown = NativeLoomPatterns.shown(offered, TAG, Function.identity());
        assertEquals(List.of("border", "circle", "creeper", "diagonal_up_left", "square_bottom_left", "triangle_top", "triangles_top"), shown);
        assertEquals("creeper", NativeLoomPatterns.selected(shown, offered, true, "border"));
        assertTrue(NativeLoomPatterns.returnsItem(offered, true, "border"));
        assertFalse(NativeLoomPatterns.returnsItem(offered, true, "creeper"));
    }

    @Test
    void inventoryTemplatesAreVisibleBeforeCraftingAndDuplicatesShareOneCell() {
        final var available = List.of("flower", "creeper", "flow", "flower", "guster", "piglin", "skull", "globe");
        final var shown = NativeLoomPatterns.shown(available, TAG, Function.identity());
        assertEquals(List.of("border", "circle", "creeper", "skull", "diagonal_up_left", "flower", "square_bottom_left",
                "triangle_top", "triangles_top", "piglin", "globe", "flow", "guster"), shown);
        assertEquals("flower", NativeLoomPatterns.selected(shown, List.of("flower"), true, null));
        assertEquals(-1, NativeLoomPatterns.button(List.of(), "flower"));
    }

    @Test
    void returnedItemTakesTheFirstEmptySlotHotbarFirst() {
        // Native put the returned item in the second hotbar slot, the first empty one, with the main inventory empty.
        assertEquals(32, NativeLoomPatterns.returnSlot(List.of(false, true, true), List.of(true), 31, 4));
        assertEquals(5, NativeLoomPatterns.returnSlot(List.of(false, false), List.of(false, true), 31, 4));
        assertEquals(-1, NativeLoomPatterns.returnSlot(List.of(false), List.of(false), 31, 4));
    }

}
