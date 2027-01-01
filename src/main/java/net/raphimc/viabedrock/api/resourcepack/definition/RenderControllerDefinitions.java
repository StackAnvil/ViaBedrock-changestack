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

import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import net.pistonmaster.cubeconverter.resource.ActorMaterials;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Map;

// https://wiki.bedrock.dev/entities/render-controllers
public class RenderControllerDefinitions {

    private final Map<String, BedrockRenderController> renderControllers;

    private final ActorMaterials materials;

    public RenderControllerDefinitions(final ResourcePackStorage resourcePackStorage) {
        this.renderControllers = resourcePackStorage.resources().renderControllers();
        this.materials = resourcePackStorage.resources().materials();
    }

    public boolean isAdditiveMaterial(final String name) {
        return this.materials.isAdditive(name);
    }

    public BedrockRenderController get(final String name) {
        return this.renderControllers.get(name);
    }

    public Map<String, BedrockRenderController> renderControllers() {
        return this.renderControllers;
    }

}
