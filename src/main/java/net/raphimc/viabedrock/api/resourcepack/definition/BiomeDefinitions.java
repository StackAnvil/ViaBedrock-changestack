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
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.ArrayList;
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
        final Map<String, List<String>> legacyFog = new HashMap<>();
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            if (pack.content().contains("biomes_client.json")) {
                try {
                    final var biomes = ClientBiome.legacy(pack.content().getJson("biomes_client.json"));
                    final var defaults = biomes.get("default");
                    if (defaults != null) {
                        try {
                            this.readDefaultAppearance(defaults);
                        } catch (final Throwable e) {
                            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse default fog colors in pack " + pack.key(), e);
                        }
                    }
                    if (resourcePackStorage.isServerPack(pack)
                            || resourcePackStorage.getBaseGameVersion().compareTo(CLIENT_BIOMES_VERSION) < 0) {
                        loadLegacyFog(biomes, legacyFog);
                    }
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse legacy biomes in pack " + pack.key(), e);
                }
            }
            for (String biomePath : pack.content().getFilesDeep("biomes/", ".json")) {
                try {
                    final ClientBiome biome = ClientBiome.DECODER.decode(pack.content().getJson(biomePath), biomePath);
                    final String name = Key.namespaced(biome.identifier());
                    final BiomeDefinition biomeDefinition = new BiomeDefinition(name);
                    if (biome.skyColor() != null) {
                        biomeDefinition.skyColor = color(biome.skyColor());
                    }
                    if (biome.waterColor() != null) {
                        biomeDefinition.waterSurfaceColor = color(biome.waterColor());
                    }
                    final Float opacity = biome.waterOpacity();
                    if (opacity != null && opacity >= 0 && opacity <= 1) {
                        biomeDefinition.waterSurfaceOpacity = opacity;
                    }
                    if (biome.fogIdentifier() != null) {
                        biomeDefinition.fog = Key.namespaced(biome.fogIdentifier());
                    }
                    this.biomes.put(name, biomeDefinition);
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse biome definition " + biomePath + " in pack " + pack.key(), e);
                }
            }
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

    private static void loadLegacyFog(final Map<String, ClientBiome.Legacy> biomes, final Map<String, List<String>> bindings) {
        final var defaults = biomes.get("default");
        if (defaults != null && defaults.removePriorFog()) {
            bindings.clear();
        }
        biomes.forEach((key, biome) -> {
            if (biome.fogIdentifier() == null) {
                return;
            }
            final String name = key.equals("default") ? key : Key.namespaced(key);
            final List<String> fog = new ArrayList<>();
            if (biome.inheritFog()) {
                fog.addAll(bindings.getOrDefault(name, List.of()));
            }
            fog.add(Key.namespaced(biome.fogIdentifier()));
            bindings.put(name, List.copyOf(fog));
        });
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
