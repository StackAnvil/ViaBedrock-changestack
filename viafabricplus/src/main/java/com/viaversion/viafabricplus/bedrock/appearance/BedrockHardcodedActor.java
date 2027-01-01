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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityData;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.parser.bedrock.geometry.BedrockGeometryParser;

/**
 * Target 1.26.60.5 actors whose renderers draw from code. Their client entity definitions declare only textures and
 * geometry, without render controllers, so the native renderer supplies the surface that those renderers select.
 */
public enum BedrockHardcodedActor {

    /**
     * TridentRenderer (REA: constructor 0x146e9cc70, render 0x146e9d2b0) draws the "default" geometry with the
     * "trident" material, or "trident_glint" for an enchanted trident. The constructor binds the item glint texture
     * (static location 0x1529ca570, set in 0x14586d4d0) as the glint layer.
     */
    THROWN_TRIDENT,
    /**
     * BoatRenderer (REA: constructor 0x14596cdb0, render 0x145971ce0) and the chest boat renderer (constructor
     * 0x145972e00) draw with the "boat" material. Variant 7 selects the raft model, and each variant selects its
     * texture key.
     */
    BOAT,
    CHEST_BOAT;

    /** Texture keys by actor variant, in the order the boat renderer constructors look them up. */
    private static final List<String> BOAT_TEXTURES = List.of("oak", "spruce", "birch", "jungle", "acacia", "darkoak",
            "mangrove", "bamboo", "cherry", "paleoak", "poplar");
    private static final int RAFT_VARIANT = 7;
    private static final String ITEM_GLINT = "textures/misc/enchanted_item_glint";
    private static final String CONTROLLER = "stackanvil:hardcoded_renderer";
    private static Map<String, BedrockGeometryModel> builtinGeometries;

    /** The hardcoded renderer for an actor identifier, or null when render controllers draw the actor. */
    public static BedrockHardcodedActor of(final String identifier) {
        return switch (identifier) {
            case "minecraft:thrown_trident" -> THROWN_TRIDENT;
            case "minecraft:boat" -> BOAT;
            case "minecraft:chest_boat" -> CHEST_BOAT;
            default -> null;
        };
    }

    /**
     * The loyalty rope a returning trident draws to its owner: the definition's "loyalty_rope" texture under the
     * "entity_loyalty_rope" material, with the item glint layer. Null for other actors or a definition without it.
     */
    public BedrockPlayerControllers.Surface ropeSurface(final BedrockEntityData definition) {
        if (this != THROWN_TRIDENT) {
            return null;
        }
        final String texture = definition.resources().textures().get("loyalty_rope");
        if (texture == null) {
            return null;
        }
        return new BedrockPlayerControllers.Surface(CONTROLLER, "", List.of(texture, ITEM_GLINT),
                Map.of("*", "entity_loyalty_rope"), BedrockPlayerControllers.Uv.IDENTITY, List.of(), false, 1F, null);
    }

    /** Textures this renderer binds besides the definition's own. */
    List<String> textures() {
        return this == THROWN_TRIDENT ? List.of(ITEM_GLINT) : List.of();
    }

    /** The surface this renderer draws, or null when the definition lacks its geometry or texture. */
    public BedrockPlayerControllers.Surface surface(final BedrockEntityData definition, final int variant,
                                                    final boolean enchanted) {
        final String geometry = definition.resources().geometries().get("default");
        if (geometry == null) {
            return null;
        }
        final String material;
        final String texture;
        if (this == THROWN_TRIDENT) {
            material = enchanted ? "trident_glint" : "trident";
            texture = definition.resources().textures().get("default");
        } else {
            material = "boat";
            final String key = variant >= 0 && variant < BOAT_TEXTURES.size() ? BOAT_TEXTURES.get(variant) : "default";
            texture = definition.resources().textures().getOrDefault(key, definition.resources().textures().get("default"));
        }
        if (texture == null) {
            return null;
        }
        final List<String> textures = material.equals("trident_glint") ? List.of(texture, ITEM_GLINT) : List.of(texture);
        return new BedrockPlayerControllers.Surface(CONTROLLER, this.geometry(geometry, variant), textures,
                Map.of("*", material), BedrockPlayerControllers.Uv.IDENTITY, List.of(), false, 1F, null);
    }

    /** The bamboo boats use the raft model instead of the hull. */
    private String geometry(final String geometry, final int variant) {
        return this != THROWN_TRIDENT && variant == RAFT_VARIANT ? geometry + ".raft" : geometry;
    }

    /**
     * The models the boat renderers build in code when no pack defines their geometry: the hull, paddles and chest
     * from the boat model constructors (REA: 0x1458a6cf0, chest 0x1458a8f00) and the raft from 0x146b81a40 and
     * 0x1458aaf60, with the paddles from 0x1458a8530. The parts are written as Bedrock geometry with Java part
     * coordinates mapped to (x, 24 - y, z), which the geometry converter maps back to the native parts.
     */
    public static BedrockGeometryModel builtinGeometry(final String identifier) {
        return builtinGeometries().get(identifier);
    }

    private static synchronized Map<String, BedrockGeometryModel> builtinGeometries() {
        if (builtinGeometries == null) {
            try (InputStream stream = BedrockHardcodedActor.class.getResourceAsStream(
                    "/assets/viafabricplus-bedrock/actors/boats.geo.json")) {
                if (stream == null) {
                    throw new IOException("Missing hardcoded actor geometry");
                }
                final Map<String, BedrockGeometryModel> geometries = new HashMap<>();
                for (final var model : BedrockGeometryParser.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8))) {
                    geometries.put(model.identifier(), model);
                }
                builtinGeometries = Map.copyOf(geometries);
            } catch (final IOException invalid) {
                throw new UncheckedIOException(invalid);
            }
        }
        return builtinGeometries;
    }

}
