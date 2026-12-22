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

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.FogSettings;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.FogState;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public class FogDefinitions {

    private final Map<String, FogDefinition> fogs = new HashMap<>();

    public FogDefinitions(final ResourcePackStorage resourcePackStorage) {
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (String fogPath : pack.content().getFilesDeep("fogs/", ".json")) {
                try {
                    final FogSettings settings = FogSettings.DECODER.decode(pack.content().getJson(fogPath), fogPath);
                    final FogDefinition definition = parse(settings);
                    this.fogs.put(definition.identifier(), definition);
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse fog definition " + fogPath + " in pack " + pack.key(), e);
                }
            }
        }
    }

    public FogDefinition get(final String identifier) {
        return this.fogs.get(identifier);
    }

    public FogDefinition resolve(final List<String> identifiers) {
        final Map<String, Integer> colors = new HashMap<>();
        final Map<String, FogState.Distance> distances = new HashMap<>();
        String identifier = null;
        for (String name : identifiers) {
            final FogDefinition fog = this.get(name);
            if (fog != null) {
                identifier = fog.identifier();
                colors.putAll(fog.colors());
                distances.putAll(fog.distances());
            }
        }
        return identifier != null ? new FogDefinition(identifier, colors, distances) : null;
    }

    static FogDefinition parse(final JsonObject fog) {
        return parse(FogSettings.SETTINGS.decode(fog));
    }

    private static FogDefinition parse(final FogSettings settings) {
        final Map<String, Integer> colors = new HashMap<>();
        final Map<String, FogState.Distance> distances = new HashMap<>();
        settings.distances().forEach((medium, value) -> {
            if (value.color() == null) {
                return;
            }
            colors.put(medium, Integer.parseInt(value.color().substring(1), 16));
            final FogState.Distance setting = distance(value);
            if (setting != null) {
                distances.put(medium, setting);
            }
        });
        return new FogDefinition(Key.namespaced(settings.identifier()), colors, distances);
    }

    private static FogState.Distance distance(final FogSettings.Distance value) {
        if (value.color() == null || value.start() == null || value.end() == null || value.type() == null) {
            return null;
        }
        final boolean relative = switch (value.type()) {
            case "fixed" -> false;
            case "render" -> true;
            default -> throw new IllegalArgumentException("Unknown fog distance type: " + value.type());
        };
        final var transition = value.transition();
        final FogState.Distance initial = transition == null ? null : distance(transition.initial());
        return new FogState.Distance(value.start(), value.end(), Integer.parseInt(value.color().substring(1), 16), relative,
                initial == null ? null : new FogState.Transition(initial, transition.minimumPercent(), transition.midSeconds(),
                        transition.midPercent(), transition.maxSeconds()));
    }

    public record FogDefinition(String identifier, Map<String, Integer> colors, Map<String, FogState.Distance> distances) {
        public FogDefinition {
            colors = Map.copyOf(colors);
            distances = Map.copyOf(distances);
        }
    }

}
