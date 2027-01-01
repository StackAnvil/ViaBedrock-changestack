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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

final class NativeUiTextTest {

    @Test
    void tooltipParagraphsPreserveStyledRunsAndNormalizeCrossRunCrLf() {
        final var text = Component.literal("\r\nCat\r").withStyle(ChatFormatting.RED)
            .append(Component.literal("\nBackswag\n").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
            .append(Component.literal("Press to purchase\n\n").withStyle(ChatFormatting.BLUE));
        final var font = font();
        final var unwrapped = NativeUiText.tooltipLines(font, text, Integer.MAX_VALUE);
        assertEquals(List.of("", "Cat", "Backswag", "Press to purchase", "", ""), unwrapped.stream().map(NativeUiTextTest::plain).toList());
        final List<Style> styles = new ArrayList<>();
        unwrapped.get(2).accept((_, style, _) -> {
            styles.add(style);
            return true;
        });
        assertTrue(styles.stream().allMatch(style -> style.isBold() && style.getColor().equals(Style.EMPTY.withColor(ChatFormatting.GREEN).getColor())));
        final var wrapped = NativeUiText.tooltipLines(font, text, 5);
        assertTrue(wrapped.size() > unwrapped.size());
        assertTrue(wrapped.stream().allMatch(line -> plain(line).length() <= 5));
        assertEquals("CatBackswagPresstopurchase", wrapped.stream().map(NativeUiTextTest::plain).reduce("", String::concat).replace(" ", ""));
        assertEquals(1, NativeUiText.paragraphs(Component.literal("literal\\ntext")).size());
    }

    @Test
    void truncationRetainsOriginalLineEndingStyleAndReservesTheWholeMarker() {
        final var font = mock(Font.class);
        final var splitter = new StringSplitter((codePoint, _) -> codePoint == '.' ? 2 : 6);
        when(font.getSplitter()).thenReturn(splitter);
        when(font.split(any(FormattedText.class), anyInt())).thenAnswer(call -> splitter
            .splitLines((FormattedText) call.getArgument(0), (int) call.getArgument(1), Style.EMPTY).stream()
            .map(Language.getInstance()::getVisualOrder).toList());
        final var text = Component.literal("WWW").withStyle(ChatFormatting.RED)
            .append(Component.literal("\nWWW").withStyle(ChatFormatting.GREEN));
        final var line = NativeUiText.labelLines(font, text, 70).getFirst();
        assertEquals("WW...", plain(line.ellipsis(font, 20)));
        final var styles = new ArrayList<Style>();
        line.ellipsis(font, 20).accept((_, style, _) -> {
            styles.add(style);
            return true;
        });
        assertEquals(Style.EMPTY.withColor(ChatFormatting.GREEN).getColor(), styles.getLast().getColor());
        assertEquals(Style.EMPTY.withColor(ChatFormatting.RED).getColor(), styles.getFirst().getColor());
        assertEquals("...", plain(line.ellipsis(font, 6)));
        assertEquals("", plain(line.ellipsis(font, 5)));
        final var blank = NativeUiText.labelLines(font, Component.literal("WWW\n\nWWW"), 70).get(1);
        assertEquals("...", plain(blank.ellipsis(font, 70)));
    }

    @Test
    void labelCarriageReturnsRemainGlyphsWhileTooltipCrLfKeepsItsParagraphContract() {
        // MinecraftTen maps CR to a real blank glyph. Native 1.26.60.5 keeps W/CR/W on one line.
        final var text = Component.literal("W\r").withStyle(ChatFormatting.RED)
            .append(Component.literal("\nW\rW").withStyle(ChatFormatting.GREEN));
        final var labels = NativeUiText.labelLines(font(), text, Integer.MAX_VALUE);
        assertEquals(List.of("W\r", "W\rW"), labels.stream().map(line -> plain(line.text())).toList());
        final var tooltips = NativeUiText.tooltipLines(font(), text, Integer.MAX_VALUE);
        assertEquals(List.of("W", "W", "W"), tooltips.stream().map(NativeUiTextTest::plain).toList());
    }

    @Test
    void labelNulTerminatesVisibleTextAcrossStyledRuns() {
        final var text = Component.literal("W" + (char) 0 + "ignored\nsuffix").withStyle(ChatFormatting.RED)
            .append(Component.literal("tail").withStyle(ChatFormatting.GREEN));
        final var labels = NativeUiText.labelLines(font(), text, Integer.MAX_VALUE);
        assertEquals(List.of("W"), labels.stream().map(line -> plain(line.text())).toList());
        assertEquals(Style.EMPTY.withColor(ChatFormatting.RED).getColor(), labels.getFirst().ending().getColor());
        assertTrue(NativeUiText.tooltipLines(font(), text, Integer.MAX_VALUE).stream().map(NativeUiTextTest::plain)
            .reduce("", String::concat).contains("tail"));
    }

    private static Font font() {
        final var font = mock(Font.class);
        final var splitter = new StringSplitter((_, _) -> 1);
        when(font.split(any(FormattedText.class), anyInt())).thenAnswer(call -> splitter
            .splitLines((FormattedText) call.getArgument(0), (int) call.getArgument(1), Style.EMPTY).stream()
            .map(Language.getInstance()::getVisualOrder).toList());
        return font;
    }

    private static String plain(final FormattedCharSequence text) {
        final var result = new StringBuilder();
        text.accept((_, _, codePoint) -> {
            result.appendCodePoint(codePoint);
            return true;
        });
        return result.toString();
    }

}
