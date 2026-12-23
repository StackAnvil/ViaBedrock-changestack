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
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityData;
import net.pistonmaster.cubeconverter.parser.bedrock.data.impl.BedrockEntityParser;
import net.pistonmaster.cubeconverter.resource.EntityLayers;
import net.pistonmaster.cubeconverter.resource.ResourceLibrary;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

// https://wiki.bedrock.dev/entities/entity-intro-rp.html
public class EntityDefinitions {

    private final Map<String, EntityDefinition> entities = new HashMap<>();
    private final Map<String, JsonObject> descriptions = new HashMap<>();

    public EntityDefinitions(final ResourcePackStorage resourcePackStorage) {
        final int[] target = EntityLayers.engineVersion(new JsonPrimitive(ProtocolConstants.BEDROCK_VERSION_NAME));
        final Map<String, EntityLayers> layers = new HashMap<>();
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            final Map<String, List<JsonObject>> candidates = new HashMap<>();
            for (String path : pack.content().getFilesDeep("entity/", ".json")) {
                try {
                    final JsonObject document = pack.content().getJson(path);
                    if (document.has("minecraft:client_entity")) {
                        final String identifier = Key.namespaced(ResourceLibrary.identifier(document, "minecraft:client_entity"));
                        candidates.computeIfAbsent(identifier, key -> new ArrayList<>()).add(document.getAsJsonObject("minecraft:client_entity"));
                    }
                } catch (final RuntimeException e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to read " + path + " in pack " + pack.key(), e);
                }
            }
            candidates.forEach((identifier, versions) -> {
                try {
                    layers.computeIfAbsent(identifier, key -> new EntityLayers(target)).add(versions);
                } catch (final RuntimeException e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to select " + identifier + " in pack " + pack.key(), e);
                }
            });
        }
        layers.forEach((identifier, layer) -> {
            final JsonObject entity = layer.result();
            if (entity != null) {
                try {
                    final JsonObject document = new JsonObject();
                    document.add("minecraft:client_entity", entity);
                    this.entities.put(identifier, new EntityDefinition(identifier, BedrockEntityParser.parse(document)));
                    this.descriptions.put(identifier, entity.getAsJsonObject("description"));
                } catch (final RuntimeException e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse entity " + identifier, e);
                }
            }
        });
    }

    public EntityDefinition get(final String identifier) {
        return this.entities.get(identifier);
    }

    /** Returns an independent snapshot of the effective description, including fields absent from the converter data model. */
    public JsonObject getDescription(final String identifier) {
        final JsonObject description = this.descriptions.get(identifier);
        return description == null ? null : description.deepCopy();
    }

    /** Combines descriptions without modifying either input; a null lower value starts a new stack. */
    public static JsonObject mergeDescriptions(final JsonObject lower, final JsonObject higher) {
        return EntityLayers.mergeDescriptions(lower, higher);
    }

    public Map<String, EntityDefinition> entities() {
        return Collections.unmodifiableMap(this.entities);
    }

    public record EntityDefinition(String identifier, BedrockEntityData entityData) {
    }

}
