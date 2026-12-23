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

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Java can decode Vorbis directly. Never expose pack-controlled paths as Java identifiers. */
public final class StockSounds {

    private final Map<String, Long> durations = new HashMap<>();
    private final Map<String, String> events = new HashMap<>();
    private final Map<String, byte[]> files = new HashMap<>();
    private final JsonObject definitions = new JsonObject();

    public StockSounds(final ResourcePackStorage storage) {
        final List<ResourcePack> packs = storage.getPackStackTopToBottom().stream().filter(storage::isServerPack).toList();
        if (packs.isEmpty() || !storage.getPresentation().usesStockBedrock()) {
            return;
        }
        final Map<String, Double> seconds = new HashMap<>();
        for (final var entry : storage.resources().sounds().definitions().entrySet()) {
            if (packs.stream().noneMatch(pack -> pack.content() == entry.getValue().layer().files())) {
                continue;
            }
            final JsonElement declared = entry.getValue().source().get("sounds");
            final List<JsonElement> choices;
            if (declared != null && declared.isJsonArray() && declared.getAsJsonArray().size() <= 4096) {
                choices = declared.getAsJsonArray().asList();
            } else if (declared != null && declared.isJsonObject() && declared.getAsJsonObject().size() <= 4096) {
                choices = declared.getAsJsonObject().entrySet().stream().sorted((a, b) -> Arrays.compareUnsigned(
                        a.getKey().getBytes(StandardCharsets.UTF_8), b.getKey().getBytes(StandardCharsets.UTF_8))).map(Map.Entry::getValue).toList();
            } else {
                continue;
            }
            final JsonArray samples = new JsonArray();
            int totalWeight = 0;
            long duration = 0;
            for (final JsonElement sample : choices) {
                final JsonObject options = sample.isJsonObject() ? sample.getAsJsonObject() : new JsonObject();
                final JsonElement name = sample.isJsonObject() ? options.get("name") : sample;
                if (name == null || !name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString()) {
                    continue;
                }
                final float volume = number(options, "volume");
                final float pitch = number(options, "pitch");
                final int weight = (int) number(options, "weight");
                if (!(volume > 0) || !(pitch > 0) || weight <= 0 || weight > Integer.MAX_VALUE - totalWeight) {
                    continue;
                }
                final String path = name.getAsString();
                final String file = this.resolve(packs, path);
                if (file == null) {
                    continue;
                }
                final JsonObject javaSample = new JsonObject();
                javaSample.addProperty("name", "viabedrock:" + file);
                totalWeight += weight;
                javaSample.addProperty("volume", volume);
                javaSample.addProperty("pitch", pitch);
                javaSample.addProperty("weight", weight);
                final JsonElement stream = options.get("stream");
                if (stream != null && stream.isJsonPrimitive() && stream.getAsJsonPrimitive().isBoolean()) {
                    javaSample.addProperty("stream", stream.getAsBoolean());
                }
                samples.add(javaSample);
                if (samples.size() == 1) {
                    final double length = seconds.computeIfAbsent(file, key -> seconds(this.files.get(key)));
                    duration = (long) (length * 1_000_000_000D / Math.clamp(pitch, 0.5F, 2F));
                }
            }
            if (!samples.isEmpty()) {
                final String key = "event/" + id(entry.getKey());
                final JsonObject event = new JsonObject();
                event.add("sounds", samples);
                this.definitions.add(key, event);
                this.events.put(entry.getKey(), "viabedrock:" + key);
                // The client picks a random sample. Do not schedule an end for an unknown choice.
                if (samples.size() == 1 && duration > 0) {
                    this.durations.put(entry.getKey(), duration);
                }
            }
        }
    }

    private static float number(final JsonObject options, final String key) {
        final JsonElement value = options.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return 1F;
        }
        final float result = value.getAsFloat();
        return Float.isFinite(result) ? result : 1F;
    }

    private static String id(final String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private String resolve(final List<ResourcePack> packs, final String path) {
        if (!path.startsWith("sounds/") || path.contains("..") || path.contains("\\") || path.endsWith(".fsb") || path.endsWith(".wav")) {
            return null;
        }
        final boolean explicit = path.endsWith(".ogg");
        final String ogg = explicit ? path : path + ".ogg";
        for (final ResourcePack pack : packs) {
            final Content content = pack.content();
            // The first pack with any matching sample wins, then FSB, OGG, WAV within that pack.
            if (!explicit && content.contains(path + ".fsb")) {
                return null;
            }
            if (content.contains(ogg)) {
                final String file = "sample/" + id(ogg);
                if (!this.files.containsKey(file)) {
                    final byte[] bytes = content.get(ogg);
                    if (bytes == null || bytes.length < 58 || bytes[0] != 'O' || bytes[1] != 'g' || bytes[2] != 'g' || bytes[3] != 'S'
                            || bytes[26] != 1 || bytes[27] != 30 || bytes[28] != 1 || !"vorbis".equals(new String(bytes, 29, 6, StandardCharsets.US_ASCII))) {
                        return null;
                    }
                    this.files.put(file, bytes);
                }
                return file;
            }
            if (!explicit && content.contains(path + ".wav")) {
                return null;
            }
        }
        return null;
    }

    /** Vorbis I, appendix A. The final Ogg granule counts PCM samples per channel. */
    private static double seconds(final byte[] bytes) {
        final ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        final int rate = data.getInt(40);
        final int serial = data.getInt(14);
        if (rate <= 0) {
            return 0;
        }
        int offset = 0;
        while (offset <= bytes.length - 27) {
            if (data.getInt(offset) != 0x5367674F || data.getInt(offset + 14) != serial) {
                return 0;
            }
            final int segments = Byte.toUnsignedInt(bytes[offset + 26]);
            int next = offset + 27 + segments;
            if (next > bytes.length) {
                return 0;
            }
            for (int i = 0; i < segments; i++) {
                next += Byte.toUnsignedInt(bytes[offset + 27 + i]);
            }
            if ((bytes[offset + 5] & 4) != 0) {
                final long frames = data.getLong(offset + 6);
                return next == bytes.length && frames > 0 && frames <= 86400L * rate ? (double) frames / rate : 0;
            }
            offset = next;
        }
        return 0;
    }

    public long durationNanos(final String name) {
        return this.durations.getOrDefault(name, 0L);
    }

    public String event(final String name) {
        return this.events.get(name);
    }

    public void write(final Content output) {
        if (!this.events.isEmpty()) {
            output.putJson("assets/viabedrock/sounds.json", this.definitions);
            this.files.forEach((key, bytes) -> output.put("assets/viabedrock/sounds/" + key + ".ogg", bytes));
        }
    }

}
