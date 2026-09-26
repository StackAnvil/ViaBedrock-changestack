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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

final class ItemStackSizes {

    private static final Map<String, Integer> SIZES = load();

    static int get(final String identifier) {
        return SIZES.getOrDefault(identifier, 64);
    }

    private static Map<String, Integer> load() {
        final String path = "/assets/viabedrock/data/bedrock/item_stack_sizes.json";
        try (InputStream stream = ItemStackSizes.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing item stack sizes: " + path);
            }
            final Map<String, Integer> sizes = new HashMap<>();
            final var values =
                    JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                            .getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : values.entrySet()) {
                sizes.put(entry.getKey(), entry.getValue().getAsInt());
            }
            return Map.copyOf(sizes);
        } catch (final IOException e) {
            throw new IllegalStateException("Failed to load item stack sizes", e);
        }
    }

    private ItemStackSizes() { }

}
