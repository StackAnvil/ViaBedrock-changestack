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
package com.viaversion.viafabricplus.bedrock.camera;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Default permutation tags from the protocol 2259 server. */
final class BedrockAimBlockTags {

    private static final Map<String, List<String>> TAGS = load();

    private BedrockAimBlockTags() {
    }

    static List<String> of(final String identifier) {
        return TAGS.getOrDefault(identifier, List.of());
    }

    private static Map<String, List<String>> load() {
        final var tags = new HashMap<String, List<String>>();
        final var stream = BedrockAimBlockTags.class.getResourceAsStream("/assets/viafabricplus-bedrock/aim_block_tags.json");
        try (var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> {
                for (final var block : entry.getValue().getAsJsonArray()) {
                    tags.computeIfAbsent(block.getAsString(), _ -> new ArrayList<>()).add(entry.getKey());
                }
            });
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
        tags.replaceAll((_, values) -> List.copyOf(values));
        return Map.copyOf(tags);
    }

}
