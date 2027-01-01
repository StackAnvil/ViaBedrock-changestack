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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.cubeconverter.resource.ActorDefinitions;
import net.pistonmaster.cubeconverter.resource.BedrockNames;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorFrame;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorMaterialDefinitions;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.parser.bedrock.controller.BedrockControllerParser;
import net.pistonmaster.cubeconverter.parser.bedrock.data.impl.BedrockEntityParser;

/** An independent GUI actor perspective over the licensed library and accepted pack overrides. */
public final class BedrockGuiActorAppearance {

    private final BedrockResourceLibrary library;
    private final BedrockActorAnimation.Playback playback;
    private final BedrockPlayerControllers controllers;
    private final BedrockActorMaterialDefinitions materials;
    private final Map<String, BedrockGeometryModel> models = new HashMap<>();
    private final Map<String, BufferedImage> images = new HashMap<>();

    private BedrockGuiActorAppearance(final BedrockResourceLibrary library, final String identifier) throws IOException {
        this.library = library;
        this.materials = library.materials();
        final var entity = library.entity(identifier);
        if (entity == null) {
            throw new IOException("Missing native GUI actor " + identifier);
        }
        final var description = entity.getAsJsonObject("description");
        this.playback = BedrockActorAnimation.read(description, Map.of(), library).playback();
        final var definitions = new JsonObject();
        library.definitions(ActorDefinitions.RENDER_CONTROLLERS).forEach((name, value) -> definitions.add(name, value.value()));
        final var controllers = new HashMap<String, BedrockRenderController>();
        BedrockControllerParser.DEFINITIONS.decode(GsonTrees.toViaVersion(definitions))
                .forEach(value -> controllers.put(value.identifier(), value));
        final var wrapper = new JsonObject();
        wrapper.add("minecraft:client_entity", entity);
        this.controllers = new BedrockPlayerControllers(BedrockEntityParser.parse(
                GsonTrees.toViaVersion(wrapper).getAsJsonObject()), BedrockNames.index(controllers));
    }

    public static Object resources() throws IOException {
        return BedrockServerResources.library();
    }

    public static BedrockGuiActorAppearance load(final Object resources, final String identifier) throws IOException {
        return new BedrockGuiActorAppearance((BedrockResourceLibrary) resources, identifier);
    }

    public Frame sample(final float seconds, final NativeActorMessage.Snapshot actor, final int variant, final int markVariant,
                        final float pitch, final float yaw) throws IOException {
        final var input = new BedrockActorFrame(seconds, yaw, 0, 0, -1).input(actor);
        final var queries = new HashMap<>(input.queries());
        queries.put("variant", variant);
        queries.put("mark_variant", markVariant);
        queries.put("is_in_ui", true);
        queries.put("is_alive", true);
        queries.put("target_x_rotation", pitch);
        queries.put("target_y_rotation", yaw);
        queries.put("modified_move_speed", 0F);
        queries.put("modified_distance_moved", 0F);
        final var gui = BedrockGuiActorContext.current();
        if (gui == null) {
            throw new IllegalStateException("GUI actor sample has no retained perspective");
        }
        final var pose = this.playback.sample(seconds, new BedrockActorAnimation.Frame(queries, Map.of()), true, gui::sound, gui::particle);
        gui.requireSupportedEffects();
        return new Frame(this.playback.renderControllers(this.controllers), pose, this.playback.visibility(), this.playback.scale());
    }

    public BedrockGeometryModel model(final String identifier) throws IOException {
        final var cached = this.models.get(identifier);
        if (cached != null) {
            return cached;
        }
        final var definition = this.library.model(identifier);
        if (definition == null) {
            throw new IOException("Missing native GUI actor geometry " + identifier);
        }
        final var document = GsonTrees.toViaVersion(definition).getAsJsonObject();
        final var model = BedrockGeometryModel.fromJson(document).stream().filter(value -> value.identifier().equals(identifier)).findFirst()
            .orElseThrow(() -> new IOException("Invalid native GUI actor geometry " + identifier));
        this.models.put(identifier, model);
        return model;
    }

    public BedrockActorMaterialDefinitions materials() {
        return this.materials;
    }

    public Object resourceGeneration() {
        return this.library;
    }

    public BufferedImage image(final String path) throws IOException {
        final var cached = this.images.get(path);
        if (cached != null) {
            return cached;
        }
        final var image = this.library.image(path);
        this.images.put(path, image);
        return image;
    }

    public record Frame(BedrockPlayerControllers.Selection draws, Map<String, BedrockBoneAnimation.Transform> pose,
                        BedrockActorAnimation.Visibility visibility, BedrockBoneAnimation.Vector scale) {
    }

}
