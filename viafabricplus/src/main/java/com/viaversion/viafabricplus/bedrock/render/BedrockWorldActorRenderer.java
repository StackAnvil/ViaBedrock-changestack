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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableBindings;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorQueries;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEntityResources;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockHardcodedActor;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemTextures;
import net.minecraft.core.registries.BuiltInRegistries;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockWorldActorAppearance;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockParticleAttachment;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.api.model.NativeActorMessage;

/** Keeps Java gameplay entities while using supported native definitions for their appearance. */
public final class BedrockWorldActorRenderer extends EntityRenderer<Entity, BedrockWorldActorRenderer.State> {

    // Each native actor walks these every frame, and values() copies the array on every call.
    private static final EquipmentSlot[] EQUIPMENT_SLOTS = EquipmentSlot.values();
    private static final HumanoidArm[] ARMS = HumanoidArm.values();
    private static final List<EquipmentSlot> ARMOR_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    /** The renderer-wide copy offsets, which the native item renderer fills once with uniform values in [-1, 1). */
    private static final float[] ITEM_COPY_OFFSETS = new float[16];
    /** Native flat dropped items span 0.5 block per 16 texels under their 0.3 transform. */
    private static final float FLAT_ITEM_MESH_SCALE = .5F / .3F;

    static {
        final var random = new Random(0x5EED);
        for (int index = 0; index < ITEM_COPY_OFFSETS.length; index++) {
            ITEM_COPY_OFFSETS[index] = random.nextFloat() * 2F - 1F;
        }
    }

    private static final int ROPE_SEGMENTS = 37;

    private final Map<Entity, Actor> actors = new WeakHashMap<>();
    private final Map<TextureKey, Model<EntityRenderState>> itemModels = new HashMap<>();
    private final Map<ResourcePackStorage, BedrockActorMaterialDefinitions> itemMaterials = new HashMap<>();
    /** Item entities and falling blocks drawn by the native paths, with their Java renderer for its block state. */
    private final Map<Entity, EntityRenderer<Entity, ?>> nativeItems = new WeakHashMap<>();
    private final Set<String> reported = new HashSet<>();
    private final Map<ResourcePackStorage, Optional<BedrockWorldActorAppearance>> appearances = new HashMap<>();
    private final Map<ModelKey, Model<EntityRenderState>> models = new HashMap<>();
    private final Map<TextureKey, Identifier> textures = new HashMap<>();
    private final Map<ResourcePackStorage, BedrockModelLocatorIndex> locators = new HashMap<>();
    private final Map<GeometryKey, BedrockAnimatedModel> effectModels = new HashMap<>();
    private final Map<MaterialKey, RenderType> renderTypes = new LinkedHashMap<>(16, .75F, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<MaterialKey, RenderType> entry) {
            return this.size() > 256;
        }
    };
    private ResourcePackStorage accepted;
    private Object level;
    private final String textureRoot = "world_actors/" + UUID.randomUUID() + "/";
    private final ArmorModelSet<BedrockNativeArmorModel> armorModels;
    private final EquipmentLayerRenderer equipment;
    private final BlockModelResolver blocks;

    public BedrockWorldActorRenderer(final EntityRendererProvider.Context context) {
        super(context);
        this.armorModels = ModelLayers.PLAYER_ARMOR.map(layer -> new BedrockNativeArmorModel(context.bakeLayer(layer)));
        this.equipment = context.getEquipmentRenderer();
        this.blocks = context.getBlockModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    public void clear() {
        this.textures.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        this.textures.clear();
        this.models.clear();
        this.renderTypes.clear();
        this.actors.clear();
        this.appearances.clear();
        this.nativeItems.clear();
        this.itemModels.clear();
        this.itemMaterials.clear();
        this.reported.clear();
        this.locators.clear();
        this.effectModels.clear();
        this.accepted = null;
        this.level = null;
    }

    /**
     * A native draw never replaces a Java renderer until its graph, material and bindings resolve.
     * Vanilla asks for the renderer before its frustum test. With a {@code culling} context, an actor
     * outside that view keeps animating but reuses its last draw selection.
     */
    public boolean prepare(final Entity entity, final EntityRenderer<Entity, ?> original, final Culling culling) {
        final var accepted = BedrockActorResources.get();
        if (this.accepted != accepted || this.level != entity.level()) {
            this.clear();
            this.accepted = accepted;
            this.level = entity.level();
        }
        // An early fallback must also invalidate attachments that retained the previous frame.
        final var previous = this.actors.get(entity);
        if (previous != null) {
            previous.active = false;
        }
        this.nativeItems.remove(entity);
        final boolean nativeMobs = FeelFeature.NATIVE_WORLD_ACTORS.enabled();
        if (!nativeMobs && !(entity instanceof ArmorStand)) {
            return false;
        }
        final var snapshot = BedrockActorState.state(entity.getUUID());
        if (accepted == null || snapshot == null || !entity.isAlive() || entity.isInvisible()
                || entity instanceof Player) {
            return false;
        }
        // The tripod has no Java model. Its armor stand only carries the actor's position and interactions.
        if (!nativeMobs && !"minecraft:tripod_camera".equals(snapshot.identifier())) {
            return false;
        }
        if (entity instanceof LivingEntity living) {
            // Retain Java equipment and death layers until they have native counterparts. Riders and sleepers draw
            // natively: their graphs read query.is_riding and query.is_sleeping (the villager's get_in_bed, the fox's
            // curl), an actor without a sleep animation keeps its pose like the native client, and the Java entity
            // already sits in the seat or lies at the bed position.
            // Held items draw at the native arm bones and humanoid armor follows the native bones, like the player's.
            // Body equipment and other worn items keep Java rendering.
            for (final var slot : EQUIPMENT_SLOTS) {
                final ItemStack stack = living.getItemBySlot(slot);
                if (stack.isEmpty() || slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) {
                    continue;
                }
                // The native controllers draw horse armor from the body slot and llama carpets from the chest slot.
                if ((slot == EquipmentSlot.BODY || slot == EquipmentSlot.CHEST && entity instanceof Llama)
                        && BedrockActorQueries.nativeBodyEquipment(entity, stack)) {
                    continue;
                }
                // Horse saddles are painted into the base texture and gated by query.is_saddled.
                if (slot == EquipmentSlot.SADDLE && BedrockActorQueries.equine(entity)) {
                    continue;
                }
                if (!ARMOR_SLOTS.contains(slot) || !HumanoidArmorLayer.shouldRender(stack, slot)) {
                    return this.fallback(snapshot.identifier(), "wears equipment");
                }
            }
        } else if (entity instanceof EndCrystal crystal && crystal.getBeamTarget() != null) {
            // The Java renderer draws the beam from the crystal to its target; the native graph has no beam.
            return this.fallback(snapshot.identifier(), "crystal beam");
        }
        if (entity instanceof ItemEntity && "minecraft:item".equals(snapshot.identifier())
                || entity instanceof FallingBlockEntity && "minecraft:falling_block".equals(snapshot.identifier())) {
            // Item entities and falling blocks have no client entity definition; native renderers draw them in code.
            this.nativeItems.put(entity, original);
            if (this.reported.add(snapshot.identifier() + "\nnative")) {
                ViaFabricPlusBedrock.impl().logger().info("Bedrock actor {} renders natively", snapshot.identifier());
            }
            return true;
        }
        final var resources = BedrockEntityResources.get(accepted, snapshot.identifier());
        if (resources == null) {
            // Native Bedrock resolves actor resources while joining and never draws a substitute model. Keep the
            // actor hidden for the few frames its definition takes to resolve instead of flashing the Java model.
            if (BedrockEntityResources.loading(accepted, snapshot.identifier())) {
                this.actors.remove(entity);
                return true;
            }
            return this.fallback(snapshot.identifier(), "no client entity definition");
        }
        final var packs = resources.packs();
        final var appearance = this.appearances.computeIfAbsent(packs, _ -> {
            try {
                return Optional.of(new BedrockWorldActorAppearance(resources, snapshot.identifier()));
            } catch (IOException | RuntimeException _) {
                return Optional.empty();
            }
        }).orElse(null);
        if (appearance == null) {
            return this.fallback(snapshot.identifier(), "unsupported appearance");
        }
        var actor = this.actors.get(entity);
        if (actor == null || actor.packs != packs || !actor.lifetime.equals(snapshot.lifetime())) {
            actor = new Actor(packs, snapshot.lifetime(), appearance.playback());
            this.actors.put(entity, actor);
        }
        if (actor.failed && snapshot.equals(actor.inputs)) {
            return false;
        }
        final boolean changed = !snapshot.equals(actor.inputs);
        actor.failed = false;
        actor.inputs = snapshot;
        final float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        final float age = entity.tickCount + partial;
        if (actor.age == age && !changed) {
            // A later view in the same frame, such as extraction or a shadow pass, may see a skipped actor.
            if (actor.frame != null && !actor.selected && this.visible(entity, culling)) {
                try {
                    final var draws = actor.playback.select();
                    if (draws == null) {
                        actor.failed = true;
                        actor.frame = null;
                        return false;
                    }
                    actor.frame = actor.frame.withDraws(draws);
                    this.selected(entity, original, actor, packs, partial);
                } catch (IOException | RuntimeException _) {
                    actor.failed = true;
                    actor.frame = null;
                    return false;
                }
            }
            return actor.active = actor.frame != null;
        }
        actor.age = age;
        final float yaw = entity instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot)
                : Mth.rotLerp(partial, entity.yRotO, entity.getYRot());
        final var camera = Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(entity.getPosition(partial));
        final var input = new BedrockActorFrame(age / 20F, yaw, camera.x, camera.y, camera.z).input(snapshot);
        final var queries = WorldActorQueries.actorQueries(entity, snapshot, partial, yaw, input.queries());
        // Native geometry queries read the actor's render geometry. Render controllers choose it while sampling, so use
        // the previous selection. The first frame answers 0 instead of failing the actor on an unsupplied query.
        final var previousDraws = actor.frame == null ? null : actor.frame.draws();
        if (previousDraws != null && !previousDraws.isEmpty()) {
            queries.putAll(BedrockGeometryQueries.of(previousDraws.getFirst().geometry()));
        } else {
            queries.put("get_default_bone_pivot", (BedrockActorAnimation.Query) _ -> 0F);
            queries.put("get_root_locator_offset", (BedrockActorAnimation.Query) _ -> 0F);
        }
        try {
            actor.playback.commands(BedrockActorState.animations(entity.getUUID()));
            actor.playback.colors(snapshot.colors());
            actor.playback.actor(snapshot.variant(), snapshot.flags().contains(ActorFlags.ENCHANTED));
            final boolean select = actor.frame == null || this.visible(entity, culling);
            actor.frame = actor.playback.sample(age / 20F, new BedrockActorAnimation.Frame(queries, WorldActorQueries.actorVariables(entity, snapshot, partial)),
                    !Minecraft.getInstance().isPaused(), select);
            actor.yaw = yaw;
            actor.scale = snapshot.scale();
            actor.queries = Map.copyOf(queries);
            if (actor.frame == null) {
                actor.failed = true;
                final var missing = actor.playback.missingQueries();
                return this.fallback(snapshot.identifier(), !missing.isEmpty() ? "missing queries " + missing
                        : actor.playback.unsupported() != null ? actor.playback.unsupported() : "unsupported draw");
            }
            if (select) {
                this.selected(entity, original, actor, packs, partial);
            } else {
                actor.selected = false;
            }
            if (entity instanceof LivingEntity living && !this.armorFor(actor, living)) {
                return this.fallback(snapshot.identifier(), "wears armor without native humanoid bones");
            }
            actor.active = true;
            if (this.reported.add(snapshot.identifier() + "\nnative")) {
                ViaFabricPlusBedrock.impl().logger().info("Bedrock actor {} renders natively", snapshot.identifier());
            }
            this.effects(entity, actor, entity.getPosition(partial));
            return true;
        } catch (IOException | RuntimeException unsupported) {
            actor.failed = true;
            actor.frame = null;
            return this.fallback(snapshot.identifier(), "evaluation failed: " + unsupported.getMessage());
        }
    }

    /**
     * Reports once per actor type and reason why an actor keeps Java rendering. The entity probe reads these lines to
     * check native rendering across every entity type.
     */
    private boolean fallback(final String identifier, final String reason) {
        if (this.reported.add(identifier + "\n" + reason)) {
            ViaFabricPlusBedrock.impl().logger().info("Bedrock actor {} uses Java rendering: {}", identifier, reason);
        }
        return false;
    }

    private boolean visible(final Entity entity, final Culling culling) {
        return culling == null || this.shouldRender(entity, culling.frustum(), culling.x(), culling.y(), culling.z(), culling.partial());
    }

    private void selected(final Entity entity, final EntityRenderer<Entity, ?> original, final Actor actor,
                          final ResourcePackStorage packs, final float partial) {
        actor.selected = true;
        actor.shadowRadius = original.createRenderState(entity, partial).shadowRadius;
        // Complete texture registration before selecting the renderer, so missing images keep Java visible.
        for (final var draw : actor.frame.draws()) {
            this.texture(packs, draw);
        }
    }

    private void effects(final Entity entity, final Actor actor, final Vec3 origin) {
        for (final var sound : actor.frame.sounds()) {
            sound.play(this.effectPosition(actor, sound.locator(), origin));
        }
        final var owner = new WeakReference<>(entity);
        final ResourcePackStorage generation = this.accepted;
        for (final var particle : actor.frame.particles()) {
            final String locator = particle.locator();
            if (!particle.attached()) {
                particle.play(this.effectPosition(actor, locator, origin), null);
                continue;
            }
            // A bound emitter's locator already contains its world translation.
            particle.play(Vec3.ZERO, () -> {
                final Entity current = owner.get();
                if (current == null || current.isRemoved() || current.level() != Minecraft.getInstance().level
                        || !actor.active || actor.failed || actor.frame == null || BedrockActorResources.get() != generation || this.actors.get(current) != actor
                        || !actor.lifetime.equals(BedrockActorState.lifetime(current.getUUID()))) {
                    return null;
                }
                return new BedrockParticleAttachment(current.position(), actor.yaw,
                        this.effectLocator(actor, locator, current.position()), current.getBoundingBox(),
                        BedrockActorQueries.sample(current, BedrockActorState.state(current.getUUID()), actor.queries));
            });
        }
    }

    private Vec3 effectPosition(final Actor actor, final String locator,
                                                        final Vec3 origin) {
        final var matrix = this.effectLocator(actor, locator, origin);
        return matrix == null ? origin : new Vec3(matrix.m30(), matrix.m31(), matrix.m32());
    }

    private Matrix4f effectLocator(final Actor actor, final String locator,
                                          final Vec3 origin) {
        if (locator == null || locator.isBlank()) {
            return null;
        }
        final var index = this.locators.computeIfAbsent(actor.packs, packs -> new BedrockModelLocatorIndex(() -> {
            final List<BedrockModelLocatorIndex.Document> documents = new ArrayList<>();
            for (final var pack : packs.getPackStackBottomToTop()) {
                for (final String file : pack.content().files("models/", ".json")) {
                    documents.add(new BedrockModelLocatorIndex.Document(file, () -> pack.content().getJson(file)));
                }
            }
            return documents;
        }, (file, invalid) -> ViaFabricPlusBedrock.impl().logger().warn("Could not load actor locators from {}", file, invalid)));
        for (final var draw : actor.frame.draws()) {
            final String geometry = draw.surface().geometry();
            final var declaration = index.get(geometry, locator);
            if (declaration == null) {
                continue;
            }
            final var model = this.effectModels.computeIfAbsent(new GeometryKey(actor.packs, geometry),
                    _ -> BedrockGeometry.actorModel(draw.geometry()));
            model.pose(actor.frame.pose());
            return model.worldLocator(declaration, origin, actor.yaw, actor.scale, actor.frame.scale());
        }
        return null;
    }

    @Override
    public void extractRenderState(final Entity entity, final State state, final float partial) {
        super.extractRenderState(entity, state, partial);
        state.item = null;
        state.movingBlock = null;
        state.cartLoad = null;
        state.attachments = List.of();
        state.ownerBones = Map.of();
        state.held = List.of();
        final var original = this.nativeItems.get(entity);
        if (original != null) {
            // The native shadows of these renderers are untraced, so they keep the Java renderer's shadow radius.
            final var javaState = original.createRenderState(entity, partial);
            state.nativeShadowRadius = javaState.shadowRadius;
            if (entity instanceof ItemEntity item) {
                this.extractItem(item, state, partial);
            } else if (javaState instanceof FallingBlockRenderState falling) {
                state.movingBlock = falling.movingBlockRenderState;
            }
            return;
        }
        final var actor = this.actors.get(entity);
        // A pending definition draws nothing; the state keeps its empty draw lists.
        if (actor == null || actor.frame == null) {
            return;
        }
        state.nativeShadowRadius = actor.shadowRadius;
        if (entity instanceof AbstractMinecart cart && !cart.getDisplayBlockState().isAir()) {
            final var load = new BlockModelRenderState();
            this.blocks.update(load, cart.getDisplayBlockState(), BlockDisplayContext.create());
            if (!load.isEmpty()) {
                state.cartLoad = load;
                state.cartOffset = cart.getDisplayOffset();
                state.cartFuse = cart instanceof MinecartTNT ? BedrockActorState.minecartFuse(cart.getUUID()) : -1;
                state.cartPartial = partial;
            }
        }
        state.pose = actor.frame.pose();
        state.yaw = actor.yaw;
        state.scale = actor.scale;
        state.scriptScale = actor.frame.scale();
        state.tripod = "minecraft:tripod_camera".equals(actor.inputs.identifier());
        state.hardcoded = actor.playback.hardcoded();
        if (state.hardcoded != null) {
            this.hardcodedPose(entity, actor, state, partial);
        }
        state.rope = state.hardcoded == BedrockHardcodedActor.THROWN_TRIDENT ? this.rope(entity, actor, partial) : null;
        state.overlay = OverlayTexture.pack(0, entity instanceof LivingEntity living && living.hurtTime > 0);
        final List<Draw> draws = new ArrayList<>();
        for (final var draw : actor.frame.draws()) {
            final var surface = draw.surface();
            final Set<String> bones = draw.bones().stream().filter(surface::visible).collect(Collectors.toSet());
            final var model = this.models.computeIfAbsent(new ModelKey(actor.packs, surface.geometry(), bones),
                    _ -> BedrockGeometry.entityModel(draw.geometry(), bones));
            final var uv = surface.uv();
            final List<Identifier> bindings = draw.textureKeys().stream().limit(draw.material().textureCount())
                    .map(path -> this.textures.get(new TextureKey(actor.packs, path))).toList();
            final var material = new MaterialKey(bindings, draw.material(),
                    surface.ignoreLighting(), surface.lightMultiplier(), new BedrockActorUvTransform(uv.offsetX(), uv.offsetY(), uv.scaleX(), uv.scaleY()),
                    BedrockActorRenderTypes.usesNetherLighting(), draw.tint());
            final RenderType type;
            if (material.material().glint()) {
                // The glint uniform changes each frame, so these draws skip the cached render type.
                final var frame = BedrockActorGlintFrames.current() != null
                        ? BedrockActorGlintFrames.current()
                        : new BedrockActorGlintFrames.Frame((entity.tickCount + partial) / 20F, .5F, .5F);
                type = BedrockActorRenderTypes.createFrameGlint(material.textures(), material.material(),
                        material.ignoreLighting(), material.multiplier(), frame, .5F, .5F, material.nether());
            } else {
                type = this.renderTypes.computeIfAbsent(material, key -> key.material().multitexture()
                        ? BedrockActorRenderTypes.createMultitexture(key.textures(), key.material(), key.ignoreLighting(),
                                key.multiplier(), key.uv(), key.nether(), key.tint())
                        : BedrockActorRenderTypes.create(key.textures(), key.material(), key.ignoreLighting(),
                                key.multiplier(), key.uv(), key.nether(), key.tint()));
            }
            draws.add(new Draw(model, type, surface.ignoreLighting(), draw.material().overlay()));
        }
        state.draws = List.copyOf(draws);
        final List<HeldItem> held = new ArrayList<>();
        if (entity instanceof LivingEntity living) {
            final var attachments = actor.playback.enablesAttachables()
                    ? BedrockPlayerAttachables.worldHands(living, state, partial, actor.queries) : List.<BedrockPlayerAttachables.Surface>of();
            if (!living.getMainHandItem().isEmpty() || !living.getOffhandItem().isEmpty()) {
                state.ownerBones = this.boneMatrices(actor);
                state.attachments = attachments.stream().filter(surface -> hasOwnerBinding(surface.bindings(), state.ownerBones)).toList();
            }
            for (final HumanoidArm arm : ARMS) {
                final var slot = arm == living.getMainArm() ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
                final ItemStack stack = living.getItemBySlot(slot);
                if (stack.isEmpty() || state.attachments.stream().anyMatch(surface -> surface.slot() == slot)) {
                    continue;
                }
                final Matrix4f matrix = heldItemPose(state.ownerBones, arm, living.isBaby());
                if (matrix == null) {
                    continue;
                }
                final var item = new ItemStackRenderState();
                Minecraft.getInstance().getItemModelResolver().updateForLiving(item, stack,
                        arm == HumanoidArm.LEFT ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, living);
                held.add(new HeldItem(item, matrix));
            }
        }
        state.held = List.copyOf(held);
        final List<WornArmor> armor = new ArrayList<>();
        if (entity instanceof LivingEntity living) {
            for (final EquipmentSlot slot : ARMOR_SLOTS) {
                final ItemStack stack = living.getItemBySlot(slot);
                if (!stack.isEmpty()) {
                    armor.add(new WornArmor(slot, stack.copy()));
                }
            }
        }
        state.armor = List.copyOf(armor);
        state.armorPose = armor.isEmpty() ? null : new BedrockNativeArmorModel.Pose(this.boneMatrices(actor));
    }

    /** Worn armor needs the native bones that its Java armor parts follow. */
    private boolean armorFor(final Actor actor, final LivingEntity living) {
        Map<String, Matrix4f> available = null;
        for (final EquipmentSlot slot : ARMOR_SLOTS) {
            if (living.getItemBySlot(slot).isEmpty()) {
                continue;
            }
            if (available == null) {
                available = this.boneMatrices(actor);
            }
            final String required = switch (slot) {
                case HEAD -> "head";
                case CHEST -> "body";
                default -> "rightleg";
            };
            if (!available.containsKey(required)) {
                return false;
            }
        }
        return true;
    }

    /** All posed native bones of the drawn geometries in model pixels, keyed by lower-case bone name. */
    private Map<String, Matrix4f> boneMatrices(final Actor actor) {
        final Map<String, Matrix4f> bones = new HashMap<>();
        for (final var draw : actor.frame.draws()) {
            final var model = this.effectModels.computeIfAbsent(new GeometryKey(actor.packs, draw.surface().geometry()),
                    _ -> BedrockGeometry.actorModel(draw.geometry()));
            model.pose(actor.frame.pose());
            model.boneMatrices().forEach((name, matrix) -> bones.putIfAbsent(name.toLowerCase(Locale.ROOT), matrix));
        }
        return Map.copyOf(bones);
    }

    static boolean hasOwnerBinding(final BedrockAttachableBindings.Resolved bindings, final Map<String, Matrix4f> bones) {
        return !bindings.targets().isEmpty() && bindings.targets().values().stream()
                .allMatch(name -> bones.containsKey(BedrockAnimatedModel.normalize(name)));
    }

    static Matrix4f heldItemPose(final Map<String, Matrix4f> bones, final HumanoidArm arm, final boolean baby) {
        final boolean left = arm == HumanoidArm.LEFT;
        final Matrix4f humanoid = bones.get(left ? "leftarm" : "rightarm");
        final Matrix4f anchor = humanoid == null ? bones.get(left ? "leftitem" : "rightitem") : null;
        final Matrix4f bone = anchor != null ? anchor : humanoid != null ? humanoid : bones.get("held_item");
        if (bone == null) {
            return null;
        }
        final Matrix4f pose = new Matrix4f(bone);
        pose.m30(pose.m30() / 16F).m31(pose.m31() / 16F).m32(pose.m32() / 16F);
        // Allay item bones already include the hand pivot and tilt.
        if (anchor != null) {
            return pose.rotateY(Mth.PI).scale(.7F);
        }
        return pose.rotateX(-Mth.HALF_PI).rotateY(Mth.PI)
                .translate((left ? -1F : 1F) / 16F, (baby ? 1F : 2F) / 16F, (baby ? -4.5F : -10F) / 16F);
    }

    private void texture(final ResourcePackStorage packs, final BedrockWorldActorAppearance.Draw draw) {
        for (int slot = 0; slot < draw.images().size(); slot++) {
            final var key = new TextureKey(packs, draw.textureKeys().get(slot));
            if (this.textures.containsKey(key)) {
                continue;
            }
            final var image = draw.images().get(slot);
            final var pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    final int argb = image.getRGB(x, y);
                    pixels.setPixelABGR(x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF));
                }
            }
            final var id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", this.textureRoot + this.textures.size());
            Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
            this.textures.put(key, id);
        }
    }

    @Override
    protected float getShadowRadius(final State state) {
        return state.nativeShadowRadius;
    }

    /**
     * The native item renderer (REA: 0x146e70cd0, copies 0x146e708c0, offsets filled in its constructor 0x146e6f0c0).
     * It bobs by 0.1 * sin(2 * 0.05 * (age + partial) + bob offset) + 0.1, lifted by 0.2, and spins around Y by max(0.05 * (age + partial) - 0.025, 0) radians. Flat items scale by 0.3 and
     * block items by 0.25. A stack draws one copy below 2 items, two below 6, three below 21 and otherwise four, each
     * later copy offset by three of the renderer's offsets times 0.2 / scale. A gdb trace of a dropped stick shows the
     * 0.3 path and a draw matrix scaled by exactly 0.3, yet top-down native frames of a stick and a diamond show
     * 16 texels spanning 0.5 block, so the native flat item mesh is 5/3 larger than a one-unit icon.
     */
    private void extractItem(final ItemEntity item, final State state, final float partial) {
        final ItemStack stack = item.getItem();
        if (stack.isEmpty()) {
            return;
        }
        final var render = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(render, stack, ItemDisplayContext.NONE, item.level(), item, item.getId());
        if (render.isEmpty()) {
            return;
        }
        state.item = render;
        state.itemMesh = render.usesBlockLight() ? null : this.itemMesh(stack, item, partial);
        final float time = (item.getAge() + partial) * .05F;
        // The native renderer skips the 0.2 lift only for items with an untraced flag (Item + 0x131 bit 0); a native
        // capture shows swords, sprites and blocks all lifted.
        state.itemBob = .2F + Mth.sin(time * 2F + item.bobOffs) * .1F + .1F;
        state.itemSpin = Math.max(time - .025F, 0F);
        state.itemBlock = render.usesBlockLight();
        final int count = stack.getCount();
        state.itemCopies = count < 2 ? 1 : count < 6 ? 2 : count < 21 ? 3 : 4;
    }

    /**
     * The native flat item mesh with its Bedrock icon, or null when no Bedrock icon exists for the item, such as a
     * server's custom item without a vanilla icon. Block items keep the block model that StackAnvil uses for terrain.
     */
    private ItemMesh itemMesh(final ItemStack stack, final ItemEntity item, final float partial) {
        // ViaBedrock carries custom icons on paper. Keep the resolved stack model for those drops.
        final Identifier itemModel = stack.get(DataComponents.ITEM_MODEL);
        if (itemModel != null && itemModel.getNamespace().equals("viabedrock")
                && (itemModel.getPath().startsWith("item_textures/") || itemModel.getPath().startsWith("tool_textures/"))) {
            return null;
        }
        final var accepted = BedrockActorResources.get();
        if (accepted == null) {
            return null;
        }
        final var icons = BedrockItemTextures.get(accepted);
        if (icons == null) {
            return null;
        }
        final var icon = icons.icon(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (icon == null) {
            return null;
        }
        final var key = new TextureKey(icons.packs(), icon.path());
        final var model = this.itemModels.computeIfAbsent(key, _ -> {
            try {
                return BedrockGeometry.entityModel(BedrockItemActorMeshes.mesh(icon), Set.of("item"));
            } catch (final RuntimeException _) {
                return null;
            }
        });
        if (model == null) {
            return null;
        }
        final var materials = this.itemMaterials.computeIfAbsent(icons.packs(), BedrockActorMaterialDefinitions::load);
        final boolean foil = stack.hasFoil();
        final var material = materials.worldActorMaterial(foil ? "entity_alphatest_glint" : "entity_alphatest", null, null).orElse(null);
        if (material == null) {
            return null;
        }
        final List<Identifier> bindings = new ArrayList<>();
        bindings.add(this.registeredTexture(key, icon.image()));
        if (material.textureCount() > 1) {
            final String glint = "textures/misc/enchanted_item_glint";
            final var glintImage = icons.image(glint);
            if (glintImage == null) {
                return null;
            }
            bindings.add(this.registeredTexture(new TextureKey(icons.packs(), glint), glintImage));
        }
        final RenderType type;
        if (material.glint()) {
            final var frame = BedrockActorGlintFrames.current() != null ? BedrockActorGlintFrames.current()
                    : new BedrockActorGlintFrames.Frame((item.tickCount + partial) / 20F, .5F, .5F);
            type = BedrockActorRenderTypes.createFrameGlint(bindings, material, false, 1F, frame, .5F, .5F,
                    BedrockActorRenderTypes.usesNetherLighting());
        } else {
            type = this.renderTypes.computeIfAbsent(new MaterialKey(bindings, material, false, 1F, BedrockActorUvTransform.IDENTITY,
                    BedrockActorRenderTypes.usesNetherLighting(), null), materialKey -> BedrockActorRenderTypes.create(materialKey.textures(),
                    materialKey.material(), false, 1F, materialKey.uv(), materialKey.nether(), null));
        }
        return new ItemMesh(model, type);
    }

    private Identifier registeredTexture(final TextureKey key, final BufferedImage image) {
        return this.textures.computeIfAbsent(key, _ -> {
            final var pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    final int argb = image.getRGB(x, y);
                    pixels.setPixelABGR(x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF));
                }
            }
            final var id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", this.textureRoot + "item_" + this.textures.size());
            Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
            return id;
        });
    }

    private static void submitItem(final State state, final PoseStack poses, final SubmitNodeCollector nodes) {
        for (int copy = 0; copy < state.itemCopies; copy++) {
            poses.pushPose();
            try {
                poseItemCopy(poses, state.itemBob, state.itemSpin, state.itemBlock, copy, state.itemMesh != null);
                if (state.itemMesh != null) {
                    nodes.submitModel(state.itemMesh.model(), state, poses, state.itemMesh.type(), state.lightCoords,
                            OverlayTexture.NO_OVERLAY, state.outlineColor);
                } else {
                    state.item.submit(poses, nodes, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
                }
            } finally {
                poses.popPose();
            }
        }
    }

    /**
     * Places one copy of a dropped item. The copy offset follows the native 0.3 or 0.25 transform; the 5/3 flat mesh
     * size applies inside it, so it does not widen the spread of a stack.
     */
    static void poseItemCopy(final PoseStack poses, final float bob, final float spin, final boolean block, final int copy,
                             final boolean nativeMesh) {
        final float scale = block ? .25F : .3F;
        poses.translate(0F, bob, 0F);
        poses.rotate(Axis.YP, spin);
        poses.scale(scale, scale, scale);
        if (copy > 0) {
            final float spread = .2F / scale;
            final int at = (copy - 1) * 3;
            poses.translate(ITEM_COPY_OFFSETS[at] * spread, ITEM_COPY_OFFSETS[at + 1] * spread, ITEM_COPY_OFFSETS[at + 2] * spread);
        }
        if (!block) {
            poses.scale(FLAT_ITEM_MESH_SCALE, FLAT_ITEM_MESH_SCALE, FLAT_ITEM_MESH_SCALE);
        }
        if (nativeMesh) {
            // Native geometry space: the mesh is in pixels with y up, centered on its origin.
            poses.scale(-1F, -1F, 1F);
            poses.translate(0F, -1.5F, 0F);
        }
    }

    /**
     * The root transform inputs and paddle pose of a hardcoded renderer. The boat setup (REA: 0x145971620) rocks the
     * hull by the HURT, HURT_DIR and STRUCTURAL_INTEGRITY actor data and the bubble column angle. The paddle animation
     * (REA: 0x1458a8330) sets each paddle's X and Y rotations from the row time.
     */
    private void hardcodedPose(final Entity entity, final Actor actor, final State state, final float partial) {
        state.pitch = Mth.lerp(partial, entity.xRotO, entity.getXRot());
        state.hurtAngle = 0F;
        state.bubbleAngle = 0F;
        if (state.hardcoded == BedrockHardcodedActor.THROWN_TRIDENT || !(entity instanceof AbstractBoat boat)) {
            return;
        }
        final float hurt = WorldActorQueries.actorData(actor.inputs, ActorDataIds.HURT) - partial;
        final float direction = WorldActorQueries.actorData(actor.inputs, ActorDataIds.HURT_DIR);
        if (hurt > 0F && direction != 0F) {
            final var metadata = actor.inputs == null ? null : actor.inputs.integerMetadata();
            final Integer integrity = metadata == null ? null : metadata.get(ActorDataIds.STRUCTURAL_INTEGRITY);
            final float damage = Math.max(0F, (integrity == null ? 40F : 40F - integrity) - partial);
            state.hurtAngle = Mth.sin(hurt) * hurt * damage / 10F * direction;
        }
        state.bubbleAngle = boat.getBubbleAngle(partial);
        // Native paddles turn by -20 times the ROW_TIME actor data, interpolated between ticks (REA: 0x1438c0c90).
        final Map<ActorDataIds, Number> data = actor.inputs == null ? null : actor.inputs.numericMetadata();
        if (entity.tickCount != actor.rowTick) {
            actor.rowTick = entity.tickCount;
            actor.rowPrevious[0] = actor.rowCurrent[0];
            actor.rowPrevious[1] = actor.rowCurrent[1];
            actor.rowCurrent[0] = rowTime(data, ActorDataIds.ROW_TIME_LEFT);
            actor.rowCurrent[1] = rowTime(data, ActorDataIds.ROW_TIME_RIGHT);
        }
        final Map<String, BedrockBoneAnimation.Transform> pose = new HashMap<>(state.pose);
        pose.put("paddle_left", paddlePose(20F * Mth.lerp(partial, actor.rowPrevious[0], actor.rowCurrent[0]), false));
        pose.put("paddle_right", paddlePose(20F * Mth.lerp(partial, actor.rowPrevious[1], actor.rowCurrent[1]), true));
        state.pose = Map.copyOf(pose);
    }

    private static float rowTime(final Map<ActorDataIds, Number> data, final ActorDataIds id) {
        final Number value = data == null ? null : data.get(id);
        return value == null ? 0F : value.floatValue();
    }

    /**
     * The loyalty rope of a returning trident (REA: TridentRenderer 0x146e9d2b0). It runs from the trident to half a
     * block below the owner's native position and grows by two segments per returning tick up to 37. Each segment
     * sways by sin(t * 8 * PI - 0.1 * time) across the owner's yaw, with an amplitude of min(distance / 30, 0.5)
     * that falls to zero at both ends, and samples the next of the rope texture's 7 columns.
     */
    private Rope rope(final Entity entity, final Actor actor, final float partial) {
        final boolean returning = actor.inputs != null && actor.inputs.flags().contains(ActorFlags.RETURNTRIDENT);
        if (entity.tickCount != actor.ropeTick) {
            actor.ropeTick = entity.tickCount;
            actor.ropeTicks = returning ? actor.ropeTicks + 1 : 0;
        }
        if (!returning || !(entity instanceof Projectile projectile) || !(projectile.getOwner() instanceof Entity owner)) {
            return null;
        }
        final var draw = actor.playback.rope();
        if (draw == null) {
            return null;
        }
        this.texture(actor.packs, draw);
        final List<Identifier> bindings = draw.textureKeys().stream()
                .map(path -> this.textures.get(new TextureKey(actor.packs, path))).toList();
        if (bindings.contains(null)) {
            return null;
        }
        final var frame = BedrockActorGlintFrames.current() != null ? BedrockActorGlintFrames.current()
                : new BedrockActorGlintFrames.Frame((entity.tickCount + partial) / 20F, .5F, .5F);
        final RenderType type = BedrockActorRenderTypes.createFrameGlint(bindings, draw.material(), false, 1F, frame,
                .5F, .5F, BedrockActorRenderTypes.usesNetherLighting());
        // Native positions put a player's origin at its eyes; the rope ends half a block below that.
        final double eyes = owner instanceof Player ? owner.getEyeHeight() : 0D;
        final var end = owner.getPosition(partial).add(0, eyes - .5D, 0).subtract(entity.getPosition(partial));
        final float dx = (float) end.x;
        final float dy = (float) end.y;
        final float dz = (float) end.z;
        final float amplitude = Math.min((float) end.length() / 30F, .5F);
        final float yaw = Mth.rotLerp(partial, owner.yRotO, owner.getYRot()) * Mth.DEG_TO_RAD;
        final float cos = Mth.cos(yaw);
        final float sin = Mth.sin(yaw);
        final float time = (entity.tickCount + partial) * -.1F;
        final int count = Math.min(ROPE_SEGMENTS, actor.ropeTicks * 2);
        final float[] points = new float[(count + 1) * 5];
        for (int segment = 0; segment <= count; segment++) {
            final float t = segment / (float) ROPE_SEGMENTS;
            final float u = Math.min(1F, (segment % 7) / 7F);
            final float side = t * 2F - 1F;
            final float width = (1F - side * side) * amplitude;
            final float angle = t * Mth.PI * 8F + time;
            final float sway = Mth.sin(angle);
            final int at = segment * 5;
            points[at] = (cos - sin) * sway * width + dx * t;
            points[at + 1] = dy * t + Mth.cos(angle) * .02F + width + .1F;
            points[at + 2] = (cos + sin) * sway * width + dz * t;
            points[at + 3] = u;
            points[at + 4] = width * .1F;
        }
        return new Rope(type, points, count + 1);
    }

    private static void submitRope(final Rope rope, final PoseStack poses, final SubmitNodeCollector nodes, final int light) {
        nodes.submitCustomGeometry(poses, rope.type(), (pose, vertices) -> {
            final float[] p = rope.points();
            for (int segment = 0; segment + 1 < rope.count(); segment++) {
                final int a = segment * 5;
                final int b = a + 5;
                // Each native strip step adds the point and the point offset by a tenth of the sway width in X and Y.
                vertices.addVertex(pose, p[a], p[a + 1], p[a + 2]).setColor(-1).setUv(p[a + 3], 1F)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0F, 1F, 0F);
                vertices.addVertex(pose, p[a] + p[a + 4], p[a + 1] + p[a + 4], p[a + 2]).setColor(-1).setUv(p[a + 3], 1F)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0F, 1F, 0F);
                vertices.addVertex(pose, p[b] + p[b + 4], p[b + 1] + p[b + 4], p[b + 2]).setColor(-1).setUv(p[b + 3], 1F)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0F, 1F, 0F);
                vertices.addVertex(pose, p[b], p[b + 1], p[b + 2]).setColor(-1).setUv(p[b + 3], 1F)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0F, 1F, 0F);
            }
        });
    }

    /** The native paddle rotation as a change from the bone's built rotation, in degrees. */
    static BedrockBoneAnimation.Transform paddlePose(final float phase, final boolean right) {
        final float x = clampedLerp((Mth.sin(-phase) + 1F) / 2F, (float) (-Math.PI / 3), (float) (-Math.PI / 12));
        final float y = clampedLerp((Mth.sin(-phase + 1F) + 1F) / 2F, (float) (-Math.PI / 4), (float) (Math.PI / 4));
        // The right paddle is built turned by PI around Y and animated to PI - y.
        final var rotation = new BedrockBoneAnimation.Vector(x * Mth.RAD_TO_DEG, (right ? -y : y) * Mth.RAD_TO_DEG, 0F);
        final var zero = new BedrockBoneAnimation.Vector(0F, 0F, 0F);
        return new BedrockBoneAnimation.Transform(zero, rotation, new BedrockBoneAnimation.Vector(1F, 1F, 1F), false);
    }

    private static float clampedLerp(final float progress, final float start, final float end) {
        return progress < 0F ? start : progress > 1F ? end : start + progress * (end - start);
    }

    /**
     * Applies a hardcoded renderer's root transform. The trident renderer (REA: 0x146e9d2b0) turns by yaw - 90 around Y
     * and pitch + 90 around Z and draws the parts unmirrored. The boat setup (REA: 0x145971620) turns by 180 - yaw
     * around Y and -pitch around Z, rocks the hull around X and the bubble axis (1, 0, 1), and mirrors X and Y. Native
     * boats stand 0.375 above the Java position, and their yaw is the Java yaw + 90 (ViaBedrock BoatEntity).
     */
    static void applyHardcodedTransform(final PoseStack poses, final State state) {
        if (state.hardcoded == BedrockHardcodedActor.THROWN_TRIDENT) {
            poses.rotateDegrees(Axis.YP, state.yaw - 90F);
            poses.rotateDegrees(Axis.ZP, state.pitch + 90F);
            return;
        }
        poses.translate(0F, .375F, 0F);
        poses.rotateDegrees(Axis.YP, 180F - (state.yaw + 90F));
        poses.rotateDegrees(Axis.ZP, -state.pitch);
        if (state.hurtAngle != 0F) {
            poses.rotateDegrees(Axis.XP, state.hurtAngle);
        }
        if (Math.abs(state.bubbleAngle) > Mth.EPSILON) {
            poses.rotate(new Quaternionf().rotateAxis(state.bubbleAngle * Mth.DEG_TO_RAD, new Vector3f(1F, 0F, 1F).normalize()));
        }
        poses.scale(-1F, -1F, 1F);
    }

    static void poseCartLoad(final PoseStack poses, final float yaw, final float scale, final int offset,
                             final int fuse, final float partial) {
        // Java places the cart at its base. Bedrock centers the load at the actor origin plus the scaled offset.
        poses.translate(0F, .35F, 0F);
        poses.rotateDegrees(Axis.YP, 180F - yaw);
        final float size = .75F * scale;
        poses.scale(size, size, size);
        poses.translate(0F, offset / 16F, 0F);
        if (fuse >= 0) {
            final float progress = Math.clamp(1F - (fuse - partial + 1F) / 10F, 0F, 1F);
            final float swell = 1F + .3F * progress * progress * progress * progress;
            poses.scale(swell, swell, swell);
        }
        poses.translate(-.5F, -.5F, -.5F);
    }

    @Override
    public void submit(final State state, final PoseStack poses, final SubmitNodeCollector nodes, final CameraRenderState camera) {
        if (state.item != null || state.movingBlock != null) {
            if (state.item != null) {
                submitItem(state, poses, nodes);
            } else {
                // The actor origin is at the bottom center. The terrain model starts at a block corner.
                poses.pushPose();
                poses.translate(-.5F, 0F, -.5F);
                nodes.submitMovingBlock(poses, state.movingBlock, state.outlineColor);
                poses.popPose();
            }
            super.submit(state, poses, nodes, camera);
            return;
        }
        if (state.scriptScale == null) {
            super.submit(state, poses, nodes, camera);
            return;
        }
        if (state.cartLoad != null) {
            poses.pushPose();
            try {
                poseCartLoad(poses, state.yaw, state.scale, state.cartOffset, state.cartFuse, state.cartPartial);
                final boolean flash = state.cartFuse >= 0 && state.cartFuse / 5 % 2 == 0;
                state.cartLoad.submit(poses, nodes, state.lightCoords, flash ? OverlayTexture.pack(.8F * (1F - (state.cartFuse - state.cartPartial + 1F) / 100F), false)
                        : OverlayTexture.NO_OVERLAY, state.outlineColor);
            } finally {
                poses.popPose();
            }
        }
        if (state.rope != null) {
            submitRope(state.rope, poses, nodes, state.lightCoords);
        }
        poses.pushPose();
        try {
            if (state.hardcoded != null) {
                applyHardcodedTransform(poses, state);
            } else {
                // The tripod model is centered on its camera body, 24 model units above the feet.
                if (state.tripod) {
                    poses.translate(0F, 1.5F * state.scale, 0F);
                }
                BedrockEntityRenderer.applyActorTransform(poses, state.yaw, state.scale);
                poses.translate(0, 1.5F, 0);
                poses.scale(state.scriptScale.x(), state.scriptScale.y(), state.scriptScale.z());
                poses.translate(0, -1.5F, 0);
            }
            // Draw render controllers in order: a later layer covers an earlier one at equal depth.
            for (int order = 0; order < state.draws.size(); order++) {
                final var draw = state.draws.get(order);
                nodes.order(order).submitModel(draw.model(), state, poses, draw.type(),
                        BedrockActorRenderTypes.lightCoords(state.lightCoords, draw.ignoreLighting()),
                        draw.useOverlay() ? state.overlay : OverlayTexture.NO_OVERLAY, state.outlineColor);
            }
            for (final WornArmor worn : state.armor) {
                final var equippable = worn.stack().get(DataComponents.EQUIPPABLE);
                if (equippable == null || equippable.assetId().isEmpty() || state.armorPose == null) {
                    continue;
                }
                // Like Java's HumanoidArmorLayer, pose the shared armor model just before submitting it.
                final BedrockNativeArmorModel model = this.armorModels.get(worn.slot());
                model.setupAnim(state.armorPose);
                this.equipment.renderLayers(worn.slot() == EquipmentSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS
                                : EquipmentClientInfo.LayerType.HUMANOID, equippable.assetId().get(), model,
                        state.armorPose, worn.stack(), poses, nodes, state.lightCoords, state.outlineColor);
            }
            for (final var surface : state.attachments) {
                nodes.order(state.draws.size()).submitModel(surface.model(),
                        new BedrockPlayerAttachables.Draw(Map.of(), state.ownerBones, surface.bindings(), surface.selection(), surface.pose()),
                        poses, surface.renderType(), BedrockActorRenderTypes.lightCoords(state.lightCoords, surface.selection().ignoreLighting()),
                        OverlayTexture.NO_OVERLAY, state.outlineColor);
            }
            for (final HeldItem held : state.held) {
                poses.pushPose();
                poses.mulPose(held.pose());
                // The native held item renderer (0x14531cb28) lights the item with its holder's actor light.
                held.item().submit(poses, nodes, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
                poses.popPose();
            }
        } finally {
            poses.popPose();
        }
        super.submit(state, poses, nodes, camera);
    }

    public static final class State extends EntityRenderState implements BedrockAnimatedEntityState {
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private float yaw;
        private float scale;
        private float nativeShadowRadius;
        private float pitch;
        private float hurtAngle;
        private float bubbleAngle;
        private BedrockHardcodedActor hardcoded;
        private Rope rope;
        private ItemStackRenderState item;
        private ItemMesh itemMesh;
        private MovingBlockRenderState movingBlock;
        private BlockModelRenderState cartLoad;
        private int cartOffset;
        private int cartFuse;
        private float cartPartial;
        private float itemBob;
        private float itemSpin;
        private boolean itemBlock;
        private boolean tripod;
        private int itemCopies;
        private int overlay;
        private BedrockBoneAnimation.Vector scriptScale;
        private List<Draw> draws = List.of();
        private List<HeldItem> held = List.of();
        private List<BedrockPlayerAttachables.Surface> attachments = List.of();
        private Map<String, Matrix4f> ownerBones = Map.of();
        private List<WornArmor> armor = List.of();
        private BedrockNativeArmorModel.Pose armorPose;

        @Override
        public Map<String, BedrockBoneAnimation.Transform> pose() {
            return this.pose;
        }

        @Override
        public BedrockActorAnimation.Visibility visibility() {
            return BedrockActorAnimation.Visibility.UNSPECIFIED;
        }
    }

    private static final class Actor {
        float age = Float.NaN;
        private final ResourcePackStorage packs;
        private final UUID lifetime;
        private final BedrockWorldActorAppearance.Playback playback;
        private float yaw;
        private float scale;
        private float shadowRadius;
        private final float[] rowPrevious = new float[2];
        private final float[] rowCurrent = new float[2];
        private int rowTick = -1;
        private int ropeTick = -1;
        private int ropeTicks;
        private boolean failed;
        private boolean active;
        private boolean selected;
        private NativeActorMessage.Snapshot inputs;
        private BedrockWorldActorAppearance.Frame frame;
        private Map<String, Object> queries = Map.of();

        private Actor(final ResourcePackStorage packs, final UUID lifetime, final BedrockWorldActorAppearance.Playback playback) {
            this.packs = packs;
            this.lifetime = lifetime;
            this.playback = playback;
        }
    }

    /** The view of the vanilla visibility test that asked for this renderer. */

    public record Culling(Frustum frustum, double x, double y, double z, float partial) {
    }

    private record MaterialKey(List<Identifier> textures, BedrockActorMaterialDefinitions.Material material, boolean ignoreLighting, float multiplier, BedrockActorUvTransform uv, boolean nether, BedrockActorTint tint) {
    }

    private record ModelKey(ResourcePackStorage packs, String geometry, Set<String> bones) {
    }

    private record TextureKey(ResourcePackStorage packs, String path) {
    }

    private record GeometryKey(ResourcePackStorage packs, String geometry) {
    }

    private record Draw(Model<EntityRenderState> model, RenderType type, boolean ignoreLighting, boolean useOverlay) {
    }

    private record WornArmor(EquipmentSlot slot, ItemStack stack) {
    }

    private record Rope(RenderType type, float[] points, int count) {
    }

    private record ItemMesh(Model<EntityRenderState> model, RenderType type) {
    }

    private record HeldItem(ItemStackRenderState item, Matrix4f pose) {
    }

}
