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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * The death reason as the OreUI {@code FormattingCodes} typography node shows it. It uses the classic Bedrock palette,
 * where each color code also sets an opaque text shadow in the code's background color. This palette differs from the
 * one used by form text.
 */
public final class BedrockDeathScreenText {

    /** A non-breaking space that the formatter puts on span boundaries. */
    static final char NO_BREAK = ' ';
    /** Foreground and shadow colors of each case-sensitive code. Unknown or uppercase codes stay literal. */
    private static final Map<Character, int[]> PALETTE = Map.ofEntries(
        Map.entry('0', new int[] {0x000000, 0x000000}), Map.entry('1', new int[] {0x0000AA, 0x00002A}),
        Map.entry('2', new int[] {0x00AA00, 0x002A00}), Map.entry('3', new int[] {0x00AAAA, 0x002A2A}),
        Map.entry('4', new int[] {0xAA0000, 0x2A0000}), Map.entry('5', new int[] {0xAA00AA, 0x2A002A}),
        Map.entry('6', new int[] {0xFFAA00, 0x402A00}), Map.entry('7', new int[] {0xAAAAAA, 0x2A2A2A}),
        Map.entry('8', new int[] {0x555555, 0x151515}), Map.entry('9', new int[] {0x5555FF, 0x15153F}),
        Map.entry('a', new int[] {0x55FF55, 0x153F15}), Map.entry('b', new int[] {0x55FFFF, 0x153F3F}),
        Map.entry('c', new int[] {0xFF5555, 0x3F1515}), Map.entry('d', new int[] {0xFF55FF, 0x3F153F}),
        Map.entry('e', new int[] {0xFFFF55, 0x3F3F15}), Map.entry('f', new int[] {0xFFFFFF, 0x3F3F3F}),
        Map.entry('g', new int[] {0xDDD605, 0x373501}), Map.entry('h', new int[] {0xE3D4D1, 0x383534}),
        Map.entry('i', new int[] {0xCECACA, 0x333232}), Map.entry('j', new int[] {0x443A3B, 0x110E0E}),
        Map.entry('m', new int[] {0x971607, 0x250501}), Map.entry('n', new int[] {0xB4684D, 0x2D1A13}),
        Map.entry('p', new int[] {0xDEB12D, 0x372C0B}), Map.entry('q', new int[] {0x47A036, 0x04280D}),
        Map.entry('s', new int[] {0x2CBAA8, 0x0B2E2A}), Map.entry('t', new int[] {0x21497B, 0x08121E}),
        Map.entry('u', new int[] {0x9A5CC6, 0x261731}), Map.entry('v', new int[] {0xEB7114, 0x3B1D05}));

    private BedrockDeathScreenText() {
    }

    /**
     * Splits the source into spans like the shipped formatter: a color code or {@code §r} ends a span, {@code §k} masks
     * later characters with dots, {@code §l} and {@code §o} are removed, and spaces at internal span boundaries become
     * non-breaking so that they survive whitespace collapsing.
     */
    public static List<Span> spans(final String source) {
        final List<Span> spans = new ArrayList<>();
        final var state = new State();
        boolean plain = true;
        for (int cursor = 0; cursor < source.length(); ) {
            final int index = cursor++;
            final char code = index + 1 < source.length() && source.charAt(index) == '§' ? source.charAt(index + 1) : 0;
            if (code == 0) {
                continue;
            }
            final int[] color = PALETTE.get(code);
            if (color != null) {
                flush(source, index, false, state, spans);
                cursor++;
                state.start = cursor;
                state.color = color;
                plain = false;
            } else if (code == 'k') {
                state.obfuscated = index;
                cursor++;
                plain = false;
            } else if (code == 'r') {
                flush(source, index, false, state, spans);
                cursor++;
                state.start = cursor;
                state.color = null;
                state.obfuscated = -1;
                plain = false;
            } else if (code == 'l' || code == 'o') {
                state.strip = true;
                plain = false;
            }
        }
        if (plain) {
            if (!source.isEmpty()) {
                spans.add(new Span(source, 0, 0));
            }
        } else {
            flush(source, source.length(), true, state, spans);
        }
        return spans;
    }

    private static void flush(final String source, final int end, final boolean last, final State state, final List<Span> spans) {
        String text = source.substring(state.start, end);
        if (state.strip) {
            text = text.replace("§l", "").replace("§o", "");
        }
        if (!text.isEmpty()) {
            if (state.obfuscated >= 0) {
                text = mask(text, state.obfuscated - state.start);
            }
            if (state.start != 0) {
                text = boundary(text, true);
            }
            if (!last) {
                text = boundary(text, false);
            }
            spans.add(state.color == null ? new Span(text, 0, 0)
                : new Span(text, 0xFF000000 | state.color[0], 0xFF000000 | state.color[1]));
        }
        state.strip = false;
    }

    /** Masks UTF-16 units from {@code from} with dots and drops the {@code §k} that started the mask. */
    private static String mask(final String text, final int from) {
        final StringBuilder masked = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            final char c = text.charAt(index);
            if (index == from && c == '§' || index == from + 1 && c == 'k') {
                continue;
            }
            masked.append(index >= from ? '.' : c);
        }
        return masked.toString();
    }

    private static String boundary(final String text, final boolean leading) {
        final char[] chars = text.toCharArray();
        if (leading) {
            for (int index = 0; index < chars.length && chars[index] == ' '; index++) {
                chars[index] = NO_BREAK;
            }
        } else {
            for (int index = chars.length - 1; index >= 0 && chars[index] == ' '; index--) {
                chars[index] = NO_BREAK;
            }
        }
        return new String(chars);
    }

    /**
     * Lays the spans out with {@code white-space: normal}: whitespace collapses to one space, spaces at line ends drop,
     * and lines break only at ordinary spaces. A word wider than the line overflows it.
     */
    public static List<Line> lines(final List<Span> spans, final float width, final Measure measure) {
        // Collapse whitespace across spans. Non-breaking spaces are not collapsible.
        final List<Span> words = new ArrayList<>();
        final List<Boolean> breaks = new ArrayList<>();
        boolean space = true;
        final StringBuilder word = new StringBuilder();
        for (final Span span : spans) {
            for (int index = 0; index < span.text().length(); index++) {
                final char c = span.text().charAt(index);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    if (!space) {
                        addPiece(words, breaks, word, span);
                        words.add(new Span(" ", span.color(), span.shadow()));
                        breaks.add(true);
                    }
                    space = true;
                } else {
                    word.append(c == NO_BREAK ? ' ' : c);
                    space = false;
                }
            }
            addPiece(words, breaks, word, span);
        }
        // A trailing collapsible space never shows.
        while (!breaks.isEmpty() && breaks.getLast()) {
            words.removeLast();
            breaks.removeLast();
        }
        final List<Line> lines = new ArrayList<>();
        List<Span> line = new ArrayList<>();
        float lineWidth = 0;
        int index = 0;
        while (index < words.size()) {
            // The next unbreakable group runs to the next break opportunity.
            int end = index;
            float groupWidth = 0;
            while (end < words.size() && !breaks.get(end)) {
                groupWidth += measure.width(words.get(end++));
            }
            final boolean leadingSpace = index > 0 && breaks.get(index - 1) && !line.isEmpty();
            final float spaceWidth = leadingSpace ? measure.width(words.get(index - 1)) : 0;
            if (!line.isEmpty() && lineWidth + spaceWidth + groupWidth > width) {
                lines.add(new Line(List.copyOf(line), lineWidth));
                line = new ArrayList<>();
                lineWidth = 0;
            } else if (leadingSpace) {
                line.add(words.get(index - 1));
                lineWidth += spaceWidth;
            }
            for (int piece = index; piece < end; piece++) {
                line.add(words.get(piece));
            }
            lineWidth += groupWidth;
            index = end + 1;
        }
        if (!line.isEmpty()) {
            lines.add(new Line(List.copyOf(line), lineWidth));
        }
        return lines;
    }

    private static void addPiece(final List<Span> words, final List<Boolean> breaks, final StringBuilder word, final Span span) {
        if (word.isEmpty()) {
            return;
        }
        words.add(new Span(word.toString(), span.color(), span.shadow()));
        breaks.add(false);
        word.setLength(0);
    }

    /** The plain text of a laid-out line, for tests and narration. */
    static String text(final Line line) {
        final StringBuilder text = new StringBuilder();
        for (final Span span : line.spans()) {
            text.append(span.text());
        }
        return text.toString();
    }

    /** A styled run. A zero color inherits the paragraph's color and shadow. */
    public record Span(String text, int color, int shadow) {
    }

    /** One laid-out line of spans and its width. */
    public record Line(List<Span> spans, float width) {
    }

    private static final class State {
        int start;
        int[] color;
        int obfuscated = -1;
        boolean strip;
    }

    @FunctionalInterface
    public interface Measure {
        float width(Span span);

        static Measure of(final ToDoubleFunction<String> width) {
            return span -> (float) width.applyAsDouble(span.text());
        }
    }

}
