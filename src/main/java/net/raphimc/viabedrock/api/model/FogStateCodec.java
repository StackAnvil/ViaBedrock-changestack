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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.stackanvil.environment.FogState;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.pistonmaster.stackanvil.environment.FogState.Layer;
import net.pistonmaster.stackanvil.environment.FogState.Distance;
import net.pistonmaster.stackanvil.environment.FogState.Transition;

public final class FogStateCodec {

    public static final Type<FogState> TYPE = new Type<>(FogState.class) {
        @Override
        public FogState read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != FogState.VERSION) {
                throw new IllegalArgumentException("Unsupported fog payload version");
            }
            final int count = boundedCount(buffer, FogState.MAX_LAYERS);
            final List<Layer> layers = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                layers.add(readLayer(buffer));
            }
            final int biomeCount = boundedCount(buffer, FogState.MAX_BIOMES);
            final Map<String, Layer> biomes = new LinkedHashMap<>();
            for (int i = 0; i < biomeCount; i++) {
                final String biome = Types.STRING.read(buffer);
                if (biomes.put(biome, readLayer(buffer)) != null) {
                    throw new IllegalArgumentException("Duplicate fog biome");
                }
            }
            final Map<String, Distance> defaults = readDistances(buffer);
            final int opacityCount = boundedCount(buffer, FogState.MAX_BIOMES);
            final Map<String, Float> waterOpacity = new LinkedHashMap<>();
            for (int i = 0; i < opacityCount; i++) {
                if (waterOpacity.put(Types.STRING.read(buffer), buffer.readFloat()) != null) {
                    throw new IllegalArgumentException("Duplicate water opacity biome");
                }
            }
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected fog payload fields");
            }
            return new FogState(layers, biomes, defaults, waterOpacity);
        }

        @Override
        public void write(final ByteBuf buffer, final FogState state) {
            Types.VAR_INT.writePrimitive(buffer, FogState.VERSION);
            Types.VAR_INT.writePrimitive(buffer, state.layers().size());
            for (final Layer layer : state.layers()) {
                writeLayer(buffer, layer);
            }
            Types.VAR_INT.writePrimitive(buffer, state.biomes().size());
            for (final Map.Entry<String, Layer> entry : state.biomes().entrySet()) {
                Types.STRING.write(buffer, entry.getKey());
                writeLayer(buffer, entry.getValue());
            }
            writeDistances(buffer, state.defaults());
            Types.VAR_INT.writePrimitive(buffer, state.waterOpacity().size());
            for (final Map.Entry<String, Float> entry : state.waterOpacity().entrySet()) {
                Types.STRING.write(buffer, entry.getKey());
                buffer.writeFloat(entry.getValue());
            }
        }

        private static Layer readLayer(final ByteBuf buffer) {
            return new Layer(Types.STRING.read(buffer), readDistances(buffer));
        }

        private static void writeLayer(final ByteBuf buffer, final Layer layer) {
            Types.STRING.write(buffer, layer.identifier());
            writeDistances(buffer, layer.distances());
        }

        private static Map<String, Distance> readDistances(final ByteBuf buffer) {
            final int count = boundedCount(buffer, FogState.MAX_SETTINGS);
            final Map<String, Distance> distances = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                final String medium = Types.STRING.read(buffer);
                final float start = buffer.readFloat();
                final float end = buffer.readFloat();
                final int color = buffer.readInt();
                final boolean renderRelative = buffer.readBoolean();
                final Transition transition = buffer.readBoolean() ? new Transition(new Distance(buffer.readFloat(), buffer.readFloat(),
                        buffer.readInt(), buffer.readBoolean()), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat()) : null;
                final Distance distance = new Distance(start, end, color, renderRelative, transition);
                if (distances.put(medium, distance) != null) {
                    throw new IllegalArgumentException("Duplicate fog medium");
                }
            }
            return distances;
        }

        private static void writeDistances(final ByteBuf buffer, final Map<String, Distance> distances) {
            Types.VAR_INT.writePrimitive(buffer, distances.size());
            for (final Map.Entry<String, Distance> entry : distances.entrySet()) {
                Types.STRING.write(buffer, entry.getKey());
                final Distance distance = entry.getValue();
                buffer.writeFloat(distance.start()).writeFloat(distance.end()).writeInt(distance.color()).writeBoolean(distance.renderRelative());
                final Transition transition = distance.transition();
                buffer.writeBoolean(transition != null);
                if (transition != null) {
                    final Distance initial = transition.initial();
                    buffer.writeFloat(initial.start()).writeFloat(initial.end()).writeInt(initial.color()).writeBoolean(initial.renderRelative());
                    buffer.writeFloat(transition.minPercent()).writeFloat(transition.midSeconds()).writeFloat(transition.midPercent())
                            .writeFloat(transition.maxSeconds());
                }
            }
        }

        private static int boundedCount(final ByteBuf buffer, final int maximum) {
            final int count = Types.VAR_INT.readPrimitive(buffer);
            if (count < 0 || count > maximum) {
                throw new IllegalArgumentException("Invalid fog payload count");
            }
            return count;
        }
    };

    private FogStateCodec() { }

}
