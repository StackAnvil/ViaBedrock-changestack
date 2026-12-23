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
import net.pistonmaster.cubeconverter.codec.JsonInput;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.parser.bedrock.geometry.BedrockGeometryParser;
import net.pistonmaster.cubeconverter.resource.ResourceDocument;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

public class ModelDefinitions {

    private final Map<String, BedrockGeometryModel> entityModels = new HashMap<>();
    private final Map<String, BedrockGeometryModel> blockModels = new HashMap<>();

    public ModelDefinitions(final ResourcePackStorage resourcePackStorage) {
        record Source(ResourcePack pack, String path, JsonObject document) {
        }

        // A legacy child can precede its parent or inherit from a file outside models/entity.
        final Map<String, JsonObject> parents = new HashMap<>();
        final var sources = new ArrayList<Source>();
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (String modelPath : pack.content().getFilesDeep("models/", ".json")) {
                try {
                    final JsonObject document = BedrockGeometryParser.document(pack.content().getString(modelPath));
                    ResourceDocument.geometries(JsonInput.root(document), (section, name, model) -> {
                        // Legacy definitions keep their bind poses even if a newer pack ships a modern copy.
                        final JsonObject previous = parents.get(name);
                        if (previous == null || previous.has("minecraft:geometry") || !model.has("minecraft:geometry")) {
                            parents.put(name, model);
                        }
                        sources.add(new Source(pack, modelPath, model));
                    });
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to index model definition " + modelPath + " in pack " + pack.key(), e);
                }
            }
        }

        for (final Source source : sources) {
            try {
                for (BedrockGeometryModel model : BedrockGeometryParser.parse(source.document(), parents::get)) {
                    if (source.document().has("minecraft:geometry") && !parents.get(model.identifier()).has("minecraft:geometry")) {
                        continue;
                    }
                    if (source.path().startsWith("models/entity/")) {
                        this.entityModels.put(model.identifier(), model);
                    }
                    this.blockModels.put(model.identifier(), model);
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
            if (!bone.getCubes().isEmpty() || bone.getGeometry().hasPolygonMesh()) {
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
