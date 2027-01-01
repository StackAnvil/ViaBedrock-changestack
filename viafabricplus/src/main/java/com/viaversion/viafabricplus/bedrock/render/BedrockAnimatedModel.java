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

import net.pistonmaster.stackanvil.models.BoneMatrices;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableBindings;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockPlayerControllers;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** A menu model retaining the authored hierarchy, including root and waist pivots. */
public final class BedrockAnimatedModel {

    // Animation channels name the same bones on every frame.
    private static final Map<String, String> NORMALIZED = new ConcurrentHashMap<>();

    private final Model.Simple model;
    private final boolean humanoidNames;
    private final Map<String, ModelPart> parts;
    private final Map<ModelPart, String> names = new HashMap<>();
    private List<ModelPart> allParts;
    private Map<ModelPart, List<ModelPart>> surfaces;
    private BedrockActorAnimation.Visibility appliedVisibility;
    private List<BedrockPlayerControllers.Visibility> appliedRules;
    private final Map<ModelPart, ModelPart> parents = new HashMap<>();
    private final Set<ModelPart> entityRelative = new HashSet<>();
    private final Map<ModelPart, Matrix4f> bindMatrices = new HashMap<>();
    private final Map<ModelPart, Matrix4f> boundMatrices = new HashMap<>();

    BedrockAnimatedModel(
            final ModelPart root,
            final Map<String, ModelPart> parts,
            final BedrockGeometryModel geometry) {
        this(root, parts, geometry, true);
    }

    BedrockAnimatedModel(final ModelPart root, final Map<String, ModelPart> parts,
                         final BedrockGeometryModel geometry, final boolean humanoidNames) {
        this.humanoidNames = humanoidNames;
        this.model = new Model.Simple(root, RenderTypes::entityTranslucent);
        final Map<String, ModelPart> normalized = new HashMap<>();
        parts.forEach((name, part) -> {
            normalized.put(this.boneName(name), part);
            this.names.put(part, name);
        });
        this.parts = Map.copyOf(normalized);
        for (final var definition : geometry.bones()) {
            final ModelPart child = parts.get(definition.getName());
            final ModelPart parent = parts.get(definition.getParent());
            if (parent != null) {
                this.parents.put(child, parent);
            }
        }
        BedrockModelTransforms.register(this, root, this.parts.values());
        this.parts.values().forEach(part -> this.global(part, this.bindMatrices));
    }

    public Model.Simple model() {
        return this.model;
    }

    Vector3f locator(final BedrockModelLocators.Locator locator) {
        final Matrix4f matrix = this.locatorTransform(locator);
        return matrix == null ? null : matrix.getTranslation(new Vector3f());
    }

    Matrix4f locatorTransform(final BedrockModelLocators.Locator locator) {
        final ModelPart bone = this.parts.get(this.boneName(locator.bone()));
        if (bone == null) {
            return null;
        }
        return BedrockModelLocators.transform(this.global(bone, new HashMap<>()), locator);
    }

    Matrix4f worldLocator(final BedrockModelLocators.Locator locator, final Vec3 position, final float yaw) {
        return this.worldLocator(locator, position, yaw, 1F);
    }

    Matrix4f worldLocator(final BedrockModelLocators.Locator locator, final Vec3 position,
                          final float yaw, final float scale) {
        return this.worldLocator(locator, position, yaw, scale, new BedrockBoneAnimation.Vector(1, 1, 1));
    }

    Matrix4f worldLocator(final BedrockModelLocators.Locator locator, final Vec3 position,
                          final float yaw, final float scale, final BedrockBoneAnimation.Vector scriptScale) {
        final Matrix4f local = this.locatorTransform(locator);
        if (local == null) {
            return null;
        }
        // Bone translations are pixels; particle directions retain the bone's rotation and scale.
        local.m30(local.m30() / 16F).m31(local.m31() / 16F).m32(local.m32() / 16F);
        return new Matrix4f().translation((float) position.x, (float) position.y, (float) position.z)
                .rotateY((float) Math.toRadians(180 - yaw)).scale(scale).scale(scriptScale.x(), scriptScale.y(), scriptScale.z()).translate(0, 1.5F, 0)
                .scale(-1, -1, 1).mul(local).scale(-1, -1, 1);
    }

    public void pose(final Map<String, BedrockBoneAnimation.Transform> transforms) {
        // The part tree is fixed after construction; collecting it walks and copies the tree every frame.
        if (this.allParts == null) {
            this.allParts = List.copyOf(this.model.root().getAllParts());
        }
        for (final ModelPart part : this.allParts) {
            part.resetPose();
        }
        this.entityRelative.clear();
        this.boundMatrices.clear();
        transforms.forEach(
                (name, transform) -> {
                    final ModelPart part = this.parts.get(this.boneName(name));
                    if (part == null) {
                        return;
                    }
                    if (transform.entityRelativeRotation()) {
                        this.entityRelative.add(part);
                    }
                    part.x += transform.position().x();
                    part.y -= transform.position().y();
                    part.z += transform.position().z();
                    part.xRot += transform.rotation().x() * Mth.DEG_TO_RAD;
                    part.yRot += transform.rotation().y() * Mth.DEG_TO_RAD;
                    part.zRot += transform.rotation().z() * Mth.DEG_TO_RAD;
                    part.xScale *= transform.scale().x();
                    part.yScale *= transform.scale().y();
                    part.zScale *= transform.scale().z();
                });
    }

    void visibility(final BedrockActorAnimation.Visibility visibility) {
        // Part visibility usually repeats from frame to frame, and matching every bone against every rule is not free.
        if (visibility.equals(this.appliedVisibility)) {
            return;
        }
        this.appliedVisibility = visibility;
        this.appliedRules = null;
        final Map<ModelPart, List<ModelPart>> surfaces = this.surfaces();
        this.names.forEach((part, name) -> {
            final boolean visible = visibility.visible(name, this.humanoidNames);
            // A hidden surface does not hide separately controlled child bones.
            for (final ModelPart surface : surfaces.get(part)) {
                surface.visible = visible;
            }
        });
    }

    boolean usesNativeMatrices() {
        return !this.entityRelative.isEmpty() || !this.boundMatrices.isEmpty();
    }

    Map<ModelPart, Matrix4f> drawingMatrices() {
        final Map<ModelPart, Matrix4f> matrices = new HashMap<>();
        this.parts.values().forEach(part -> this.global(part, matrices));
        matrices.values().forEach(matrix -> matrix.m30(matrix.m30() / 16F)
                .m31(matrix.m31() / 16F).m32(matrix.m32() / 16F));
        return matrices;
    }

    /** Flatten global bone transforms only for armor and held-item attachment models. */
    void copyHumanoidPose(final PlayerModel target) {
        final Map<ModelPart, Matrix4f> matrices = new HashMap<>();
        final Map<String, ModelPart> humanoid =
                Map.of(
                        "head",
                        target.head,
                        "body",
                        target.body,
                        "rightarm",
                        target.rightArm,
                        "leftarm",
                        target.leftArm,
                        "rightleg",
                        target.rightLeg,
                        "leftleg",
                        target.leftLeg);
        humanoid.forEach(
                (name, destination) -> {
                    final ModelPart source = this.parts.get(name);
                    if (source == null) {
                        return;
                    }
                    source.visible = destination.visible;
                    final Matrix4f matrix = this.global(source, matrices);
                    final Vector3f position = matrix.getTranslation(new Vector3f());
                    final Vector3f rotation =
                            matrix.getUnnormalizedRotation(new Quaternionf())
                                    .normalize()
                                    .getEulerAnglesZYX(new Vector3f());
                    final Vector3f scale = matrix.getScale(new Vector3f());
                    destination.setPos(position.x, position.y, position.z);
                    destination.setRotation(rotation.x, rotation.y, rotation.z);
                    destination.xScale = scale.x;
                    destination.yScale = scale.y;
                    destination.zScale = scale.z;
                });
        target.hat.loadPose(target.head.storePose());
        target.rightSleeve.loadPose(target.rightArm.storePose());
        target.leftSleeve.loadPose(target.leftArm.storePose());
        target.rightPants.loadPose(target.rightLeg.storePose());
        target.leftPants.loadPose(target.leftLeg.storePose());
        target.jacket.loadPose(target.body.storePose());
    }

    /** Each bone's authored cubes and mesh, which visibility rules hide without hiding child bones. */
    private Map<ModelPart, List<ModelPart>> surfaces() {
        if (this.surfaces == null) {
            final Map<ModelPart, List<ModelPart>> surfaces = new IdentityHashMap<>();
            final Set<ModelPart> owners = Collections.newSetFromMap(new IdentityHashMap<>());
            owners.addAll(this.names.keySet());
            owners.addAll(this.parts.values());
            for (final ModelPart part : owners) {
                final List<ModelPart> children = new ArrayList<>();
                for (int cube = 0; part.hasChild("cube_" + cube); cube++) {
                    children.add(part.getChild("cube_" + cube));
                }
                if (part.hasChild("mesh")) {
                    children.add(part.getChild("mesh"));
                }
                surfaces.put(part, List.copyOf(children));
            }
            this.surfaces = surfaces;
        }
        return this.surfaces;
    }

    /** Applies the owner's bind-to-current deformation to matching attachable bones. */
    void bind(final Map<String, Matrix4f> deformations) {
        this.boundMatrices.clear();
        final Map<ModelPart, Matrix4f> original = new HashMap<>();
        this.parts.values().forEach(part -> this.global(part, original));
        BoneMatrices.bind(this.parts, deformations, original, this.boundMatrices);
    }

    /** Explicit bindings reparent the complete current local pose to the selected owner bone. */
    void bind(final Map<String, Matrix4f> deformations, final Map<String, Matrix4f> ownerBones,
              final BedrockAttachableBindings.Resolved bindings) {
        this.bind(deformations);
        bindings.declared().forEach(name -> {
            final var part = this.parts.get(normalize(name));
            if (part != null) {
                this.boundMatrices.remove(part);
            }
        });
        bindings.targets().forEach((name, owner) -> {
            final var part = this.parts.get(normalize(name));
            final var parent = ownerBones.get(normalize(owner));
            if (part != null && parent != null) {
                final var matrix = BedrockBoneTransform.compose(new Matrix4f(parent), part, this.entityRelative.contains(part));
                this.boundMatrices.put(part, matrix);
            }
        });
    }

    Matrix4f boneMatrix(final String name) {
        final var part = this.parts.get(this.boneName(name));
        return part == null ? null : new Matrix4f(this.global(part, new HashMap<>()));
    }

    Map<String, Matrix4f> boneMatrices() {
        final Map<ModelPart, Matrix4f> current = new HashMap<>();
        final Map<String, Matrix4f> result = new HashMap<>();
        this.parts.forEach((name, part) -> result.put(name, new Matrix4f(this.global(part, current))));
        return Map.copyOf(result);
    }

    static Map<String, Matrix4f> boneMatrices(final PlayerModel owner) {
        return owner instanceof BedrockPlayerModel nativeOwner ? nativeOwner.boneMatrices() : Map.of();
    }

    /** Native animated owners retain the complete authored parent hierarchy in their bind matrices. */
    Map<String, Matrix4f> deformations() {
        final Map<ModelPart, Matrix4f> current = new HashMap<>();
        return BoneMatrices.deformations(this.parts, this.bindMatrices, part -> this.global(part, current));
    }

    static Map<String, Matrix4f> deformations(final PlayerModel owner) {
        if (owner instanceof BedrockPlayerModel nativeOwner) {
            final Map<String, Matrix4f> animated = nativeOwner.animatedDeformations();
            if (animated != null) {
                return animated;
            }
        }
        final Map<String, ModelPart> bones = Map.of("head", owner.head, "body", owner.body,
                "rightarm", owner.rightArm, "leftarm", owner.leftArm, "rightleg", owner.rightLeg, "leftleg", owner.leftLeg);
        final Map<String, Matrix4f> result = new HashMap<>();
        bones.forEach((name, bone) -> {
            final var rest = bone.getInitialPose();
            final Matrix4f bind = new Matrix4f().translate(rest.x(), rest.y(), rest.z())
                    .rotateZYX(rest.zRot(), rest.yRot(), rest.xRot()).scale(rest.xScale(), rest.yScale(), rest.zScale());
            final Matrix4f current = new Matrix4f().translate(bone.x, bone.y, bone.z)
                    .rotateZYX(bone.zRot, bone.yRot, bone.xRot).scale(bone.xScale, bone.yScale, bone.zScale);
            result.put(name, current.mul(bind.invert()));
        });
        return Map.copyOf(result);
    }

    void visibility(final List<BedrockPlayerControllers.Visibility> rules) {
        if (rules.equals(this.appliedRules)) {
            return;
        }
        this.appliedRules = List.copyOf(rules);
        this.appliedVisibility = null;
        final Map<ModelPart, List<ModelPart>> surfaces = this.surfaces();
        this.parts.forEach((_, part) -> {
            boolean visible = true;
            for (final var rule : rules) {
                if (rule.matches(this.names.get(part), this.humanoidNames)) {
                    visible = rule.visible();
                }
            }
            // Hide this bone's authored surfaces without implicitly hiding independently controlled descendants.
            final List<ModelPart> owned = surfaces.get(part);
            if (owned != null) {
                for (final ModelPart surface : owned) {
                    surface.visible = visible;
                }
            }
        });
    }

    private Matrix4f global(final ModelPart part, final Map<ModelPart, Matrix4f> matrices) {
        return BoneMatrices.global(part, this.parents, this.boundMatrices, matrices,
                (transform, bone) -> BedrockBoneTransform.compose(transform, bone, this.entityRelative.contains(bone)));
    }

    private String boneName(final String name) {
        return this.humanoidNames ? normalize(name) : name;
    }

    static String normalize(final String name) {
        final String cached = NORMALIZED.get(name);
        if (cached != null) {
            return cached;
        }
        final String lowered = name.toLowerCase(Locale.ROOT).replace("_", "");
        final String normalized = lowered.equals("hip") ? "waist" : lowered;
        if (NORMALIZED.size() < 8192) {
            NORMALIZED.put(name, normalized);
        }
        return normalized;
    }

}
