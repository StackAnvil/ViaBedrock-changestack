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
package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Inventory icons of vanilla data-driven items whose minecraft:icon component names a different atlas entry than the
 * item identifier. Protocol 2225 item registries from BDS 1.26.60.6 and CubeCraft list minecraft:wooden_spear with the
 * wood_spear icon, for example. Resource packs are converted before the item registry arrives, so the table ships
 * with the mappings.
 */
public final class VanillaItemIcons {

    private static final Map<String, String> ICONS = load();

    private VanillaItemIcons() {
    }

    public static String icon(final String identifier) {
        return ICONS.get(identifier);
    }

    private static Map<String, String> load() {
        try (InputStream input = VanillaItemIcons.class.getClassLoader().getResourceAsStream("assets/viabedrock/data/bedrock/item_icons.json")) {
            if (input == null) {
                throw new IllegalStateException("Missing vanilla item icon mappings");
            }
            final JsonObject json = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            final Map<String, String> icons = new HashMap<>();
            for (final Map.Entry<String, JsonElement> entry : json.entrySet()) {
                icons.put(entry.getKey(), entry.getValue().getAsString());
            }
            return Map.copyOf(icons);
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

}
