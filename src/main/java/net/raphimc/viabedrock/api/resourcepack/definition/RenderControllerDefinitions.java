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
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import net.pistonmaster.cubeconverter.parser.bedrock.controller.BedrockControllerParser;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

// https://wiki.bedrock.dev/entities/render-controllers
public class RenderControllerDefinitions {

    private final Map<String, BedrockRenderController> renderControllers = new HashMap<>();

    private final Set<String> additiveMaterials = new HashSet<>();

    public RenderControllerDefinitions(final ResourcePackStorage resourcePackStorage) {
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (String path : pack.content().getFilesDeep("materials/", ".material")) {
                try {
                    if (pack.content().getJson(path).get("materials") instanceof JsonObject materials) {
                        materials.asMap().forEach((key, value) -> {
                            if (value instanceof JsonObject fields) {
                                final String name = key.split(":", 2)[0];
                                if (isAdditive(fields)) {
                                    this.additiveMaterials.add(name);
                                } else {
                                    this.additiveMaterials.remove(name);
                                }
                            }
                        });
                    }
                } catch (final RuntimeException e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse materials " + path + " in pack " + pack.key(), e);
                }
            }
            for (String controllerPath : pack.content().getFilesDeep("render_controllers/", ".json")) {
                try {
                    for (BedrockRenderController bedrockRenderController : BedrockControllerParser.DECODER.decode(pack.content().getJson(controllerPath), controllerPath)) {
                        this.renderControllers.put(bedrockRenderController.identifier(), bedrockRenderController);
                    }
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse render controller " + controllerPath + " in pack " + pack.key(), e);
                }
            }
        }
    }

    private static boolean isAdditive(final JsonObject fields) {
        final JsonPrimitive one = new JsonPrimitive("One");
        final JsonPrimitive blending = new JsonPrimitive("Blending");
        return one.equals(fields.get("blendSrc")) && one.equals(fields.get("blendDst"))
                && (fields.get("states") instanceof JsonArray states && states.contains(blending)
                || fields.get("+states") instanceof JsonArray added && added.contains(blending))
                && !(fields.get("-states") instanceof JsonArray removed && removed.contains(blending));
    }

    public boolean isAdditiveMaterial(final String name) {
        return this.additiveMaterials.contains(name);
    }

    public BedrockRenderController get(final String name) {
        return this.renderControllers.get(name);
    }

    public Map<String, BedrockRenderController> renderControllers() {
        return Collections.unmodifiableMap(this.renderControllers);
    }

}
