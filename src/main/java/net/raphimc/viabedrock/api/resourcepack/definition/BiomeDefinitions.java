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

import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.ClientBiome;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public class BiomeDefinitions {

    private static final BaseGameVersion CLIENT_BIOMES_VERSION = new BaseGameVersion(1, 21, 40);

    private final Map<String, BiomeDefinition> biomes = new HashMap<>();
    private final Map<String, List<String>> fogBindings;
    private final List<String> defaultFog;
    private Integer defaultAirColor;
    private Integer defaultWaterColor;
    private Float defaultWaterDistance;

    public BiomeDefinitions(final ResourcePackStorage resourcePackStorage) {
        final var resources = resourcePackStorage.resources();
        final var legacyFog = new HashMap<>(resources.legacyFog(layer ->
                resourcePackStorage.getBaseGameVersion().compareTo(CLIENT_BIOMES_VERSION) < 0
                        || resourcePackStorage.getPackStackBottomToTop().stream().anyMatch(pack ->
                        pack.content() == layer.files() && resourcePackStorage.isServerPack(pack))));
        for (final var layer : resources.legacyBiomes()) {
            final var defaults = layer.biomes().get("default");
            if (defaults != null) {
                try {
                    this.readDefaultAppearance(defaults);
                } catch (final RuntimeException e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse default fog colors in pack " + layer.layer().name(), e);
                }
            }
        }
        for (final var biome : resourcePackStorage.resources().biomes().values()) {
            final String name = Key.namespaced(biome.identifier());
            final BiomeDefinition biomeDefinition = new BiomeDefinition(name);
            final var sky = biome.skyRgb();
            final var water = biome.waterRgb();
            if (sky != null) {
                biomeDefinition.skyColor = sky.rgb();
            }
            if (water != null) {
                biomeDefinition.waterSurfaceColor = water.rgb();
            }
            try {
                final Float opacity = biome.waterOpacity();
                if (opacity != null && opacity >= 0 && opacity <= 1) {
                    biomeDefinition.waterSurfaceOpacity = opacity;
                }
            } catch (final IllegalArgumentException ignored) {
                // Keep the biome colors and use the default opacity for malformed values.
            }
            if (biome.fogIdentifier() != null) {
                biomeDefinition.fog = Key.namespaced(biome.fogIdentifier());
            }
            this.biomes.put(name, biomeDefinition);
        }
        this.defaultFog = legacyFog.getOrDefault("default", List.of());
        legacyFog.remove("default");
        final Map<String, List<String>> bindings = new HashMap<>();
        for (BiomeDefinition biome : this.biomes.values()) {
            if (biome.fog() != null) {
                bindings.put(biome.name(), List.of(biome.fog()));
            }
        }
        // Native legacy fog bindings override modern biome fog, independent of pack order.
        bindings.putAll(legacyFog);
        this.fogBindings = Map.copyOf(bindings);
    }

    /**
     * Reads the color-only default that modern clients keep when the entry has no {@code fog_identifier}. Native reparses
     * {@code fog_color}, {@code water_fog_color} and {@code water_fog_distance} from the default entry for its data fog
     * layer (default-entry parser 0x141e9eac0), so the last pack with a value wins.
     */
    private void readDefaultAppearance(final ClientBiome.Legacy defaults) {
        if (defaults.fogColor() != null) {
            this.defaultAirColor = color(defaults.fogColor());
        }
        if (defaults.waterFogColor() != null) {
            this.defaultWaterColor = color(defaults.waterFogColor());
        }
        final Float distance = defaults.waterFogDistance();
        if (distance != null && distance >= 0) {
            this.defaultWaterDistance = distance;
        }
    }

    private static int color(final String value) {
        return Integer.parseInt(value.substring(1, 7), 16);
    }

    public Map<String, List<String>> fogBindings() {
        return this.fogBindings;
    }

    public List<String> defaultFog() {
        return this.defaultFog;
    }

    /** The default {@code fog_color}, or null when no pack entry defines one. */
    public Integer defaultAirColor() {
        return this.defaultAirColor;
    }

    /** The default {@code water_fog_color}, or null when no pack entry defines one. */
    public Integer defaultWaterColor() {
        return this.defaultWaterColor;
    }

    /** The default {@code water_fog_distance}, or null when no pack entry defines one. */
    public Float defaultWaterDistance() {
        return this.defaultWaterDistance;
    }

    public BiomeDefinition get(final String name) {
        return this.biomes.get(Key.namespaced(name));
    }

    public Map<String, BiomeDefinition> biomes() {
        return Collections.unmodifiableMap(this.biomes);
    }

    public static class BiomeDefinition {

        private final String name;
        private Integer skyColor;
        private Integer waterSurfaceColor;
        private Float waterSurfaceOpacity;
        private String fog;

        public BiomeDefinition(final String name) {
            this.name = name;
        }

        public String name() {
            return this.name;
        }

        public Integer skyColor() {
            return this.skyColor;
        }

        public Integer waterSurfaceColor() {
            return this.waterSurfaceColor;
        }

        /** The {@code surface_opacity} of {@code minecraft:water_appearance}, or null when the biome does not set one. */
        public Float waterSurfaceOpacity() {
            return this.waterSurfaceOpacity;
        }

        public String fog() {
            return this.fog;
        }

    }

}
