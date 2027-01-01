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
package com.viaversion.viafabricplus.bedrock.screen.death;

import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenText.Span;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BedrockDeathScreenTextTest {

    private static final BedrockDeathScreenText.Measure CHARACTERS = BedrockDeathScreenText.Measure.of(String::length);

    @Test
    void colorCodesUseTheClassicPaletteWithOpaqueBackgroundShadows() {
        assertEquals(List.of(new Span("Steve ", 0xFFFF5555, 0xFF3F1515), new Span("was slain", 0xFFFFFFFF, 0xFF3F3F3F)),
            BedrockDeathScreenText.spans("§cSteve §fwas slain"));
        assertEquals(List.of(new Span("Alex was blown up by ", 0, 0), new Span("Creeper", 0xFF55FF55, 0xFF153F15)),
            BedrockDeathScreenText.spans("Alex was blown up by §aCreeper"));
    }

    @Test
    void resetReturnsToTheParagraphColorAndKeepsBoundarySpaces() {
        assertEquals(List.of(new Span("Steve ", 0xFFFFFF55, 0xFF3F3F15), new Span(" died", 0, 0)),
            BedrockDeathScreenText.spans("§eSteve §r died"));
    }

    @Test
    void uppercaseAndUnknownCodesStayLiteral() {
        assertEquals(List.of(new Span("§Ared §zpart", 0, 0)), BedrockDeathScreenText.spans("§Ared §zpart"));
    }

    @Test
    void obfuscationMasksLaterCharactersAndBoldAndItalicCodesDisappear() {
        assertEquals(List.of(new Span("ab..", 0, 0)), BedrockDeathScreenText.spans("ab§kcd"));
        assertEquals(List.of(new Span("Bold text", 0, 0)), BedrockDeathScreenText.spans("§lBold §otext"));
    }

    @Test
    void linesCollapseSpacesAndBreakOnlyAtOrdinarySpaces() {
        final var lines = BedrockDeathScreenText.lines(BedrockDeathScreenText.spans("  one   two  three four "), 9, CHARACTERS);
        assertEquals(List.of("one two", "three", "four"), lines.stream().map(BedrockDeathScreenText::text).toList());
        assertEquals(7, lines.getFirst().width());
        // The space before a color code is non-breaking, so "two" stays with "three".
        final var joined = BedrockDeathScreenText.lines(BedrockDeathScreenText.spans("one two §cthree four"), 9, CHARACTERS);
        assertEquals(List.of("one", "two three", "four"), joined.stream().map(BedrockDeathScreenText::text).toList());
        // The boundary space before a reset is non-breaking, so it keeps its word on the line.
        final var kept = BedrockDeathScreenText.lines(BedrockDeathScreenText.spans("§caaaa §rbb"), 6, CHARACTERS);
        assertEquals(List.of("aaaa bb"), kept.stream().map(BedrockDeathScreenText::text).toList());
    }

    @Test
    void anEmptyReasonHasNoLines() {
        assertEquals(List.of(), BedrockDeathScreenText.lines(BedrockDeathScreenText.spans(""), 160, CHARACTERS));
        assertEquals(List.of(), BedrockDeathScreenText.lines(BedrockDeathScreenText.spans("   "), 160, CHARACTERS));
    }

}
