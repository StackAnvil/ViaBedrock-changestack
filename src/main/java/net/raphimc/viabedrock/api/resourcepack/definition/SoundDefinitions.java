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
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.SoundEvents;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

// https://wiki.bedrock.dev/concepts/sounds.html
public class SoundDefinitions {

    private final Map<String, SoundDefinition> soundDefinitions = new HashMap<>();
    private final Map<String, EventSound> eventSounds = new HashMap<>();
    private final Map<String, EventSounds> entitySounds = new HashMap<>();
    private final Map<String, EventSounds> blockSounds = new HashMap<>();

    private final StockSounds stock;

    public SoundDefinitions(final ResourcePackStorage resourcePackStorage) {
        final Map<String, JsonObject> authored = new HashMap<>();
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (final String path : List.of("sounds/sound_definitions.json", "__brarchive/sounds/sound_definitions.json")) {
                if (!pack.content().contains(path)) {
                    continue;
                }
                try {
                    JsonObject soundDefinitions = pack.content().getJson(path);
                    soundDefinitions = soundDefinitions.has("sound_definitions") ? soundDefinitions.getAsJsonObject("sound_definitions") : soundDefinitions;
                    for (Map.Entry<String, JsonElement> entry : soundDefinitions.entrySet()) {
                        if (entry.getKey().equals("format_version")) {
                            continue;
                        }
                        final JsonObject entryData = entry.getValue().isJsonObject() ? entry.getValue().getAsJsonObject() : new JsonObject();
                        if (resourcePackStorage.isServerPack(pack)) {
                            authored.put(entry.getKey(), entryData);
                        }
                        final String category = entryData.has("category") && entryData.get("category").isJsonPrimitive() ? entryData.get("category").getAsString() : null;
                        final SoundDefinition soundDefinition = new SoundDefinition(entry.getKey(), category);
                        this.soundDefinitions.put(entry.getKey(), soundDefinition);
                    }
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse sound_definitions.json in pack " + pack.key(), e);
                }
            }
            if (pack.content().contains("sounds.json")) {
                try {
                    final SoundEvents sounds = SoundEvents.read(pack.content().getJson("sounds.json"));
                    sounds.individual().forEach((name, sound) -> {
                        final ConfiguredSound configured = ConfiguredSound.from(sound);
                        if (configured != null) {
                            this.eventSounds.put(name, new EventSound(name, configured));
                        }
                    });
                    for (final var group : List.of(sounds.regular(), sounds.interactive())) {
                        mergeEvents(group.entities(), true, this.entitySounds);
                        mergeEvents(group.blocks(), false, this.blockSounds);
                    }
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse sounds.json in pack " + pack.key(), e);
                }
            }
        }
        this.stock = new StockSounds(resourcePackStorage, authored);
    }

    public StockSounds stock() {
        return this.stock;
    }

    private static void mergeEvents(final Map<String, Map<String, SoundEvents.Event>> groups, final boolean namespace,
                                    final Map<String, EventSounds> target) {
        groups.forEach((key, events) -> {
            final String name = namespace ? Key.namespaced(key) : key;
            final var sounds = target.computeIfAbsent(name, id -> new EventSounds(id, new HashMap<>()));
            events.forEach((event, value) -> {
                final ConfiguredSound configured = ConfiguredSound.from(value.fallback());
                if (configured != null) {
                    sounds.eventSounds().put(event, configured);
                }
            });
        });
    }

    public Map<String, SoundDefinition> soundDefinitions() {
        return Collections.unmodifiableMap(this.soundDefinitions);
    }

    public Map<String, EventSound> eventSounds() {
        return Collections.unmodifiableMap(this.eventSounds);
    }

    public Map<String, EventSounds> entitySounds() {
        return Collections.unmodifiableMap(this.entitySounds);
    }

    public Map<String, EventSounds> blockSounds() {
        return Collections.unmodifiableMap(this.blockSounds);
    }

    public record SoundDefinition(String name, String category) {
    }

    public record ConfiguredSound(String sound, float minVolume, float maxVolume, float minPitch, float maxPitch) {

        public static ConfiguredSound fromJson(final JsonObject obj) {
            return from(SoundEvents.Sound.read(obj));
        }

        private static ConfiguredSound from(final SoundEvents.Sound sound) {
            if (sound == null || sound.name() == null || sound.name().isEmpty()) {
                return null;
            }
            return new ConfiguredSound(sound.name(), sound.volume().min(), sound.volume().max(), sound.pitch().min(), sound.pitch().max());
        }

        public JsonObject toJson() {
            final JsonObject obj = new JsonObject();
            obj.addProperty("sound", this.sound);
            if (this.minVolume != 1F || this.maxVolume != 1F) {
                if (this.minVolume == this.maxVolume) {
                    obj.addProperty("volume", this.minVolume);
                } else {
                    final JsonArray volumeArray = new JsonArray();
                    volumeArray.add(this.minVolume);
                    volumeArray.add(this.maxVolume);
                    obj.add("volume", volumeArray);
                }
            }
            if (this.minPitch != 1F || this.maxPitch != 1F) {
                if (this.minPitch == this.maxPitch) {
                    obj.addProperty("pitch", this.minPitch);
                } else {
                    final JsonArray pitchArray = new JsonArray();
                    pitchArray.add(this.minPitch);
                    pitchArray.add(this.maxPitch);
                    obj.add("pitch", pitchArray);
                }
            }
            return obj;
        }

    }

    public record EventSound(String event, ConfiguredSound sound) {
    }

    public record EventSounds(String identifier, Map<String, ConfiguredSound> eventSounds) {
    }

}
