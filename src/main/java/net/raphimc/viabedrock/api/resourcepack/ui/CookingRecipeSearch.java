/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Supplier;

/** Searches native item names first, then formatting-free display labels on a miss. */
public final class CookingRecipeSearch {

    private final byte[] query;

    public CookingRecipeSearch(final String query) {
        this(query.getBytes(StandardCharsets.UTF_8));
    }

    public CookingRecipeSearch(final byte[] query) {
        this.query = NativeSearchNormalization.normalize(Objects.requireNonNull(query));
    }

    /** Name producers remain lazy. Empty queries need neither producer; a primary match skips the label. */
    public boolean matches(final Supplier<byte[]> primaryName, final Supplier<byte[]> secondaryLabel) {
        return this.query.length == 0 || this.contains(NativeSearchNormalization.normalize(primaryName.get()))
                || this.contains(NativeSearchNormalization.normalize(stripFormatting(secondaryLabel.get())));
    }

    /** Native search drops incomplete section signs and recognizes only digits and lowercase a through w. */
    public static byte[] stripFormatting(final byte[] input) {
        final var output = new ByteArrayOutputStream(input.length);
        int state = 0;
        for (final byte value : input) {
            final int next = Byte.toUnsignedInt(value);
            if (state == 0) {
                if (next == 0xC2) {
                    state = 1;
                } else {
                    output.write(next);
                }
            } else if (state == 1) {
                if (next == 0xA7) {
                    state = 2;
                } else {
                    output.write(0xC2);
                    output.write(next);
                    state = 0;
                }
            } else {
                if (!(next >= '0' && next <= '9' || next >= 'a' && next <= 'w')) {
                    output.write(0xC2);
                    output.write(0xA7);
                    output.write(next);
                }
                state = 0;
            }
        }
        return output.toByteArray();
    }

    private boolean contains(final byte[] text) {
        for (int offset = 0; offset <= text.length - this.query.length; offset++) {
            if (Arrays.equals(this.query, 0, this.query.length, text, offset, offset + this.query.length)) {
                return true;
            }
        }
        return false;
    }

}
