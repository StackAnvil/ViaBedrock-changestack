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
package net.raphimc.viabedrock.protocol.model;

import java.util.Objects;

/** A name and auxiliary value before native definition lookup and Item construction. */
public record NativeItemName(String identifier, int auxiliary) {

    public NativeItemName {
        Objects.requireNonNull(identifier);
    }

    /** Parse the native legacy spelling. An absent name does not construct a lookup query. */
    public static NativeItemName parse(final String input, final int auxiliary) {
        if (input.isEmpty()) {
            return null;
        }
        final String[] parts = input.split(":", -1);
        final int count = parts.length - (parts[parts.length - 1].isEmpty() ? 1 : 0);
        final boolean numeric = count >= 2 && numericSuffix(input.substring(input.indexOf(':') + 1));
        final String namespace = count < 2 || numeric ? "minecraft" : lowercase(parts[0]);
        String name = lowercase(parts[count < 2 || numeric ? 0 : 1]);
        final Integer parsed = numeric ? metadata(parts[1]) : count >= 3 ? metadata(parts[2]) : null;
        if (name.startsWith("tile.")) {
            name = name.substring(5);
        }
        return new NativeItemName(namespace + ':' + name, parsed != null ? parsed : auxiliary);
    }

    private static boolean numericSuffix(final String value) {
        // The native digit predicate reads a C string from the second field's start.
        for (int index = 0; index < value.length() && value.charAt(index) != 0; index++) {
            final char digit = value.charAt(index);
            if (digit < '0' || digit > '9') {
                return false;
            }
        }
        return true;
    }

    private static Integer metadata(final String value) {
        int index = 0;
        while (index < value.length() && whitespace(value.charAt(index))) {
            index++;
        }
        final boolean negative = index < value.length() && value.charAt(index) == '-';
        if (index < value.length() && (value.charAt(index) == '+' || negative)) {
            index++;
        }
        final int start = index;
        int result = 0;
        while (index < value.length() && value.charAt(index) >= '0' && value.charAt(index) <= '9') {
            result = result * 10 + value.charAt(index++) - '0';
            if (result > 255) {
                return null;
            }
        }
        return index == start || negative && result != 0 ? null : result;
    }

    private static boolean whitespace(final char value) {
        return value == ' ' || value >= '\t' && value <= '\r';
    }

    private static String lowercase(final String value) {
        final StringBuilder result = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            final char character = value.charAt(index);
            result.append(character >= 'A' && character <= 'Z' ? (char) (character + ('a' - 'A')) : character);
        }
        return result.toString();
    }

}
