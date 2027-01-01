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
package com.viaversion.viafabricplus.bedrock.render;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockSignTextTest {

    @Test
    void longLinesWrapAtSpacesAndPushLaterLinesOutOfTheFourRows() {
        // 8 + 1 + 8 glyphs are 100 units wide, more than the 89-unit standing sign row.
        final var rows = rows(BedrockSignText.STANDING_WIDTH, "aaaaaaaa bbbbbbbb", "second", "third", "fourth");
        assertEquals(List.of("aaaaaaaa ", "bbbbbbbb", "second", "third"), rows);
    }

    @Test
    void wordsWiderThanTheRowBreakWithHyphensInTheirOwnColor() {
        final var red = Style.EMPTY.withColor(ChatFormatting.RED);
        final FormattedCharSequence[] rows = BedrockSignText.rows(
            List.of(Component.literal("abcdefghijkl").setStyle(red), Component.empty(), Component.empty(), Component.empty()),
            30, true, true, BedrockSignTextTest::width);
        assertEquals(List.of("abcd-", "efgh-", "ijkl", ""), text(rows));
        final Set<TextColor> colors = new HashSet<>();
        for (final FormattedCharSequence row : rows) {
            colors.addAll(colors(row));
        }
        assertEquals(Set.of(red.getColor()), colors);
    }

    @Test
    void withoutPersistFormattingWrappedRowsKeepOnlyTheirOwnFormatting() {
        // ViaBedrock gives the line's root the sign color and each formatting code its own part.
        final Style black = Style.EMPTY.withColor(0x000000);
        final Style red = Style.EMPTY.withColor(ChatFormatting.RED);
        final List<Component> messages = List.of(
            Component.empty().setStyle(black).append(Component.literal("abcdefgh").setStyle(red)),
            Component.empty().setStyle(black).append(Component.literal("aa ")).append(Component.literal("bbbb").setStyle(red)),
            Component.empty(), Component.empty());
        final FormattedCharSequence[] reset = BedrockSignText.rows(messages, 30, false, true, BedrockSignTextTest::width);
        assertEquals(List.of("abcd-", "efgh", "aa ", "bbbb"), text(reset));
        assertEquals(Set.of(red.getColor()), colors(reset[0]));
        assertEquals(Set.of(black.getColor()), colors(reset[1]));
        // A code inside a continuation row still applies, as the native row keeps that code.
        assertEquals(Set.of(red.getColor()), colors(reset[3]));

        final FormattedCharSequence[] persisted = BedrockSignText.rows(messages, 30, true, true, BedrockSignTextTest::width);
        assertEquals(Set.of(red.getColor()), colors(persisted[1]));
    }

    @Test
    void withoutPersistFormattingTheColorCodeInTheContinuationRowDropsEarlierDecorations() {
        // "§laaaa §cbb": the bold code stays in the first row, so the native second row draws only the color code.
        final Style black = Style.EMPTY.withColor(0x000000);
        final Style bold = black.withBold(true);
        final List<Component> messages = List.of(
            Component.empty().setStyle(black).append(Component.literal("aaaa ").setStyle(bold))
                .append(Component.literal("bb").setStyle(bold.withColor(ChatFormatting.RED))),
            Component.empty(), Component.empty(), Component.empty());
        final FormattedCharSequence[] reset = BedrockSignText.rows(messages, 30, false, true, BedrockSignTextTest::width);
        assertEquals(List.of("aaaa ", "bb", "", ""), text(reset));
        assertEquals(Set.of(black.withColor(ChatFormatting.RED)), styles(reset[1]));

        final FormattedCharSequence[] persisted = BedrockSignText.rows(messages, 30, true, true, BedrockSignTextTest::width);
        assertEquals(Set.of(bold.withColor(ChatFormatting.RED)), styles(persisted[1]));
    }

    @Test
    void languagesWithoutHyphenationBreakLongWordsWithoutTheHyphen() {
        final List<Component> messages = List.of(Component.literal("abcdefghijkl"), Component.empty(), Component.empty(), Component.empty());
        assertEquals(List.of("abcde", "fghij", "kl", ""), text(BedrockSignText.rows(messages, 30, true, false, BedrockSignTextTest::width)));
        for (final String language : List.of("ja_jp", "ko_kr", "zh_cn", "zh_tw")) {
            assertFalse(BedrockSignText.hyphenatesLanguage(language), language);
        }
        assertTrue(BedrockSignText.hyphenatesLanguage("en_us"));
        assertTrue(BedrockSignText.hyphenatesLanguage("de_de"));
    }

    @Test
    void longWordsFillTheRestOfTheCurrentRow() {
        assertEquals(List.of("ab c-", "defg-", "hij", ""), rows(30, "ab cdefghij"));
    }

    @Test
    void hyphensAreNotAddedBesideHyphensOrWideCharacters() {
        assertEquals(List.of("abcd-", "efgh-", "ij", ""), rows(30, "abcd-efghij"));
        assertEquals(List.of("一二三", "四五六", "", ""), rows(30, "一二三四五六"));
    }

    @Test
    void oneLongWordUsesAtMostFourRows() {
        assertEquals(List.of("aaaa-", "aaaa-", "aaaa-", "aaaa-"), rows(30, "a".repeat(30), "hidden"));
    }

    @Test
    void unlitLightSamplesBetweenItsOwnLevelAndTheLevelBelow() {
        for (int level = 0; level < 16; level++) {
            final int light = level << 4 | level << 20;
            final int shifted = BedrockSignText.lightBetweenNeighbouringLevels(light);
            final int block = (short) (shifted & 0xFFFF);
            final int sky = (short) (shifted >>> 16);
            final int expected = level == 0 ? -8 : level * 16 - 8;
            assertEquals(expected, block);
            assertEquals(expected, sky);
            // Java's lightmap adds half a texel, so the shifted coordinate lands on the texel boundary.
            assertEquals(level, Math.round((block / 256F + 0.5F / 16F) * 16F));
            assertEquals(level, Math.round((sky / 256F + 0.5F / 16F) * 16F));
        }
    }

    private static List<String> rows(final int width, final String... lines) {
        final List<Component> messages = new ArrayList<>();
        for (final String line : lines) {
            messages.add(Component.literal(line));
        }
        while (messages.size() < 4) {
            messages.add(Component.empty());
        }
        return text(BedrockSignText.rows(messages, width, true, true, BedrockSignTextTest::width));
    }

    private static List<String> text(final FormattedCharSequence[] rows) {
        final List<String> result = new ArrayList<>();
        for (final FormattedCharSequence row : rows) {
            final StringBuilder text = new StringBuilder();
            row.accept((_, _, codePoint) -> {
                text.appendCodePoint(codePoint);
                return true;
            });
            result.add(text.toString());
        }
        return result;
    }

    private static Set<TextColor> colors(final FormattedCharSequence row) {
        final Set<TextColor> colors = new HashSet<>();
        row.accept((_, style, _) -> {
            colors.add(style.getColor());
            return true;
        });
        return colors;
    }

    private static Set<Style> styles(final FormattedCharSequence row) {
        final Set<Style> styles = new HashSet<>();
        row.accept((_, style, _) -> {
            styles.add(style);
            return true;
        });
        return styles;
    }

    /** Spaces are 4 units, wide characters 9 and other glyphs 6, as in the Bedrock bitmap font. */
    private static int width(final List<BedrockSignText.Glyph> glyphs) {
        int width = 0;
        for (final var glyph : glyphs) {
            width += glyph.codePoint() == ' ' ? 4 : glyph.codePoint() >= 0x2E80 ? 9 : 6;
        }
        return width;
    }

}
