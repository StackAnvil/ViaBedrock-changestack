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
package net.raphimc.viabedrock.api.resourcepack.definition;

import net.raphimc.viabedrock.api.io.NbtUtf8;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Native exact-key lookup followed by cached or ASCII-folded language lookup. */
public final class LanguageLookup implements Function<byte[], byte[]> {

    private final Function<byte[], byte[]> primary;
    private final Map<String, byte[]> folded = new ConcurrentHashMap<>();

    /** Replacing the language table requires a new lookup, discarding its folded-key cache. */
    public LanguageLookup(final Function<byte[], byte[]> primary) {
        this.primary = primary;
    }

    /** Null denotes an absent translation. Empty values still resolve and enter the folded cache. */
    @Override
    public byte[] apply(final byte[] key) {
        if (key.length == 0) {
            return null;
        }
        final byte[] exact = this.primary.apply(key);
        if (exact != null) {
            return exact.clone();
        }
        final String cacheKey = NbtUtf8.decode(key);
        final byte[] cached = this.folded.get(cacheKey);
        if (cached != null) {
            return cached.clone();
        }
        final byte[] lowercase = key.clone();
        for (int index = 0; index < lowercase.length; index++) {
            if (lowercase[index] >= 'A' && lowercase[index] <= 'Z') {
                lowercase[index] += 'a' - 'A';
            }
        }
        final byte[] result = this.primary.apply(lowercase);
        if (result == null) {
            return null;
        }
        this.folded.putIfAbsent(cacheKey, result.clone());
        return result.clone();
    }

}
