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
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonNull;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Map;
import java.util.function.Function;
import net.pistonmaster.cubeconverter.ui.UiBindings;
import net.pistonmaster.cubeconverter.ui.UiExpressions;

/** Client scanner recovery and string division for CubeConverter UI expressions. */
public final class NativeUiExpressions {

    static final UiBindings BINDINGS = new UiBindings(NativeUiExpressions::evaluate);
    private static final UiExpressions.Syntax SYNTAX = new UiExpressions.Syntax() {
        @Override
        public boolean acceptUnmatchedClosers() {
            return true;
        }

        @Override
        public JsonElement divideStrings(final String left, final String right) {
            return new JsonPrimitive(occurrences(left, right));
        }
    };

    private NativeUiExpressions() {
    }

    public static JsonElement evaluate(final String input, final Map<String, JsonElement> values) {
        return evaluate(input, key -> values.getOrDefault(key, JsonNull.INSTANCE));
    }

    public static JsonElement evaluate(final String input, final Function<String, JsonElement> values) {
        if (input.length() > 8192) {
            throw new IllegalArgumentException("UI expression is too long");
        }
        return UiExpressions.evaluate(groupInput(input), values, SYNTAX);
    }

    /** Retain the native scanner's completed groups before applying operator precedence. */
    private static String groupInput(final String input) {
        final ArrayList<StringBuilder> groups = new ArrayList<>();
        groups.add(new StringBuilder());
        int start = 0;
        int offset = 0;
        while (offset < input.length()) {
            final char first = input.charAt(start);
            if (start == offset) {
                if (Character.isWhitespace(first)) {
                    groups.getLast().append(first);
                    start = ++offset;
                } else if (first == '(') {
                    if (groups.size() >= 64) {
                        throw new IllegalArgumentException("UI expression is too deep");
                    }
                    groups.add(new StringBuilder());
                    start = ++offset;
                } else {
                    offset++;
                }
                continue;
            }

            if (first == '\'' || first == '"') {
                while (offset < input.length() && input.charAt(offset) != first) {
                    if (input.charAt(offset) == '\\') {
                        offset++;
                    }
                    offset++;
                }
                if (offset >= input.length()) {
                    throw new IllegalArgumentException("Unclosed UI string");
                }
                groups.getLast().append(input, start, ++offset);
            } else if ("=<>+-*/".indexOf(first) >= 0 || Character.isWhitespace(input.charAt(offset))
                    || "()$=<>+-*/".indexOf(input.charAt(offset)) >= 0) {
                // A ')' at token start is a pending token, not an immediate group close. It is discarded;
                // only a ')' at the next token boundary closes a group. Adjacent closers can therefore
                // group an expression differently from conventional parenthesis parsing.
                if (first != ')') {
                    groups.getLast().append(input, start, offset);
                }
            } else {
                offset++;
                continue;
            }

            if (offset < input.length() && input.charAt(offset) == ')') {
                if (groups.size() > 1) {
                    final StringBuilder completed = groups.removeLast();
                    groups.getLast().append('(').append(completed).append(')');
                } else {
                    groups.getLast().append(')');
                }
                offset++;
            }
            start = offset;
        }
        if (start < input.length() && input.charAt(start) != ')') {
            groups.getLast().append(input, start, input.length());
        }
        // The parser publishes the current group at end of input, including an unfinished inner group.
        return groups.getLast().toString();
    }

    public static boolean truth(final JsonElement value) {
        return UiExpressions.truth(value);
    }

    public static String text(final JsonElement value) {
        return UiExpressions.text(value);
    }

    private static int occurrences(final String text, final String part) {
        int count = 0;
        for (int index = text.indexOf(part); index >= 0; index = text.indexOf(part, index + part.length())) {
            count++;
        }
        return count;
    }

}
