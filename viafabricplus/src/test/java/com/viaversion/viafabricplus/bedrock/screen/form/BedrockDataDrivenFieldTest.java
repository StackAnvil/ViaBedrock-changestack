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
package com.viaversion.viafabricplus.bedrock.screen.form;

import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BedrockDataDrivenFieldTest {

    // Six units per character stands in for the input face.
    private static final ToDoubleFunction<String> SIX = value -> value.length() * 6;

    @Test
    void theFieldScrollsOnlyAsFarAsTheCaretNeeds() {
        // A 30-unit field shows five characters; a caret at the end of ten shows the last five.
        assertEquals(5, BedrockDataDrivenField.scroll("abcdefghij", 0, 10, 30, SIX));
        // Moving the caret left of the visible text scrolls back to it.
        assertEquals(2, BedrockDataDrivenField.scroll("abcdefghij", 5, 2, 30, SIX));
        // A caret that is already visible keeps the scroll.
        assertEquals(3, BedrockDataDrivenField.scroll("abcdefghij", 3, 6, 30, SIX));
    }

    @Test
    void aClickPlacesTheCaretAtTheNearestCharacterEdge() {
        assertEquals(0, BedrockDataDrivenField.index("abc", 2, SIX));
        assertEquals(1, BedrockDataDrivenField.index("abc", 8, SIX));
        assertEquals(3, BedrockDataDrivenField.index("abc", 40, SIX));
    }

    @Test
    void supplementaryCharactersStayWholeWhenClickingAndScrolling() {
        final String text = "a🙂b";
        final ToDoubleFunction<String> measure = value -> value.codePointCount(0, value.length()) * 6;
        assertEquals(1, BedrockDataDrivenField.index(text, 8, measure));
        assertEquals(3, BedrockDataDrivenField.index(text, 10, measure));
        assertEquals(3, BedrockDataDrivenField.scroll(text, 0, 4, 6, measure));
        // A server update can put the old scroll offset inside a new character.
        assertEquals(1, BedrockDataDrivenField.scroll(text, 2, 4, 12, measure));
    }

    @Test
    void jumpingToTheEndOfTheLongFieldShowsTheWidestFittingSuffix() {
        final String prefix = "A".repeat(4900);
        final String value = prefix + "W🙂ii";
        final ToDoubleFunction<String> measure = text -> text.codePoints().map(c -> c == 'i' ? 2 : 8).sum();
        assertEquals(prefix.length() + 1, BedrockDataDrivenField.scroll(value, 0, value.length(), 12, measure));
        assertEquals(prefix.length() + 3, BedrockDataDrivenField.scroll(value, 0, value.length(), 11, measure));
        assertEquals(value.length(), BedrockDataDrivenField.scroll(value, 0, value.length(), 1, measure));
    }

}
