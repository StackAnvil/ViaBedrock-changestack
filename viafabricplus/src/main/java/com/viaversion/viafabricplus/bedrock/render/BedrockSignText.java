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
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;

/**
 * Wraps sign text into rows like the Bedrock 1.26.60.5 client. The native layout (0x140e69dd0) breaks lines at spaces
 * and line breaks, and all lines share one budget of four rows. A word wider than the row is broken with a hyphen
 * (0x140e6b010) unless the game language turns hyphens off. Java clips each line at the row width instead. Without
 * PersistFormatting, the native client draws each row without the formatting of the rows before it, including the rows
 * of a wrapped line (0x146a94fe0).
 */
public final class BedrockSignText {

    public static final int STANDING_WIDTH = 89;
    public static final int HANGING_WIDTH = 60;
    static final int ROWS = 4;
    /** Native 0x14049f470 turns hyphenation off for exactly these language codes. */
    private static final Set<String> UNHYPHENATED_LANGUAGES = Set.of("ja_jp", "ko_kr", "zh_cn", "zh_tw");

    private BedrockSignText() {
    }

    /**
     * Moves a packed light coordinate onto the boundary between its level and the level below. Native draw
     * 0x146a7f670 reads the packed light at 0x146a809c0, and the light sample at 0x146bf7610 blends the two
     * neighbouring texels instead of reading the centre of level L. Java's lightmap reads the centre, so shifting by
     * half a texel gives it the same L-1/L blend.
     */
    public static int lightBetweenNeighbouringLevels(final int light) {
        final int block = ((light & 0xFFFF) - 8) & 0xFFFF;
        final int sky = (((light >>> 16) - 8) & 0xFFFF) << 16;
        return block | sky;
    }

    /** Whether the native client breaks long words with a hyphen in this language. */
    public static boolean hyphenatesLanguage(final String languageCode) {
        return !UNHYPHENATED_LANGUAGES.contains(languageCode.toLowerCase(Locale.ROOT));
    }

    /**
     * Prepares the messages of one sign face for {@code SignText.getRenderMessages}, which caches the result. The
     * first message lays out the whole face. Each call then returns the next row.
     */
    public static Function<Component, FormattedCharSequence> rows(final Font font, final List<Component> messages, final int width,
                                                                  final boolean persistFormatting, final boolean hyphenate) {
        final FormattedCharSequence[][] rows = {null};
        final int[] next = {0};
        return _ -> {
            if (rows[0] == null) {
                rows[0] = rows(messages, width, persistFormatting, hyphenate, glyphs -> font.width(sequence(glyphs)));
            }
            return next[0] < rows[0].length ? rows[0][next[0]++] : FormattedCharSequence.EMPTY;
        };
    }

    static FormattedCharSequence[] rows(final List<Component> messages, final int width, final boolean persistFormatting,
                                        final boolean hyphenate, final ToIntFunction<List<Glyph>> measure) {
        final List<List<Glyph>> lines = new ArrayList<>(messages.size());
        final List<Style> bases = new ArrayList<>(messages.size());
        for (final Component message : messages) {
            final List<Glyph> line = new ArrayList<>();
            // Each styled part starts where a formatting code stood in the Bedrock text.
            message.visitUnbounded((style, text) -> {
                final int start = line.size();
                StringDecomposer.iterateFormatted(text, style, (_, glyphStyle, codePoint) -> line.add(new Glyph(codePoint, glyphStyle, line.size() == start)));
                return Optional.empty();
            }, Style.EMPTY);
            lines.add(line);
            bases.add(message.getStyle());
        }
        final FormattedCharSequence[] result = new FormattedCharSequence[messages.size()];
        Arrays.fill(result, FormattedCharSequence.EMPTY);
        final List<List<Glyph>> rows = layout(lines, persistFormatting ? null : bases, width, hyphenate, measure);
        for (int i = 0; i < Math.min(result.length, rows.size()); i++) {
            result[i] = sequence(rows.get(i));
        }
        return result;
    }

    /**
     * Lays out the lines into at most four rows of at most {@code width} units. With {@code bases}, the rows that
     * continue a wrapped line start again from the base style of their line.
     */
    static List<List<Glyph>> layout(final List<List<Glyph>> lines, final List<Style> bases, final int width,
                                    final boolean hyphenate, final ToIntFunction<List<Glyph>> measure) {
        final List<List<Glyph>> rows = new ArrayList<>(ROWS);
        final int hyphenWidth = hyphenate ? measure.applyAsInt(List.of(new Glyph('-', Style.EMPTY, false))) : -1;
        for (int i = 0; i < lines.size() && rows.size() < ROWS; i++) {
            final List<Glyph> line = lines.get(i);
            final int first = rows.size();
            if (line.isEmpty()) {
                rows.add(line);
            } else {
                wrap(line, width, hyphenWidth, measure, rows);
            }
            if (bases == null) {
                continue;
            }
            Style previous = first < rows.size() && !rows.get(first).isEmpty() ? rows.get(first).getLast().style() : bases.get(i);
            for (int row = first + 1; row < rows.size(); row++) {
                final List<Glyph> original = rows.get(row);
                rows.set(row, restart(original, bases.get(i), previous));
                if (!original.isEmpty()) {
                    previous = original.getLast().style();
                }
            }
        }
        return rows;
    }

    /**
     * Draws a continuation row from the line's base style, as the native row text holds only its own formatting codes.
     * Each code in the row changes only what it sets. A bold code in an earlier row does not reach a later color code.
     * {@code previous} is the style before the row's first glyph.
     */
    private static List<Glyph> restart(final List<Glyph> row, final Style base, final Style previous) {
        final List<Glyph> result = new ArrayList<>(row.size());
        Style before = previous;
        Style current = base;
        for (final Glyph glyph : row) {
            if (glyph.styleStart()) {
                current = applyCode(current, before, glyph.style());
            }
            result.add(new Glyph(glyph.codePoint(), current, glyph.styleStart()));
            before = glyph.style();
        }
        return result;
    }

    /** Applies the style change between two adjacent parts, which is the effect of the code that separates them. */
    private static Style applyCode(Style current, final Style before, final Style after) {
        if (!Objects.equals(before.getColor(), after.getColor())) {
            current = current.withColor(after.getColor());
        }
        if (before.isBold() != after.isBold()) {
            current = current.withBold(after.isBold());
        }
        if (before.isItalic() != after.isItalic()) {
            current = current.withItalic(after.isItalic());
        }
        if (before.isUnderlined() != after.isUnderlined()) {
            current = current.withUnderlined(after.isUnderlined());
        }
        if (before.isStrikethrough() != after.isStrikethrough()) {
            current = current.withStrikethrough(after.isStrikethrough());
        }
        if (before.isObfuscated() != after.isObfuscated()) {
            current = current.withObfuscated(after.isObfuscated());
        }
        return current;
    }

    private static void wrap(final List<Glyph> line, final int width, final int hyphenWidth,
                             final ToIntFunction<List<Glyph>> measure, final List<List<Glyph>> rows) {
        List<Glyph> current = List.of();
        int start = 0;
        while (start < line.size()) {
            // A token is one space or one word.
            int end = start + 1;
            if (line.get(start).codePoint() != ' ') {
                while (end < line.size() && line.get(end).codePoint() != ' ') {
                    end++;
                }
            }
            final List<Glyph> token = line.subList(start, end);
            start = end;
            final List<Glyph> candidate = concat(current, token);
            if (measure.applyAsInt(candidate) <= width) {
                current = candidate;
            } else if (measure.applyAsInt(token) >= width) {
                // The word fills the current row and continues on the next rows.
                List<Glyph> text = candidate;
                do {
                    final Split split = split(text, width, hyphenWidth, measure);
                    rows.add(split.head());
                    if (rows.size() == ROWS) {
                        return;
                    }
                    current = token.subList(Math.max(0, token.size() - split.tail()), token.size());
                    text = current;
                } while (measure.applyAsInt(current) >= width);
            } else {
                // A space that does not fit stays at the end of its row.
                final boolean space = token.getFirst().codePoint() == ' ';
                rows.add(space ? candidate : current);
                if (rows.size() == ROWS) {
                    return;
                }
                current = space ? List.of() : token;
            }
        }
        if (!current.isEmpty()) {
            rows.add(current);
        }
    }

    /** Splits the longest fitting head from the text. A hyphen marks a break inside a word. A negative hyphen width turns hyphens off. */
    private static Split split(final List<Glyph> text, final int width, final int hyphenWidth, final ToIntFunction<List<Glyph>> measure) {
        final int plain = fit(text, width, 0, measure);
        if (hyphenWidth < 0 || !hyphenates(text, plain)) {
            return new Split(text.subList(0, plain), text.size() - plain);
        }
        final int hyphenated = fit(text, width, hyphenWidth, measure);
        if (!hyphenates(text, hyphenated)) {
            return new Split(text.subList(0, plain), text.size() - plain);
        }
        final List<Glyph> head = new ArrayList<>(text.subList(0, hyphenated));
        head.add(new Glyph('-', head.getLast().style(), false));
        return new Split(head, text.size() - hyphenated);
    }

    /** The native search drops one character at a time from the end, but always keeps one. */
    private static int fit(final List<Glyph> text, final int width, final int extra, final ToIntFunction<List<Glyph>> measure) {
        int length = text.size();
        while (length >= 2 && measure.applyAsInt(text.subList(0, length)) + extra > width) {
            length--;
        }
        return length;
    }

    /** Native 0x140e6bbc0: no hyphen at either end of the text, next to a hyphen, after a space or beside wide script. */
    private static boolean hyphenates(final List<Glyph> text, final int split) {
        if (split == 0 || split == text.size()) {
            return false;
        }
        final int left = text.get(split - 1).codePoint();
        final int right = text.get(split).codePoint();
        return left != '-' && right != '-' && left != ' ' && !wide(left) && !wide(right);
    }

    private static boolean wide(final int codePoint) {
        return codePoint >= 0x1100 && codePoint <= 0x11FF
                || codePoint >= 0x2329 && codePoint <= 0x232A
                || codePoint >= 0x2E80 && codePoint <= 0xA4CF
                || codePoint >= 0xAC00 && codePoint <= 0xD7FF
                || codePoint >= 0xF900 && codePoint <= 0xFAFF
                || codePoint >= 0xFE10 && codePoint <= 0xFE6F
                || codePoint >= 0xFF01 && codePoint <= 0xFFEF
                || codePoint >= 0x1B000 && codePoint <= 0x1B16F
                || codePoint >= 0x20000 && codePoint <= 0x323AF;
    }

    private static List<Glyph> concat(final List<Glyph> first, final List<Glyph> second) {
        final List<Glyph> result = new ArrayList<>(first.size() + second.size());
        result.addAll(first);
        result.addAll(second);
        return result;
    }

    private static FormattedCharSequence sequence(final List<Glyph> glyphs) {
        return sink -> {
            for (int i = 0; i < glyphs.size(); i++) {
                if (!sink.accept(i, glyphs.get(i).style(), glyphs.get(i).codePoint())) {
                    return false;
                }
            }
            return true;
        };
    }

    /** {@code styleStart} marks the first glyph after a formatting code. */
    record Glyph(int codePoint, Style style, boolean styleStart) {
    }

    private record Split(List<Glyph> head, int tail) {
    }

}
