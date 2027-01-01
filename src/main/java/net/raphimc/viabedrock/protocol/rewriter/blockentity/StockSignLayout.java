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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/** Insert display breaks before Java clips each of the four sign rows. */
record StockSignLayout(int width, boolean hyphenate, IntUnaryOperator advance) {

    private static final Set<String> NO_HYPHENS = Set.of("ja_jp", "ko_kr", "zh_cn", "zh_tw");

    StockSignLayout(final boolean hanging, final String language, final IntUnaryOperator advance) {
        this(hanging ? 60 : 89, !NO_HYPHENS.contains(language.toLowerCase(Locale.ROOT)), advance);
    }

    String wrap(final String text, final boolean persist) {
        final List<String> rows = new ArrayList<>(4);
        boolean bold = false;
        for (final String line : text.split("\n", -1)) {
            if (rows.size() == 4) {
                break;
            }
            final List<Glyph> glyphs = new ArrayList<>();
            int start = 0;
            for (int i = 0; i < line.length(); ) {
                final int point = line.codePointAt(i);
                i += Character.charCount(point);
                if (point == '§' && i < line.length()) {
                    final char code = Character.toLowerCase(line.charAt(i++));
                    if (code == 'l' || code == 'r') {
                        bold = code == 'l';
                    }
                    continue;
                }
                final int units = this.advance.applyAsInt(point);
                if (units == 0) {
                    // A client fallback font owns this glyph. Its width is unknown here.
                    return text;
                }
                glyphs.add(new Glyph(point, start, i, units + (bold ? 1 : 0)));
                start = i;
            }
            if (!persist) {
                bold = false;
            }
            if (glyphs.isEmpty()) {
                rows.add(line);
                continue;
            }
            int first = 0;
            while (first < glyphs.size() && rows.size() < 4) {
                int end = first;
                int used = 0;
                int word = first;
                while (end < glyphs.size() && used + glyphs.get(end).units <= this.width) {
                    final Glyph glyph = glyphs.get(end++);
                    used += glyph.units;
                    if (glyph.point == ' ') {
                        word = end;
                    }
                }
                boolean hyphen = false;
                if (end == glyphs.size()) {
                    rows.add(line.substring(glyphs.get(first).start));
                    break;
                } else if (glyphs.get(end).point == ' ') {
                    end++;
                } else if (word > first && this.shortWord(glyphs, word)) {
                    end = word;
                } else if (this.hyphenate && end > first && canSplit(glyphs, end)) {
                    final int dash = this.advance.applyAsInt('-');
                    int split = end;
                    while (split > first && used + dash > this.width) {
                        used -= glyphs.get(--split).units;
                    }
                    if (dash > 0 && split > first && canSplit(glyphs, split)) {
                        end = split;
                        hyphen = true;
                    }
                }
                end = Math.max(first + 1, end);
                rows.add(line.substring(glyphs.get(first).start, glyphs.get(end - 1).end) + (hyphen ? "-" : ""));
                first = end;
            }
        }
        return String.join("\n", rows);
    }

    private boolean shortWord(final List<Glyph> glyphs, final int start) {
        int length = 0;
        for (int i = start; i < glyphs.size() && glyphs.get(i).point != ' '; i++) {
            length += glyphs.get(i).units;
        }
        return length < this.width;
    }

    private static boolean canSplit(final List<Glyph> glyphs, final int split) {
        final int left = glyphs.get(split - 1).point;
        final int right = glyphs.get(split).point;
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

    private record Glyph(int point, int start, int end, int units) { }

}
