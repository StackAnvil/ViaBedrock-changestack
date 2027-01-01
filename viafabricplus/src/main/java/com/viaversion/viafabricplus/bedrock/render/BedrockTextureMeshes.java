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

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.util.Map;
import net.pistonmaster.cubeconverter.model.element.BoneGeometry;
import net.pistonmaster.cubeconverter.model.element.TextureMeshExtruder;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.parser.bedrock.geometry.BedrockGeometryParser;

/** Target-native item sprites extrude in the X/Z plane before their authored transform. */
final class BedrockTextureMeshes {

    private static final int MAX_DIMENSION = 256;
    private static final int MAX_VOXELS = 8192;

    private BedrockTextureMeshes() {
    }

    static BedrockGeometryModel materialize(final JsonObject source, final BufferedImage texture,
                                            final String selectedTexture, final Map<String, String> textures) {
        if (texture == null || texture.getWidth() < 1 || texture.getHeight() < 1
                || texture.getWidth() > MAX_DIMENSION || texture.getHeight() > MAX_DIMENSION) {
            throw new IllegalArgumentException("Unsupported native texture mesh dimensions");
        }
        final JsonObject geometry = source.deepCopy();
        final var description = geometry.getAsJsonObject("description");
        final float width = description.get("texture_width").getAsFloat();
        final float height = description.get("texture_height").getAsFloat();
        if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Invalid native texture mesh geometry dimensions");
        }
        int count = 0;
        for (final var value : geometry.getAsJsonArray("bones")) {
            final var bone = value.getAsJsonObject();
            final var meshes = bone.getAsJsonArray("texture_meshes");
            if (meshes == null) {
                continue;
            }
            final var cubes = bone.has("cubes") ? bone.getAsJsonArray("cubes") : new JsonArray();
            for (final var element : meshes) {
                if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                    continue;
                }
                final var mesh = element.getAsJsonObject();
                for (final String key : new String[]{"position", "local_pivot", "scale", "rotation"}) {
                    if (mesh.get(key) instanceof JsonArray values && values.size() != 3) {
                        throw new IllegalArgumentException("Invalid native texture mesh vector");
                    }
                }
            }
            final var fields = new BoneGeometry();
            fields.read(bone);
            for (final var mesh : fields.textureMeshes(true)) {
                if (!selectedTexture.equals(textures.get(mesh.texture()))) {
                    throw new IllegalArgumentException("Texture mesh requires a separate material texture");
                }
                final var scale = mesh.scale();
                if (scale.getX() <= 0 || scale.getY() <= 0 || scale.getZ() <= 0) {
                    throw new IllegalArgumentException("Unsupported texture mesh scale");
                }
                final var voxels = TextureMeshExtruder.extrude(mesh, width, height, texture.getWidth(),
                        texture.getHeight(), (x, z) -> texture.getRGB(x, z) >>> 24, MAX_VOXELS - count);
                count += voxels.size();
                for (final var voxel : voxels) {
                    final var cube = new JsonObject();
                    cube.add("origin", array(voxel.origin().toArray()));
                    cube.add("size", array(voxel.size().toArray()));
                    cube.add("pivot", array(mesh.position().toArray()));
                    cube.add("rotation", array(mesh.rotation().toArray()));
                    final var uv = new JsonObject();
                    for (final String face : new String[]{"up", "down", "north", "south", "east", "west"}) {
                        final var mapping = new JsonObject();
                        mapping.add("uv", array(voxel.u(), voxel.v()));
                        mapping.add("uv_size", array(0, 0));
                        uv.add(face, mapping);
                    }
                    cube.add("uv", uv);
                    cubes.add(cube);
                }
            }
            bone.remove("texture_meshes");
            bone.add("cubes", cubes);
        }
        final var document = new JsonObject();
        document.addProperty("format_version", "1.16.0");
        final var geometries = new JsonArray();
        geometries.add(geometry);
        document.add("minecraft:geometry", geometries);
        return BedrockGeometryParser.parse(document).getFirst();
    }

    private static JsonArray array(final float... values) {
        final var result = new JsonArray();
        for (final float value : values) {
            result.add(value);
        }
        return result;
    }

}
