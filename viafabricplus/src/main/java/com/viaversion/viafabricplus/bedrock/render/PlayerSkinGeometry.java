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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockClassicModel;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.protocol.model.SkinData;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class PlayerSkinGeometry {

    private static final Logger LOGGER = LogManager.getLogger("ViaFabricPlus Bedrock");
    private static final int MAX_TEXTURE_DIMENSION = 1024;
    private static final int MAX_PERSONA_MODELS = 64;

    private PlayerSkinGeometry() {
    }

    static boolean supportedImage(final BufferedImage image) {
        return image != null && image.getWidth() > 0 && image.getHeight() > 0
            && image.getWidth() <= MAX_TEXTURE_DIMENSION && image.getHeight() <= MAX_TEXTURE_DIMENSION;
    }

    static String geometryName(final SkinData skin) {
        return geometryName(skin.skinResourcePatch(), "default");
    }

    static String geometryName(final String resourcePatch, final String binding) {
        try {
            final var geometry =
                    JsonParser.parseString(resourcePatch)
                            .getAsJsonObject()
                            .getAsJsonObject("geometry");
            final var name = geometry.get(binding);
            return name != null && name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()
                ? name.getAsString() : "";
        } catch (final RuntimeException _) {
            return "";
        }
    }

    static Geometry decodeSkin(final SkinData skin) {
        final String name = geometryName(skin);
        if (skin.persona()) {
            return personaGeometry(name, Map.of(
                1, geometryName(skin.skinResourcePatch(), "animated_face"),
                2, geometryName(skin.skinResourcePatch(), "animated_32x32"),
                3, geometryName(skin.skinResourcePatch(), "animated_128x128")),
                skin.geometryData(), skin.skinData(), skin.animations());
        }
        return classicGeometry(name, skin.geometryData());
    }

    static Geometry classicGeometry(final String name, final String geometryData) {
        if (geometryData == null || geometryData.isBlank()) {
            return null;
        }
        try {
            final var parsed = JsonParser.parseString(geometryData);
            if (parsed.isJsonNull()) {
                return null;
            }
            final JsonObject normalized = normalizedClassicGeometry(name, geometryData);
            final JsonObject data = normalized == null ? parsed.getAsJsonObject() : normalized;
            final List<BedrockGeometryModel> models = BedrockGeometryModel.fromJson(data);
            final BedrockGeometryModel model = models.stream().filter(value -> value.identifier().equals(name)).findFirst()
                .orElseGet(() -> models.isEmpty() ? null : models.getFirst());
            if (model == null) {
                return null;
            }
            final Map<String, JsonObject> meshes = normalized == null ? Map.of() : classicMeshes(normalized);
            final Geometry geometry = new Geometry(model, meshes, List.of(), BedrockModelLocators.model(model, data.has("minecraft:geometry")));
            // Build once so an invalid mesh falls back here instead of failing in the renderer.
            if (!meshes.isEmpty()) {
                BedrockGeometry.playerModel(model, false, meshes);
            }
            return geometry;
        } catch (final RuntimeException e) {
            LOGGER.warn("Failed to parse Bedrock player geometry", e);
            return null;
        }
    }

    /**
     * Classic skins from packs and other players can store their whole surface in legacy
     * poly_mesh buffers. Resolve inheritance and validate the buffers as for a pack import.
     */
    private static JsonObject normalizedClassicGeometry(final String name, final String geometryData) {
        try {
            return JsonParser.parseString(BedrockClassicModel.read(geometryData, name).geometry()).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            // The cube-only fallback drops poly meshes, so say why a 4D skin lost its shape.
            LOGGER.warn("Could not normalize Bedrock player geometry {} ({} characters): {}", name,
                geometryData.length(), e.getCause() == null ? e.getMessage() : e.getMessage() + ": " + e.getCause().getMessage());
            return null;
        }
    }

    private static Map<String, JsonObject> classicMeshes(final JsonObject normalized) {
        final Map<String, JsonObject> meshes = new HashMap<>();
        for (final var bone : normalized.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
            final JsonObject object = bone.getAsJsonObject();
            if (object.has("poly_mesh")) {
                meshes.put(object.get("name").getAsString(), object.getAsJsonObject("poly_mesh"));
            }
        }
        return Map.copyOf(meshes);
    }

    static Geometry personaGeometry(final String name, final String faceName, final String geometryData,
                                    final BufferedImage skinImage, final List<SkinData.AnimationData> animations) {
        return personaGeometry(name, Map.of(1, faceName), geometryData, skinImage, animations);
    }

    static Geometry personaGeometry(final String name, final Map<Integer, String> bindings, final String geometryData,
                                    final BufferedImage skinImage, final List<SkinData.AnimationData> animations) {
        if (name.isBlank() || geometryData == null || geometryData.isBlank() || !supportedImage(skinImage)) {
            return null;
        }
        try {
            final JsonObject data = JsonParser.parseString(geometryData).getAsJsonObject();
            final JsonArray models = data.getAsJsonArray("minecraft:geometry");
            if (models == null || models.isEmpty() || models.size() > MAX_PERSONA_MODELS) {
                return null;
            }
            JsonObject body = null;
            final Map<Integer, JsonObject> animatedModels = new HashMap<>();
            for (final var entry : models) {
                final JsonObject model = entry.getAsJsonObject();
                final String identifier =
                        model.getAsJsonObject("description").get("identifier").getAsString();
                if (name.equals(identifier)) {
                    if (body != null) {
                        return null;
                    }
                    body = model.deepCopy();
                    continue;
                }
                for (int type = 1; type <= 3; type++) {
                    final String binding = bindings.get(type);
                    final String prefix = switch (type) {
                        case 1 -> "geometry.animated_face_";
                        case 2 -> "geometry.animated_32x32_";
                        default -> "geometry.animated_128x128_";
                    };
                    final boolean selected = binding == null || type == 1 && binding.isEmpty()
                        ? identifier.startsWith(prefix) : binding.equals(identifier);
                    if (selected && animatedModels.put(type, model.deepCopy()) != null) {
                        return null;
                    }
                }
            }
            if (body == null) {
                return null;
            }
            final Map<Integer, SkinData.AnimationData> animationByType = new HashMap<>();
            for (final var animation : animations) {
                if (animation.type() >= 1 && animation.type() <= 3
                    && animationByType.put(animation.type(), animation) != null) {
                    return null;
                }
            }
            final Map<String, Boolean> coverage = new HashMap<>();
            final Map<String, JsonObject> bodyMeshes = normalizePersonaModel(body, coverage);
            final List<Surface> surfaces = new ArrayList<>();
            for (int type = 1; type <= 3; type++) {
                final JsonObject model = animatedModels.get(type);
                final var animation = animationByType.get(type);
                if (model == null) {
                    if (type == 1 && animation != null
                            || !bindings.getOrDefault(type, "").isEmpty()) {
                        return null;
                    }
                    continue;
                }
                if (animation == null) {
                    return null;
                }
                BedrockSkinAnimation.normalizeGeometry(model, animation);
                final Map<String, JsonObject> meshes = normalizePersonaModel(model, coverage);
                final BedrockGeometryModel parsed = parsePersonaModel(model);
                new BedrockSkinAnimation(animation, parsed);
                BedrockGeometry.playerModel(parsed, false, meshes);
                surfaces.add(new Surface(parsed, Map.copyOf(meshes), animation));
            }
            for (final String part
                    : List.of("head", "body", "rightarm", "leftarm", "rightleg", "leftleg")) {
                if (!coverage.getOrDefault(part, false)) {
                    return null;
                }
            }
            final BedrockGeometryModel parsedBody = parsePersonaModel(body);
            if (parsedBody.textureSize().getX() != skinImage.getWidth()
                || parsedBody.textureSize().getY() != skinImage.getHeight()) {
                return null;
            }
            BedrockGeometry.playerModel(parsedBody, false, bodyMeshes);
            return new Geometry(parsedBody, Map.copyOf(bodyMeshes), List.copyOf(surfaces), BedrockModelLocators.model(parsedBody, true));
        } catch (final RuntimeException e) {
            LOGGER.warn("Failed to parse Bedrock persona geometry", e);
            return null;
        }
    }

    private static Map<String, JsonObject> normalizePersonaModel(final JsonObject model, final Map<String, Boolean> surfaces) {
        final Map<String, JsonObject> meshes = new HashMap<>();
        final Map<String, JsonObject> bones = new HashMap<>();
        for (final var entry : model.getAsJsonArray("bones")) {
            final JsonObject bone = entry.getAsJsonObject();
            bones.put(bone.get("name").getAsString(), bone);
        }
        for (var entry : model.getAsJsonArray("bones")) {
            final JsonObject bone = entry.getAsJsonObject();
            final String boneName = bone.get("name").getAsString();
            if (!bone.has("pivot")) {
                bone.add("pivot", zeroVector());
            }
            if (!bone.has("rotation")) {
                bone.add("rotation", zeroVector());
            }
            if (bone.has("poly_mesh")) {
                meshes.put(boneName, bone.getAsJsonObject("poly_mesh"));
            }
            if (bone.has("cubes")) {
                for (var cubeEntry : bone.getAsJsonArray("cubes")) {
                    final JsonObject cube = cubeEntry.getAsJsonObject();
                    if (!cube.has("pivot")) {
                        cube.add("pivot", bone.getAsJsonArray("pivot").deepCopy());
                    }
                    if (!cube.has("rotation")) {
                        cube.add("rotation", zeroVector());
                    }
                }
            }
            final boolean hasSurface =
                    bone.has("poly_mesh")
                            || bone.has("cubes") && !bone.getAsJsonArray("cubes").isEmpty();
            JsonObject ancestor = bone;
            for (int depth = 0; ancestor != null && depth <= bones.size(); depth++) {
                final String part =
                        ancestor.get("name")
                                .getAsString()
                                .toLowerCase(Locale.ROOT)
                                .replace("_", "");
                surfaces.merge(part, hasSurface, Boolean::logicalOr);
                ancestor =
                        ancestor.has("parent")
                                ? bones.get(ancestor.get("parent").getAsString())
                                : null;
            }
        }
        return meshes;
    }

    private static BedrockGeometryModel parsePersonaModel(final JsonObject model) {
        final JsonObject normalized = new JsonObject();
        final JsonArray selected = new JsonArray();
        selected.add(model);
        normalized.add("minecraft:geometry", selected);
        return BedrockGeometryModel.fromJson(normalized).getFirst();
    }

    private static JsonArray zeroVector() {
        final JsonArray vector = new JsonArray();
        vector.add(0);
        vector.add(0);
        vector.add(0);
        return vector;
    }

    record Geometry(BedrockGeometryModel model, Map<String, JsonObject> meshes, List<Surface> surfaces,
                    Map<String, BedrockModelLocators.Locator> locators, Map<String, Object> queries) {
        Geometry(final BedrockGeometryModel model, final Map<String, JsonObject> meshes, final List<Surface> surfaces,
                 final Map<String, BedrockModelLocators.Locator> locators) {
            this(model, meshes, surfaces, locators, BedrockGeometryQueries.of(model, BedrockModelLocators.nativeOffsets(locators)));
        }

        Surface face() {
            return this.surfaces.stream().filter(surface -> surface.animation().type() == 1).findFirst().orElse(null);
        }
    }

    record Surface(BedrockGeometryModel model, Map<String, JsonObject> meshes, SkinData.AnimationData animation) {
    }

}
