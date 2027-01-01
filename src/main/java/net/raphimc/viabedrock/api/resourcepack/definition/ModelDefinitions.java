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

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.resource.PackResources;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Map;

public class ModelDefinitions {

    private final PackResources resources;

    public ModelDefinitions(final ResourcePackStorage resourcePackStorage) {
        this.resources = resourcePackStorage.resources();
    }

    public BedrockGeometryModel getEntityModel(final String name) {
        return this.resources.entityModels().get(name);
    }

    public Map<String, BedrockGeometryModel> entityModels() {
        return this.resources.entityModels();
    }

    public boolean hasOnlyEntityTextureMeshes(final String identifier) {
        final BedrockGeometryModel model = this.resources.entityModels().get(identifier);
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
        return this.resources.models();
    }

}
