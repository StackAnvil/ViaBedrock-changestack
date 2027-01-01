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
import net.pistonmaster.cubeconverter.animation.Expression;
import net.pistonmaster.cubeconverter.particle.ParticleBillboard;
import net.pistonmaster.cubeconverter.particle.ParticleComponents;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;

public class ParticleDefinitions {

    private final Map<String, ParticleDefinition> particles = new HashMap<>();

    public ParticleDefinitions(final ResourcePackStorage resourcePackStorage) {
        final var definitions = resourcePackStorage.resources().particleDefinitions();
        for (final String identifier : definitions.names()) {
            final var entry = definitions.find(identifier).orElse(null);
            final ParticleDefinition particle = new ParticleDefinition(identifier);
            this.particles.put(identifier, particle);
            if (entry != null) {
                try {
                    final var effect = entry.value();
                    particle.burst = Burst.read(effect.components(), () -> {
                        if (resourcePackStorage.getPackStackTopToBottom().stream().noneMatch(pack ->
                                resourcePackStorage.isServerPack(pack) && pack.content() == entry.source().layer().files())) {
                            return null;
                        }
                        final var texture = resourcePackStorage.texture(effect.appearance().texture());
                        return texture == null ? null : spriteColor(texture.getImage(), effect.parsedComponents().billboard());
                    });
                } catch (final RuntimeException e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse burst " + identifier, e);
                }
            }
        }
    }

    public ParticleDefinition get(final String identifier) {
        return this.particles.get(identifier);
    }

    public Map<String, ParticleDefinition> particles() {
        return Collections.unmodifiableMap(this.particles);
    }

    private static float constant(final List<Expression> vector, final int axis, final float fallback) {
        if (vector == null) {
            return fallback;
        }
        return vector.get(axis) instanceof Expression.Constant value ? value.value() : Float.NaN;
    }

    /** Sample the initial frame only. A shared texture can contain other effects or animation frames. */
    private static Integer spriteColor(final BufferedImage image, final ParticleBillboard billboard) {
        if (image == null) {
            return null;
        }
        final var frame = billboard.flipbook();
        if (frame != null && frame.base().stream().anyMatch(operand -> operand.script() != null)) {
            return null;
        }
        final float u = frame == null ? constant(billboard.uv(), 0, 0) : frame.base().get(0).number();
        final float v = frame == null ? constant(billboard.uv(), 1, 0) : frame.base().get(1).number();
        final float width = frame == null ? constant(billboard.uvSize(), 0, 1) : frame.size().get(0);
        final float height = frame == null ? constant(billboard.uvSize(), 1, 1) : frame.size().get(1);
        final float left = Math.min(u, u + width) / billboard.width();
        final float right = Math.max(u, u + width) / billboard.width();
        final float top = Math.min(v, v + height) / billboard.height();
        final float bottom = Math.max(v, v + height) / billboard.height();
        if (!(left >= 0 && right <= 1 && left < right && top >= 0 && bottom <= 1 && top < bottom)) {
            return null;
        }
        final int x0 = (int) (left * image.getWidth());
        final int y0 = (int) (top * image.getHeight());
        final int x1 = (int) Math.ceil(right * image.getWidth());
        final int y1 = (int) Math.ceil(bottom * image.getHeight());
        // Bound work per sprite and ignore the RGB values of transparent background pixels.
        final int dx = Math.max(1, Math.ceilDiv(x1 - x0, 32));
        final int dy = Math.max(1, Math.ceilDiv(y1 - y0, 32));
        int weight = 0;
        int red = 0;
        int green = 0;
        int blue = 0;
        for (int y = y0; y < y1; y += dy) {
            for (int x = x0; x < x1; x += dx) {
                final int argb = image.getRGB(x, y);
                final int alpha = argb >>> 24;
                weight += alpha;
                red += alpha * (argb >>> 16 & 255);
                green += alpha * (argb >>> 8 & 255);
                blue += alpha * (argb & 255);
            }
        }
        return weight == 0 ? null : 0xFF000000 | red / weight << 16 | green / weight << 8 | blue / weight;
    }

    /** Java dust retains the count, origin and a single color from an instant point emitter. */
    public record Burst(int count, int color, Position3f offset) {

        static Burst read(final JsonObject components, final Supplier<Integer> sprite) {
            if (!(components.get("minecraft:emitter_rate_instant") instanceof JsonObject instant)
                    || !(components.get("minecraft:particle_appearance_billboard") instanceof JsonObject)
                    || components.has("minecraft:emitter_lifetime_looping")
                    || components.keySet().stream().anyMatch(key -> key.startsWith("minecraft:emitter_shape_") && !key.equals("minecraft:emitter_shape_point"))) {
                return null;
            }
            final double count = number(instant.get("num_particles"));
            if (!(count >= 1 && count == Math.floor(count))) {
                return null;
            }
            final var point = new ParticleComponents(components).shape().offset();
            final Position3f offset = point == null ? Position3f.ZERO : new Position3f(
                    constant(point, 0, 0), constant(point, 1, 0), constant(point, 2, 0));
            if (!Float.isFinite(offset.x()) || !Float.isFinite(offset.y()) || !Float.isFinite(offset.z())) {
                return null;
            }
            final int particles = Math.min(2000, (int) count);
            if (!components.has("minecraft:particle_appearance_tinting")) {
                final Integer color = sprite.get();
                return color == null ? null : new Burst(particles, color, offset);
            }
            if (!(components.get("minecraft:particle_appearance_tinting") instanceof JsonObject tint)) {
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
            return new Burst(particles, 0xFF000000 | rgb, offset);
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
