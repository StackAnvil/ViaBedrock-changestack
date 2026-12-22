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
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.parser.bedrock.geometry.BedrockGeometryParser;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

public class ModelDefinitions {

    private final Map<String, BedrockGeometryModel> entityModels = new HashMap<>();
    private final Map<String, BedrockGeometryModel> blockModels = new HashMap<>();

    public ModelDefinitions(final ResourcePackStorage resourcePackStorage) {
        record Source(ResourcePack pack, String path, JsonObject document) {
        }

        final var sources = new ArrayList<Source>();
        final Map<String, JsonObject> parents = new HashMap<>();
        final Set<String> legacyParents = new HashSet<>();
        // Resolve forward references against the same pack precedence as the final model maps.
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (String modelPath : pack.content().getFilesDeep("models/", ".json")) {
                try {
                    final JsonObject document = pack.content().getJson(modelPath);
                    if (document.has("minecraft:geometry")) {
                        for (final var entry : document.getAsJsonArray("minecraft:geometry")) {
                            final var description = entry.getAsJsonObject().getAsJsonObject("description");
                            if (description == null || !description.has("identifier")) {
                                continue;
                            }
                            final String name = description.get("identifier").getAsString();
                            if (!legacyParents.contains(name)) {
                                parents.put(name, document);
                            }
                        }
                    } else {
                        for (final String key : document.keySet()) {
                            if (!key.startsWith("geometry.")) {
                                continue;
                            }
                            final int separator = key.indexOf(":geometry.");
                            final String name = separator < 0 ? key : key.substring(0, separator);
                            legacyParents.add(name);
                            parents.put(name, document);
                        }
                    }
                    sources.add(new Source(pack, modelPath, document));
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to index model definition " + modelPath + " in pack " + pack.key(), e);
                }
            }
        }
        final Set<String> legacyIdentifiers = new HashSet<>();
        for (final Source source : sources) {
            try {
                final var models = BedrockGeometryParser.parse(source.document(), parents::get);
                final boolean modern = source.document().has("minecraft:geometry");
                for (BedrockGeometryModel bedrockGeometry : models) {
                    // Windows 1.26.60.5 keeps a legacy (1.8.0) definition when a higher pack defines the same
                    // identifier in the "minecraft:geometry" format, while a legacy override still replaces it.
                    // The vanilla_1.21.90 villager_v2 copy omits the brim's bind_pose_rotation; native villagers
                    // keep the base pack's flat brim.
                    if (modern && legacyIdentifiers.contains(bedrockGeometry.identifier())) {
                        continue;
                    }
                    if (!modern) {
                        legacyIdentifiers.add(bedrockGeometry.identifier());
                    }
                    if (source.path().startsWith("models/entity/")) {
                        this.entityModels.put(bedrockGeometry.identifier(), bedrockGeometry);
                    }
                    // Blocks resolve geometry by identifier, including models stored with entities.
                    this.blockModels.put(bedrockGeometry.identifier(), bedrockGeometry);
                }
            } catch (final Throwable e) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse model definition " + source.path() + " in pack " + source.pack().key(), e);
            }
        }
    }

    public BedrockGeometryModel getEntityModel(final String name) {
        return this.entityModels.get(name);
    }

    public Map<String, BedrockGeometryModel> entityModels() {
        return Collections.unmodifiableMap(this.entityModels);
    }

    public boolean hasOnlyEntityTextureMeshes(final String identifier) {
        final BedrockGeometryModel model = this.entityModels.get(identifier);
        if (model == null) {
            return false;
        }
        // A converted cutout also has Java elements. Only authored geometry should replace bow draw states.
        boolean hasSprite = false;
        for (final var bone : model.bones()) {
            if (bone.getGeometry().neverRender()) {
                continue;
            }
            if (!bone.getCubes().isEmpty() || bone.getGeometry().toJson().has("poly_mesh")) {
                return false;
            }
            hasSprite |= !bone.getGeometry().textureMeshes().isEmpty();
        }
        return hasSprite;
    }

    public Map<String, BedrockGeometryModel> blockModels() {
        return Collections.unmodifiableMap(this.blockModels);
    }

}
