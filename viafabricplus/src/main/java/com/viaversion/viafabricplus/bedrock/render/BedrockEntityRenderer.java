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

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockParticleAttachment;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorQueries;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import com.mojang.math.Axis;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.render.CustomEntityRenderStore.RenderData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Interaction;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import org.joml.Matrix4f;

/** Renders ViaBedrock custom actors while leaving ordinary interactions invisible. */
public final class BedrockEntityRenderer extends EntityRenderer<Interaction, EntityRenderState> {

    private static final BedrockBoneAnimation.Vector UNIT_SCALE = new BedrockBoneAnimation.Vector(1F, 1F, 1F);

    private final Set<Interaction> offscreen = Collections.newSetFromMap(new WeakHashMap<>());
    private final BedrockRenderSnapshotCache<UUID, RenderData, List<Bounds>> bounds = new BedrockRenderSnapshotCache<>(1024);
    private final Map<ModelKey, Model<EntityRenderState>> models = new HashMap<>();
    private final BedrockRenderSnapshotCache<UUID, RenderData, List<RenderedModel>> resolvedModels = new BedrockRenderSnapshotCache<>(1024);
    private final Map<BedrockRenderController.UvAnimation, BedrockActorUvAnimation> uvAnimations = new HashMap<>();
    private final Map<MaterialKey, RenderType> renderTypes = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<MaterialKey, RenderType> eldest) {
            // Animated lighting and UV values must not retain a render type for every frame.
            return this.size() > 256;
        }
    };
    private final Map<String, Optional<BedrockActorAnimation>> animationGraphs = new HashMap<>();
    private final Map<Interaction, ActorPlayback> actors = new WeakHashMap<>();
    private final Map<String, BedrockAnimatedModel> effectModels = new HashMap<>();
    private final BedrockModelLocatorIndex effectLocators = new BedrockModelLocatorIndex(this::effectLocatorDocuments,
            (file, invalid) -> ViaFabricPlusBedrock.impl().logger().warn("Could not load actor locators from {}", file, invalid));
    private Object currentLevel;
    private ResourcePackStorage currentPacks;
    private BedrockActorMaterialDefinitions materialDefinitions;

    public BedrockEntityRenderer(final EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRender(final Interaction entity, final Frustum frustum, final double x, final double y, final double z, final float partialTicks) {
        this.offscreen.remove(entity);
        final RenderData data = CustomEntityRenderStore.get(entity.getUUID());
        if (data == null) {
            return super.shouldRender(entity, frustum, x, y, z, partialTicks);
        }
        final ResourcePackStorage packs = BedrockActorResources.get();
        final boolean nearby = entity.distanceToSqr(x, y, z) <= 96D * 96D;
        if (packs == null) {
            return nearby;
        }
        final List<Bounds> boxes = this.bounds.resolve(entity.getUUID(), data, packs, false, () -> {
            final List<Bounds> result = new ArrayList<>();
            for (final var model : data.models()) {
                final var geometry = packs.getModels().entityModels().get(model.geometryValue());
                final Bounds box = geometry == null ? null : Bounds.read(geometry);
                // One unknown layer must not disappear behind a sibling's smaller box.
                if (box == null) {
                    return List.of();
                }
                result.add(box);
            }
            return List.copyOf(result);
        });
        if (boxes.isEmpty()) {
            return nearby || suspend(this.actors.get(entity));
        }
        final Vec3 origin = entity.getPosition(partialTicks);
        final Vec3 camera = new Vec3(x, y, z);
        final ActorPlayback actor = this.actors.get(entity);
        final var script = actor == null || packs != this.currentPacks ? UNIT_SCALE : actor.scriptScale;
        final float yaw = SpawnBodyYawPayload.customYaw(entity);
        boolean inRange = false;
        for (Bounds bounds : boxes) {
            final AABB box = bounds.world(origin, data.scale(), script, yaw);
            if (box.distanceToSqr(camera) > 96D * 96D) {
                continue;
            }
            inRange = true;
            if (frustum.isVisible(box)) {
                return true;
            }
        }
        if (!inRange) {
            return suspend(actor);
        }
        final var definition = packs.resources().entities().get(data.identifier());
        if (definition == null) {
            return suspend(actor);
        }
        final var scripts = definition.scripts();
        if (scripts.shouldUpdateBonesAndEffectsOffscreen() == null && scripts.shouldUpdateEffectsOffscreen() == null) {
            return suspend(actor);
        }
        // Extract a state for animation and event submission, never for a hidden model draw.
        this.offscreen.add(entity);
        return true;
    }

    private static boolean suspend(final ActorPlayback actor) {
        if (actor != null) {
            actor.playback.suspend();
        }
        return false;
    }

    @Override
    public void extractRenderState(final Interaction entity, final EntityRenderState renderState, final float partialTicks) {
        super.extractRenderState(entity, renderState, partialTicks);
        if (!(renderState instanceof State state)) {
            return;
        }
        state.offscreen = this.offscreen.remove(entity);
        state.models = List.of();
        state.layers = List.of();
        state.partialTick = partialTicks;
        state.scale = 1F;
        state.actor = null;
        state.playback = null;
        state.pose = Map.of();
        state.visibility = BedrockActorAnimation.Visibility.UNSPECIFIED;
        state.scriptScale = UNIT_SCALE;
        final ResourcePackStorage packs = BedrockActorResources.get();
        if (packs == null) {
            this.bounds.clear();
            this.currentPacks = null;
            this.materialDefinitions = null;
            this.models.clear();
            this.renderTypes.clear();
            this.resolvedModels.clear();
            this.uvAnimations.clear();
            this.animationGraphs.clear();
            this.actors.clear();
            this.effectModels.clear();
            this.effectLocators.clear();
            return;
        }
        final RenderData renderData = CustomEntityRenderStore.get(entity.getUUID());
        if (renderData == null) {
            this.bounds.remove(entity.getUUID());
            this.resolvedModels.remove(entity.getUUID());
            this.actors.remove(entity);
            return;
        }
        if (this.currentPacks != packs || this.currentLevel != entity.level()) {
            final boolean resourcesChanged = this.currentPacks != packs;
            this.currentLevel = entity.level();
            this.currentPacks = packs;
            this.materialDefinitions = BedrockActorMaterialDefinitions.load(packs);
            this.models.clear();
            this.renderTypes.clear();
            this.resolvedModels.clear();
            this.uvAnimations.clear();
            this.animationGraphs.clear();
            this.actors.clear();
            this.effectModels.clear();
            if (resourcesChanged) {
                this.effectLocators.clear();
            }
        }
        final boolean netherLighting = BedrockActorRenderTypes.usesNetherLighting();
        state.models = this.resolvedModels.resolve(entity.getUUID(), renderData, packs, netherLighting,
                () -> this.resolveModels(renderData, packs, netherLighting));
        state.scale = renderData.scale();
        final BedrockActorAnimation graph = this.animationGraphs.computeIfAbsent(renderData.identifier(), identifier -> {
            try {
                return Optional.ofNullable(BedrockActorAnimation.serverEntity(packs, identifier));
            } catch (final IOException invalid) {
                ViaFabricPlusBedrock.impl().logger().warn("Could not load native actor graph {}", identifier, invalid);
                return Optional.empty();
            }
        }).orElse(null);
        if (graph != null) {
            final NativeActorMessage.Snapshot snapshot = BedrockActorState.state(entity.getUUID());
            final UUID lifetime = snapshot == null ? null : snapshot.lifetime();
            ActorPlayback playback = this.actors.get(entity);
            if (playback == null || playback.graph != graph || !Objects.equals(playback.lifetime, lifetime)) {
                playback = new ActorPlayback(graph, graph.playback(), lifetime);
                this.actors.put(entity, playback);
            }
            state.actor = entity;
            state.playback = playback;
            state.nativeState = snapshot;
        }
        state.yaw = SpawnBodyYawPayload.customYaw(entity);
    }

    private List<RenderedModel> resolveModels(
        final RenderData renderData,
        final ResourcePackStorage packs,
        final boolean netherLighting
    ) {
        final List<RenderedModel> resolved = new ArrayList<>();
        int layer = -1;
        for (var evaluated : renderData.models()) {
            layer++;
            final BedrockGeometryModel geometry = packs.getModels().entityModels().get(evaluated.geometryValue());
            if (geometry == null) {
                ViaFabricPlusBedrock.impl().logger().warn("Unresolved native entity geometry {} for {}", evaluated.geometryValue(), renderData.identifier());
                continue;
            }
            final List<Identifier> textures = evaluated.textureValues().stream().map(value -> Identifier.fromNamespaceAndPath("viabedrock",
                    "textures/item/entities/" + StringUtil.makeIdentifierValueSafe(value.replace("textures/", "")) + ".png")).toList();
            final Identifier texture = textures.getFirst();
            if (Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) {
                ViaFabricPlusBedrock.impl().logger().warn("Unresolved native entity texture {} for {}", evaluated.textureValues().getFirst(), renderData.identifier());
                continue;
            }
            final var materials = BoneMaterials.partition(geometry.bones().stream().map(parent -> parent.getName()).toList(), evaluated.materials());
            for (var material : materials.entrySet()) {
                final ModelKey modelKey = new ModelKey(evaluated.geometryValue(), material.getValue());
                final Model<EntityRenderState> model = this.models.computeIfAbsent(modelKey, _ -> BedrockGeometry.entityModel(geometry, material.getValue()));
                final var resolvedMaterial = this.materialDefinitions.material(material.getKey()).filter(value ->
                        textures.size() >= value.textureCount() && textures.stream().limit(value.textureCount())
                                .allMatch(id -> Minecraft.getInstance().getResourceManager().getResource(id).isPresent()));
                final RenderType type;
                final MaterialKey key;
                final BedrockActorUvAnimation uv;
                if (resolvedMaterial.isPresent()) {
                    key = new MaterialKey(textures, resolvedMaterial.get(), evaluated.ignoreLighting(), evaluated.lightColorMultiplier(), netherLighting, BedrockActorUvTransform.IDENTITY);
                    type = this.renderType(key);
                    uv = resolvedMaterial.get().uvAnimation() ? this.uvAnimations.computeIfAbsent(evaluated.uvAnimation(), BedrockActorUvAnimation::compile) : null;
                } else {
                    key = null;
                    uv = null;
                    type = RenderTypes.entityTranslucent(texture);
                }
                resolved.add(new RenderedModel(model, type, key, uv, evaluated.geometryValue(), layer));
            }
        }
        return List.copyOf(resolved);
    }

    private RenderType renderType(final MaterialKey key) {
        return this.renderTypes.computeIfAbsent(key, _ -> key.material().multitexture()
            ? BedrockActorRenderTypes.createMultitexture(key.textures(), key.material(), key.ignoreLighting(),
                    key.multiplier(), key.uv(), key.netherLighting(), null)
            : BedrockActorRenderTypes.create(key.textures(), key.material(), key.ignoreLighting(),
                    key.multiplier(), key.uv(), key.netherLighting()));
    }

    @Override
    public void submit(final EntityRenderState renderState, final PoseStack poseStack, final SubmitNodeCollector nodes, final CameraRenderState camera) {
        if (!(renderState instanceof State state)) {
            return;
        }
        if (state.playback != null) {
            Sample sample = state.sample;
            state.sample = null;
            if (sample == null) {
                sample = prepare(state, camera);
                sample.run();
            }
            if (sample.failure != null) {
                throw sample.failure;
            }
            final ActorPlayback actor = state.playback;
            final List<BedrockActorAnimation.SoundCue> sounds = sample.sounds;
            final List<BedrockActorAnimation.ParticleCue> particles = sample.particles;
            state.pose = sample.pose;
            actor.pose = state.pose;
            state.visibility = sample.visibility;
            state.layers = sample.layers;
            state.scriptScale = sample.scale;
            if (!state.offscreen) {
                actor.scriptScale = sample.scale;
            }
            final Vec3 origin = new Vec3(state.x, state.y, state.z);
            for (final var sound : sounds) {
                sound.play(this.effectPosition(actor, sound.locator(), origin, state.yaw));
            }
            final var owner = new WeakReference<>(state.actor);
            final ResourcePackStorage resourceGeneration = this.currentPacks;
            for (final var particle : particles) {
                final String locator = particle.locator();
                if (!particle.attached()) {
                    particle.play(this.effectPosition(actor, locator, origin, state.yaw), null);
                    continue;
                }
                particle.play(Vec3.ZERO, () -> {
                    final Interaction entity = owner.get();
                    if (entity == null || entity.isRemoved() || this.currentPacks != resourceGeneration
                            || CustomEntityRenderStore.get(entity.getUUID()) == null
                            || this.actors.get(entity) != actor
                            || !Objects.equals(actor.lifetime, BedrockActorState.lifetime(entity.getUUID()))) {
                        return null;
                    }
                    final float yaw = SpawnBodyYawPayload.customYaw(entity);
                    final var matrix = this.effectLocator(actor, locator, entity.position(), yaw);
                    return new BedrockParticleAttachment(entity.position(), yaw, matrix, entity.getBoundingBox(),
                            BedrockActorQueries.sample(entity, BedrockActorState.state(entity.getUUID()), actor.queries));
                });
            }
        }
        if (state.offscreen) {
            return;
        }
        int order = 0;
        for (RenderedModel rendered : state.models) {
            poseStack.pushPose();
            applyActorTransform(poseStack, state.yaw, state.scale, state.scriptScale);
            final RenderType type;
            if (rendered.uv != null && state.playback != null) {
                final MaterialKey key = rendered.material;
                type = this.renderType(new MaterialKey(key.textures(), key.material(), key.ignoreLighting(),
                    key.multiplier(), key.netherLighting(), rendered.uv.evaluate(state.playback.playback)));
            } else {
                type = rendered.renderType;
            }
            // Draw render controllers in order: a later layer covers an earlier one at equal depth.
            nodes.order(order++).submitModel(rendered.model, state, poseStack, type, state.lightCoords, this.overlay(state, rendered), state.outlineColor);
            poseStack.popPose();
        }
        super.submit(renderState, poseStack, nodes, camera);
    }

    private int overlay(final State state, final RenderedModel model) {
        if (model.material == null || !model.material.material.overlay() || model.layer >= state.layers.size()) {
            return OverlayTexture.NO_OVERLAY;
        }
        final var layer = state.layers.get(model.layer);
        if (!model.geometry.equals(layer.geometry())) {
            return OverlayTexture.NO_OVERLAY;
        }
        final var controller = this.currentPacks.getRenderControllers().get(layer.controller());
        return controller == null ? OverlayTexture.NO_OVERLAY
                : overlay(controller.colors().get("overlay_color"), state.playback.playback);
    }

    // UV1 normally indexes the 16x16 Java overlay. Its unused high bit marks an inline RGB8/A7
    // value so animated controller colors can share a render type without changing draw order.
    static int overlay(final BedrockRenderController.Color color, final BedrockActorAnimation.Playback playback) {
        if (color == null) {
            return OverlayTexture.NO_OVERLAY;
        }
        final int red = channel(color.red(), playback, 255);
        final int green = channel(color.green(), playback, 255);
        final int blue = channel(color.blue(), playback, 255);
        final int alpha = channel(color.alpha(), playback, 127);
        return alpha == 0 ? OverlayTexture.NO_OVERLAY : Integer.MIN_VALUE | alpha << 24 | blue << 16 | green << 8 | red;
    }

    private static int channel(final String expression, final BedrockActorAnimation.Playback playback, final int max) {
        if (expression == null) {
            return max;
        }
        return Math.round(Math.clamp(playback.expression(expression, 1F), 0F, 1F) * max);
    }

    /** Prepares an actor frame on the render thread. Its {@link Sample#run} only touches this actor's playback. */
    private static Sample prepare(final State state, final CameraRenderState camera) {
        final var input = new BedrockActorFrame(state.ageInTicks / 20F, state.yaw,
                camera.pos.x - state.x, camera.pos.y - state.y, camera.pos.z - state.z).input(state.nativeState);
        // Both helpers return a new map, so the equipment map takes the motion queries without another copy.
        final Map<String, Object> actorQueries = BedrockActorQueries.equipmentAndVehicle(state.actor);
        actorQueries.putAll(BedrockActorQueries.actorMotion(state.actor, state.partialTick));
        actorQueries.put("is_alive", state.actor.isAlive());
        actorQueries.put("is_on_ground", state.actor.onGround());
        actorQueries.put("is_in_water", state.actor.isInWater());
        actorQueries.put("camera_rotation", BedrockActorFrame.cameraRotation(camera.xRot, camera.yRot));
        final Map<String, Object> queries = BedrockQueryLayer.owning(input.queries(), actorQueries);
        final ActorPlayback actor = state.playback;
        if (actor.modelSource != state.models) {
            actor.models = state.models.stream().map(RenderedModel::geometry).distinct().toList();
            actor.modelSource = state.models;
        }
        actor.queries = queries;
        actor.scale = state.scale;
        actor.playback.commands(BedrockActorState.animations(state.actor.getUUID()));
        actor.playback.prepareCommands();
        return new Sample(actor.playback, state.ageInTicks / 20F, new BedrockActorAnimation.Frame(queries, BedrockActorState.agentVariables(state.nativeState)),
                !Minecraft.getInstance().isPaused(), state.offscreen);
    }

    /**
     * Samples the custom actors of one entity pass together before they are submitted. Actors of one type share their
     * parsed graph, so an actor joins only after its first sample has built its controllers on the render thread.
     */
    public static void sampleTogether(final List<EntityRenderState> states, final CameraRenderState camera) {
        final List<Sample> samples = new ArrayList<>();
        final Set<ActorPlayback> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final EntityRenderState renderState : states) {
            if (!(renderState instanceof State state) || state.playback == null) {
                continue;
            }
            state.sample = null;
            if (!state.playback.playback.started() || !seen.add(state.playback)) {
                continue;
            }
            state.sample = prepare(state, camera);
            samples.add(state.sample);
        }
        BedrockAvatarFrames.runTogether(samples);
    }

    /** Drops samples that were not submitted, so a later frame cannot use them. */
    public static void clearSamples(final List<EntityRenderState> states) {
        for (final EntityRenderState renderState : states) {
            if (renderState instanceof State state) {
                state.sample = null;
            }
        }
    }

    private Matrix4f effectLocator(final ActorPlayback actor, final String locator, final Vec3 position, final float yaw) {
        if (locator == null || locator.isBlank()) {
            return null;
        }
        for (final String name : actor.models) {
            final var declaration = this.effectLocators.get(name, locator);
            if (declaration != null) {
                final BedrockAnimatedModel model = this.effectModels.computeIfAbsent(name, geometryName -> {
                    final var geometry = this.currentPacks.getModels().entityModels().get(geometryName);
                    return geometry == null ? null : BedrockGeometry.actorModel(geometry);
                });
                if (model == null) {
                    continue;
                }
                model.pose(actor.pose);
                return model.worldLocator(declaration, position, yaw, actor.scale);
            }
        }
        return null;
    }

    private List<BedrockModelLocatorIndex.Document> effectLocatorDocuments() {
        final List<BedrockModelLocatorIndex.Document> documents = new ArrayList<>();
        for (final var pack : this.currentPacks.getPackStackBottomToTop()) {
            for (final String file : pack.content().files("models/", ".json")) {
                documents.add(new BedrockModelLocatorIndex.Document(file, () -> pack.content().getJson(file)));
            }
        }
        return documents;
    }

    private Vec3 effectPosition(final ActorPlayback actor, final String locator, final Vec3 origin, final float yaw) {
        final var matrix = this.effectLocator(actor, locator, origin, yaw);
        return matrix == null ? origin : new Vec3(matrix.m30(), matrix.m31(), matrix.m32());
    }

    static void applyActorTransform(final PoseStack poseStack, final float yaw, final float scale) {
        // Scale around the native actor origin before compensating for the Java model origin.
        poseStack.scale(scale, scale, scale);
        poseStack.rotateDegrees(Axis.YP, 180F - yaw);
        poseStack.scale(-1F, -1F, 1F);
        poseStack.translate(0F, -1.5F, 0F);
    }

    /**
     * The authored scripts.scale applies around the native actor origin, on top of the entity scale. Lifeboat's lobby
     * signs use 8 and its game statues 2.
     */
    static void applyActorTransform(final PoseStack poseStack, final float yaw, final float scale,
                                    final BedrockBoneAnimation.Vector scriptScale) {
        applyActorTransform(poseStack, yaw, scale);
        poseStack.translate(0F, 1.5F, 0F);
        poseStack.scale(scriptScale.x(), scriptScale.y(), scriptScale.z());
        poseStack.translate(0F, -1.5F, 0F);
    }

    record Bounds(double width, double height, Vec3 offset) {
        static Bounds read(final BedrockGeometryModel geometry) {
            final var fields = geometry.visibleBounds();
            if (!fields.has("visible_bounds_width") || !fields.has("visible_bounds_height")) {
                return null;
            }
            try {
                final double width = fields.get("visible_bounds_width").getAsDouble();
                final double height = fields.get("visible_bounds_height").getAsDouble();
                if (!(width > 0 && height > 0 && Double.isFinite(width) && Double.isFinite(height))) {
                    return null;
                }
                if (!fields.has("visible_bounds_offset")) {
                    return new Bounds(width, height, Vec3.ZERO);
                }
                final var xyz = fields.getAsJsonArray("visible_bounds_offset");
                if (xyz.size() != 3) {
                    return null;
                }
                final Vec3 offset = new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble());
                return Double.isFinite(offset.lengthSqr()) ? new Bounds(width, height, offset) : null;
            } catch (ClassCastException | IllegalStateException | UnsupportedOperationException | NumberFormatException _) {
                return null;
            }
        }

        AABB world(final Vec3 origin, final float scale, final BedrockBoneAnimation.Vector script, final float yaw) {
            // A script can shrink a hidden actor to zero and later bring it back. Never cull below its authored extent.
            final double sx = Math.abs(scale) * Math.max(1, Math.abs(script.x()));
            final double sy = Math.abs(scale) * Math.max(1, Math.abs(script.y()));
            final double sz = Math.abs(scale) * Math.max(1, Math.abs(script.z()));
            final double angle = Math.toRadians(yaw);
            final double cos = Math.cos(angle);
            final double sin = Math.sin(angle);
            final Vec3 center = origin.add(cos * this.offset.x * sx + sin * this.offset.z * sz, this.offset.y * sy,
                    sin * this.offset.x * sx - cos * this.offset.z * sz);
            final double dx = this.width * .5 * (Math.abs(cos) * sx + Math.abs(sin) * sz);
            final double dz = this.width * .5 * (Math.abs(sin) * sx + Math.abs(cos) * sz);
            return new AABB(center, center).inflate(dx, this.height * sy * .5, dz);
        }
    }

    private static final class Sample implements Runnable {
        private final BedrockActorAnimation.Playback playback;
        private final float time;
        private final BedrockActorAnimation.Frame frame;
        private final boolean eventsEnabled;
        private final boolean offscreen;
        private final List<BedrockActorAnimation.Layer> layers = new ArrayList<>();
        private final List<BedrockActorAnimation.SoundCue> sounds = new ArrayList<>();
        private final List<BedrockActorAnimation.ParticleCue> particles = new ArrayList<>();
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private BedrockActorAnimation.Visibility visibility = BedrockActorAnimation.Visibility.UNSPECIFIED;
        private BedrockBoneAnimation.Vector scale = UNIT_SCALE;
        private RuntimeException failure;

        private Sample(final BedrockActorAnimation.Playback playback, final float time,
                       final BedrockActorAnimation.Frame frame, final boolean eventsEnabled, final boolean offscreen) {
            this.playback = playback;
            this.time = time;
            this.frame = frame;
            this.eventsEnabled = eventsEnabled;
            this.offscreen = offscreen;
        }

        @Override
        public void run() {
            try {
                this.pose = this.playback.sample(this.time, this.frame, this.eventsEnabled, this.sounds::add, this.particles::add, this.offscreen);
                if (this.offscreen) {
                    return;
                }
                this.visibility = this.playback.visibility(this.layers);
                this.scale = this.playback.scale();
            } catch (final RuntimeException error) {
                this.failure = error;
            }
        }
    }

    public static final class State extends EntityRenderState implements BedrockAnimatedEntityState {
        private List<RenderedModel> models = List.of();
        private List<BedrockActorAnimation.Layer> layers = List.of();
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private BedrockActorAnimation.Visibility visibility = BedrockActorAnimation.Visibility.UNSPECIFIED;
        private boolean offscreen;
        private Interaction actor;
        private ActorPlayback playback;
        private NativeActorMessage.Snapshot nativeState;
        private float yaw;
        private float partialTick;
        private float scale = 1F;
        private BedrockBoneAnimation.Vector scriptScale = UNIT_SCALE;
        private Sample sample;

        public Map<String, BedrockBoneAnimation.Transform> pose() {
            return this.pose;
        }

        public BedrockActorAnimation.Visibility visibility() {
            return this.visibility;
        }
    }

    private static final class ActorPlayback {
        private final BedrockActorAnimation graph;
        private final BedrockActorAnimation.Playback playback;
        private final UUID lifetime;
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private Map<String, Object> queries = Map.of();
        private List<String> models = List.of();
        private List<RenderedModel> modelSource;
        private BedrockBoneAnimation.Vector scriptScale = UNIT_SCALE;
        private float scale = 1;

        private ActorPlayback(final BedrockActorAnimation graph, final BedrockActorAnimation.Playback playback, final UUID lifetime) {
            this.graph = graph;
            this.playback = playback;
            this.lifetime = lifetime;
        }
    }

    private record ModelKey(String geometry, Set<String> bones) {
    }

    private record MaterialKey(List<Identifier> textures, BedrockActorMaterialDefinitions.Material material, boolean ignoreLighting, float multiplier, boolean netherLighting, BedrockActorUvTransform uv) {
    }

    private record RenderedModel(Model<EntityRenderState> model, RenderType renderType, MaterialKey material, BedrockActorUvAnimation uv, String geometry, int layer) {
    }

}
