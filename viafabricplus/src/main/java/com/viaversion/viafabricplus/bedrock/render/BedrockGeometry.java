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

import net.pistonmaster.cubeconverter.resource.BoneMaterials;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import net.pistonmaster.cubeconverter.model.element.BoneGeometry;
import net.pistonmaster.cubeconverter.model.element.Cube;
import net.pistonmaster.cubeconverter.model.element.Bone;
import net.pistonmaster.cubeconverter.model.element.PolygonMesh;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.util.element.UVMap;
import net.pistonmaster.cubeconverter.util.element.UVMap.UVType;
import org.joml.Vector3f;

/** Builds client models from the geometry that ViaBedrock has already parsed. */
public final class BedrockGeometry {

    private static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180D);
    private static final int MAX_MESH_FACES = 16_384;
    private static final List<Direction> CUBE_FACES = List.of(
        Direction.DOWN, Direction.UP, Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH
    );
    private static final List<String> PLAYER_PARTS = List.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg");
    private static final Map<String, String> PLAYER_OVERLAYS = Map.of(
        "hat", "head", "jacket", "body", "right_sleeve", "right_arm", "left_sleeve", "left_arm",
        "right_pants", "right_leg", "left_pants", "left_leg"
    );

    private BedrockGeometry() {
    }

    public static Model<EntityRenderState> entityModel(final BedrockGeometryModel geometry) {
        return entityModel(geometry, geometry.bones().stream().map(parent -> parent.getName()).collect(Collectors.toSet()));
    }

    public static Model<EntityRenderState> entityModel(final BedrockGeometryModel geometry, final Set<String> bones) {
        final Map<String, ModelPart> parts = new HashMap<>();
        final ModelPart root = root(geometry, false, Map.of(), parts, null, bones::contains);
        final BedrockAnimatedModel animated = new BedrockAnimatedModel(root, parts, geometry, false);
        // Each bone's authored cubes and mesh, collected once instead of looked up by name on every frame.
        final Map<String, List<ModelPart>> surfaces = new HashMap<>();
        parts.forEach((name, part) -> {
            final List<ModelPart> owned = new ArrayList<>();
            for (int cube = 0; part.hasChild("cube_" + cube); cube++) {
                owned.add(part.getChild("cube_" + cube));
            }
            if (part.hasChild("mesh")) {
                owned.add(part.getChild("mesh"));
            }
            surfaces.put(name, List.copyOf(owned));
        });
        return new Model<>(root, RenderTypes::entityTranslucent) {
            private BedrockActorAnimation.Visibility applied;

            @Override
            public void setupAnim(final EntityRenderState state) {
                animated.pose(state instanceof BedrockAnimatedEntityState bedrockState ? bedrockState.pose() : Map.of());
                final BedrockActorAnimation.Visibility visibility = state instanceof BedrockAnimatedEntityState bedrockState
                        ? bedrockState.visibility() : BedrockActorAnimation.Visibility.UNSPECIFIED;
                // One model serves every actor of its type, so this skips only a repeat of the last applied visibility.
                if (visibility.equals(this.applied)) {
                    return;
                }
                this.applied = visibility;
                surfaces.forEach((name, owned) -> {
                    final boolean visible = visibility.visible(name);
                    for (final ModelPart surface : owned) {
                        surface.visible = visible;
                    }
                });
            }
        };
    }

    public static PlayerModel playerModel(final BedrockGeometryModel geometry, final boolean slim) {
        return playerModel(geometry, slim, Map.of());
    }

    public static PlayerModel playerModel(final BedrockGeometryModel geometry, final boolean slim,
                                          final Map<String, JsonObject> meshes) {
        return playerModel(geometry, slim, meshes, _ -> true);
    }

    public static PlayerModel playerModel(final BedrockGeometryModel geometry, final boolean slim,
                                          final Map<String, JsonObject> meshes, final Set<String> bones) {
        return playerModel(geometry, slim, meshes, bones::contains);
    }

    private static PlayerModel playerModel(final BedrockGeometryModel geometry, final boolean slim,
                                           final Map<String, JsonObject> meshes, final Predicate<String> selected) {
        final Map<String, ModelPart> roots = new HashMap<>();
        final ModelPart root = root(geometry, true, meshes, null, roots, selected);
        return new BedrockPlayerModel(root, slim, roots, animatedModel(geometry, meshes, selected, true));
    }

    public static BedrockAnimatedModel animatedModel(final BedrockGeometryModel geometry,
                                                     final Map<String, JsonObject> meshes) {
        return animatedModel(geometry, meshes, _ -> true, true);
    }

    public static BedrockAnimatedModel animatedModel(final BedrockGeometryModel geometry,
                                                     final Map<String, JsonObject> meshes, final Set<String> bones) {
        return animatedModel(geometry, meshes, bones::contains, true);
    }

    static BedrockAnimatedModel actorModel(final BedrockGeometryModel geometry) {
        return animatedModel(geometry, Map.of(), _ -> true, false);
    }

    static BedrockAnimatedModel actorModel(final BedrockGeometryModel geometry, final Set<String> bones) {
        return animatedModel(geometry, Map.of(), bones::contains, false);
    }

    private static BedrockAnimatedModel animatedModel(final BedrockGeometryModel geometry,
                                                      final Map<String, JsonObject> meshes,
                                                      final Predicate<String> selected, final boolean humanoid) {
        final Map<String, ModelPart> parts = new HashMap<>();
        return new BedrockAnimatedModel(root(geometry, false, meshes, parts, null, selected), parts, geometry, humanoid);
    }

    /** Only surfaces need materials; empty ancestors remain in every model for transforms and bindings. */
    public static Map<String, Set<String>> partitionMaterials(final BedrockGeometryModel geometry,
            final Map<String, JsonObject> meshes, final Map<String, String> materials) {
        return BoneMaterials.partition(geometry.bones().stream()
                .filter(parent -> !parent.getGeometry().neverRender())
                .filter(parent -> !parent.getCubes().isEmpty() || meshes.containsKey(parent.getName()))
                .map(parent -> parent.getName()).toList(), materials);
    }

    private static ModelPart root(final BedrockGeometryModel geometry, final boolean player,
                                  final Predicate<String> selectedBones) {
        return root(geometry, player, Map.of(), null, null, selectedBones);
    }

    private static ModelPart root(final BedrockGeometryModel geometry, final boolean player,
                                  final Map<String, JsonObject> meshes, final Map<String, ModelPart> parts,
                                  final Map<String, ModelPart> rootChildren, final Predicate<String> selectedBones) {
        final Map<String, RenderedBone> bones = new HashMap<>();
        final float textureWidth = geometry.textureSize().getX();
        final float textureHeight = geometry.textureSize().getY();

        for (Bone parent : geometry.bones()) {
            final Map<String, ModelPart> children = new HashMap<>();
            final ModelPart part = new ModelPart(List.of(), children);
            part.setRotation(parent.getRotation().getX() * DEGREES_TO_RADIANS, parent.getRotation().getY() * DEGREES_TO_RADIANS, parent.getRotation().getZ() * DEGREES_TO_RADIANS);
            final boolean drawable = !parent.getGeometry().neverRender() && selectedBones.test(parent.getName());
            int cubeNumber = 0;
            for (Cube cube : drawable ? parent.getCubes().values() : List.<Cube>of()) {
                children.put("cube_" + cubeNumber++, cubePart(cube, parent, textureWidth, textureHeight));
            }
            final JsonObject mesh = meshes.get(parent.getName());
            if (mesh != null && drawable) {
                children.put("mesh", meshPart(mesh, parent, textureWidth, textureHeight));
            }
            bones.put(parent.getName(), new RenderedBone(parent, part, children));
            if (parts != null) {
                parts.put(parent.getName(), part);
            }
        }

        final Map<String, ModelPart> roots = rootChildren == null ? new HashMap<>() : rootChildren;
        final Map<String, Map<String, ModelPart>> playerChildren = new HashMap<>();
        for (RenderedBone bone : bones.values()) {
            final String name = player ? playerPartName(bone.definition.getName()) : bone.definition.getName();
            final RenderedBone parent = bones.get(bone.definition.getParent());
            final boolean directPlayerPart = player && (PLAYER_PARTS.contains(name) || PLAYER_OVERLAYS.containsKey(name));
            // Bedrock pivots are absolute; ModelPart pivots are relative to their parent.
            final float parentX = directPlayerPart || parent == null ? 0 : parent.definition.getPivot().getX();
            final float parentY = directPlayerPart || parent == null ? 24 : parent.definition.getPivot().getY();
            final float parentZ = directPlayerPart || parent == null ? 0 : parent.definition.getPivot().getZ();
            bone.part.setPos(bone.definition.getPivot().getX() - parentX, parentY - bone.definition.getPivot().getY(), bone.definition.getPivot().getZ() - parentZ);
            bone.part.setInitialPose(bone.part.storePose());
            if (player && PLAYER_OVERLAYS.containsKey(name)) {
                continue;
            }
            if (directPlayerPart || parent == null) {
                roots.put(name, bone.part);
                if (player && PLAYER_PARTS.contains(name)) {
                    playerChildren.put(name, bone.children);
                }
            } else {
                parent.children.put(name, bone.part);
            }
        }
        if (player) {
            for (String name : PLAYER_PARTS) {
                if (!roots.containsKey(name)) {
                    final Map<String, ModelPart> children = new HashMap<>();
                    roots.put(name, new ModelPart(List.of(), children));
                    playerChildren.put(name, children);
                }
            }
            for (Map.Entry<String, String> overlay : PLAYER_OVERLAYS.entrySet()) {
                final RenderedBone bone = bones.values().stream()
                    .filter(value -> playerPartName(value.definition.getName()).equals(overlay.getKey()))
                    .findFirst().orElse(null);
                final ModelPart overlayPart = bone == null ? new ModelPart(List.of(), Map.of()) : bone.part;
                if (bone != null) {
                    final RenderedBone body = bones.values().stream()
                        .filter(value -> playerPartName(value.definition.getName()).equals(overlay.getValue()))
                        .findFirst().orElse(null);
                    final float parentX = body == null ? 0 : body.definition.getPivot().getX();
                    final float parentY = body == null ? 24 : body.definition.getPivot().getY();
                    final float parentZ = body == null ? 0 : body.definition.getPivot().getZ();
                    overlayPart.setPos(bone.definition.getPivot().getX() - parentX, parentY - bone.definition.getPivot().getY(), bone.definition.getPivot().getZ() - parentZ);
                    overlayPart.setInitialPose(overlayPart.storePose());
                }
                playerChildren.get(overlay.getValue()).put(overlay.getKey(), overlayPart);
            }
        }
        return new ModelPart(List.of(), roots);
    }

    static ModelPart meshPart(final JsonObject mesh, final Bone bone, final float textureWidth, final float textureHeight) {
        final var faces = PolygonMesh.read(mesh, textureWidth, textureHeight, 65536, MAX_MESH_FACES).polygons();
        final List<ModelPart.Cube> cubes = new ArrayList<>(faces.size());
        for (final var face : faces) {
            final ModelPart.Cube cube = meshFace(face, bone);
            if (cube != null) {
                cubes.add(cube);
            }
        }
        return new ModelPart(cubes, Map.of());
    }

    private static ModelPart.Cube meshFace(final List<BoneGeometry.Vertex> face, final Bone bone) {
        final ModelPart.Vertex[] vertices = new ModelPart.Vertex[4];
        final Vector3f normal = new Vector3f();
        for (int i = 0; i < face.size(); i++) {
            final var vertex = face.get(i);
            final var position = vertex.position();
            final var direction = vertex.normal();
            vertices[i] = new ModelPart.Vertex(
                position.getX() - bone.getPivot().getX(),
                bone.getPivot().getY() - position.getY(),
                position.getZ() - bone.getPivot().getZ(),
                vertex.u(), 1F - vertex.v()
            );
            normal.add(direction.getX(), -direction.getY(), direction.getZ());
        }
        if (face.size() == 3) {
            vertices[3] = vertices[2];
        }
        if (normal.lengthSquared() == 0F) {
            // Mesh converters emit zero normals for collapsed faces. Bedrock draws such a face
            // as nothing, so skip it; otherwise light the face by its own winding.
            final ModelPart.Vertex a = vertices[0];
            final ModelPart.Vertex b = vertices[1];
            final ModelPart.Vertex c = vertices[2];
            new Vector3f(b.worldX() - a.worldX(), a.worldY() - b.worldY(), b.worldZ() - a.worldZ())
                .cross(c.worldX() - a.worldX(), a.worldY() - c.worldY(), c.worldZ() - a.worldZ(), normal);
            if (normal.lengthSquared() == 0F) {
                return null;
            }
        }
        normal.normalize();
        final ModelPart.Cube cube = new BedrockModelCube(0, 0, 0, 0, 0, 0, 0, false, 1, 1, Set.of(Direction.NORTH));
        cube.polygons[0] = new ModelPart.Polygon(vertices, normal);
        return cube;
    }

    private static ModelPart cubePart(final Cube cube, final Bone bone, final float textureWidth, final float textureHeight) {
        final float pivotX = cube.getPivot().getX();
        final float pivotY = cube.getPivot().getY();
        final float pivotZ = cube.getPivot().getZ();
        // Keep vertices relative to the cube pivot so its rotation uses the Bedrock pivot.
        final float x = cube.getPosition().getX() - pivotX;
        final float y = pivotY - cube.getPosition().getY() - cube.getSize().getY();
        final float z = cube.getPosition().getZ() - pivotZ;
        final float sizeX = cube.getSize().getX();
        final float sizeY = cube.getSize().getY();
        final float sizeZ = cube.getSize().getZ();
        final UVMap uv = cube.getUvMap();
        final Set<Direction> faces = EnumSet.noneOf(Direction.class);
        for (Direction direction : Direction.values()) {
            if (uv.getUvMap().containsKey(sourceFace(direction))) {
                faces.add(direction);
            }
        }
        final ModelPart.Cube partCube = new BedrockModelCube(x, y, z, sizeX, sizeY, sizeZ, cube.getInflate(), cube.isMirror(), textureWidth, textureHeight, faces);
        setFaceUvs(partCube, uv, faces, textureWidth, textureHeight, cube.isMirror());
        final ModelPart part = new ModelPart(List.of(partCube), Map.of());
        part.setPos(pivotX - bone.getPivot().getX(), bone.getPivot().getY() - pivotY, pivotZ - bone.getPivot().getZ());
        part.setRotation(cube.getRotation().getX() * DEGREES_TO_RADIANS, cube.getRotation().getY() * DEGREES_TO_RADIANS, cube.getRotation().getZ() * DEGREES_TO_RADIANS);
        part.setInitialPose(part.storePose());
        return part;
    }

    private static void setFaceUvs(final ModelPart.Cube cube, final UVMap uv, final Set<Direction> faces, final float width, final float height, final boolean mirror) {
        int index = 0;
        for (Direction direction : CUBE_FACES) {
            if (faces.contains(direction)) {
                final ModelPart.Vertex[] vertices = cube.polygons[index].vertices().clone();
                if (mirror) {
                    for (int i = 0; i < vertices.length / 2; i++) {
                        final ModelPart.Vertex opposite = vertices[vertices.length - 1 - i];
                        vertices[vertices.length - 1 - i] = vertices[i];
                        vertices[i] = opposite;
                    }
                }
                final Float[] face = uv.getUvMap().get(sourceFace(direction));
                final boolean rotate = uv.getUvType() == UVType.BOX && (direction == Direction.DOWN || direction == Direction.UP);
                final ModelPart.Polygon polygon = new ModelPart.Polygon(vertices,
                    rotate ? face[2] : face[0], rotate ? face[3] : face[1],
                    rotate ? face[0] : face[2], rotate ? face[1] : face[3],
                    width, height, mirror, direction);
                final int turns = (int) (uv.getUvRotation().getOrDefault(sourceFace(direction), 0F) / 90);
                if (turns == 0) {
                    cube.polygons[index++] = polygon;
                    continue;
                }
                final ModelPart.Vertex[] corners = polygon.vertices();
                final ModelPart.Vertex[] rotated = corners.clone();
                for (int i = 0; i < corners.length; i++) {
                    final var sample = corners[Math.floorMod(i + (mirror ? -turns : turns), corners.length)];
                    rotated[i] = corners[i].remap(sample.u(), sample.v());
                }
                cube.polygons[index++] = new ModelPart.Polygon(rotated, polygon.normal());
            }
        }
    }

    private static net.pistonmaster.cubeconverter.util.element.Direction sourceFace(final Direction direction) {
        final Direction source = switch (direction) {
            case DOWN -> Direction.UP;
            case UP -> Direction.DOWN;
            case WEST -> Direction.EAST;
            case EAST -> Direction.WEST;
            default -> direction;
        };
        return net.pistonmaster.cubeconverter.util.element.Direction.valueOf(source.name());
    }

    private static String playerPartName(final String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "leftarm" -> "left_arm";
            case "rightarm" -> "right_arm";
            case "leftleg" -> "left_leg";
            case "rightleg" -> "right_leg";
            case "leftsleeve" -> "left_sleeve";
            case "rightsleeve" -> "right_sleeve";
            case "leftpants" -> "left_pants";
            case "rightpants" -> "right_pants";
            default -> name.toLowerCase(Locale.ROOT);
        };
    }

    private record RenderedBone(Bone definition, ModelPart part, Map<String, ModelPart> children) {
    }

}
