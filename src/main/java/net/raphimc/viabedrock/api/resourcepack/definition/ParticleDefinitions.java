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

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.ResourceLibrary;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

public class ParticleDefinitions {

    private final Map<String, ParticleDefinition> particles = new HashMap<>();

    public ParticleDefinitions(final ResourcePackStorage resourcePackStorage) {
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (String particlePath : pack.content().getFilesDeep("particles/", ".json")) {
                this.handle(pack, particlePath);
            }
            for (String particlePath : pack.content().getFilesDeep("__brarchive/particles/", ".json")) {
                this.handle(pack, particlePath);
            }
        }
    }

    private void handle(final ResourcePack pack, final String particlePath) {
        try {
            final JsonObject document = pack.content().getJson(particlePath);
            final String identifier = Key.namespaced(ResourceLibrary.identifier(document, "particle_effect"));
            final ParticleDefinition particleDefinition = new ParticleDefinition(identifier);
            this.particles.put(identifier, particleDefinition);
            if (document.getAsJsonObject("particle_effect").get("components") instanceof JsonObject components) {
                particleDefinition.burst = Burst.read(components);
            }
        } catch (final Throwable e) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse particle definition " + particlePath + " in pack " + pack.key(), e);
        }
    }

    public ParticleDefinition get(final String identifier) {
        return this.particles.get(identifier);
    }

    public Map<String, ParticleDefinition> particles() {
        return Collections.unmodifiableMap(this.particles);
    }

    /** A single opaque point burst can retain its count and tint without evaluating the emitter graph. */
    public record Burst(int count, int color) {

        static Burst read(final JsonObject components) {
            if (!(components.get("minecraft:emitter_rate_instant") instanceof JsonObject instant)
                    || !(components.get("minecraft:particle_appearance_tinting") instanceof JsonObject tint)
                    || !(components.get("minecraft:particle_appearance_billboard") instanceof JsonObject)
                    || components.has("minecraft:emitter_lifetime_looping")
                    || components.keySet().stream().anyMatch(key -> key.startsWith("minecraft:emitter_shape_") && !key.equals("minecraft:emitter_shape_point"))) {
                return null;
            }
            final double count = number(instant.get("num_particles"));
            if (!(count >= 1 && count == Math.floor(count))) {
                return null;
            }
            final JsonElement color = tint.get("color");
            final int rgb;
            if (color != null && color.isJsonPrimitive() && color.getAsJsonPrimitive().isString()
                    && color.getAsString().matches("#(?:[fF]{2})?[a-fA-F0-9]{6}")) {
                final String hex = color.getAsString();
                rgb = Integer.parseInt(hex.substring(hex.length() - 6), 16);
            } else if (color != null && color.isJsonArray()) {
                final var channels = color.getAsJsonArray();
                if (channels.size() != 3 && !(channels.size() == 4 && number(channels.get(3)) == 1)) {
                    return null;
                }
                int packed = 0;
                for (int i = 0; i < 3; i++) {
                    final double channel = number(channels.get(i));
                    if (!(channel >= 0 && channel <= 1)) {
                        return null;
                    }
                    packed = packed << 8 | (int) Math.round(channel * 255);
                }
                rgb = packed;
            } else {
                return null;
            }
            return new Burst(Math.min(2000, (int) count), 0xFF000000 | rgb);
        }

        private static double number(final JsonElement value) {
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                return Double.NaN;
            }
            final double number = value.getAsDouble();
            return Double.isFinite(number) ? number : Double.NaN;
        }

    }

    public static class ParticleDefinition {

        private Burst burst;

        private final String identifier;

        public ParticleDefinition(final String identifier) {
            this.identifier = identifier;
        }

        public Burst burst() {
            return this.burst;
        }

        public String identifier() {
            return this.identifier;
        }

    }

}
