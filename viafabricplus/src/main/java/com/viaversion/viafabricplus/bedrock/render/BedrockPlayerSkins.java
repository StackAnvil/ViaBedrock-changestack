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
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.render.PlayerSkinGeometry.Geometry;
import com.viaversion.viafabricplus.bedrock.render.PlayerSkinGeometry.Surface;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.Connection;
import net.raphimc.viabedrock.api.model.NativeSkinAssembler;
import net.raphimc.viabedrock.api.model.NativeSkinFragment;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockParticleAttachment;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorQueries;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockClassicAssets;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockPlayerAnimations;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockClassicOptions;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEmotePlayback;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockVanillaSkins;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEntityResources;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockPlayerControllers;
import com.viaversion.viaversion.libs.gson.JsonObject;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Owns client textures and geometry for Bedrock player appearances. */
public final class BedrockPlayerSkins {

    private static final Logger LOGGER = LogManager.getLogger("ViaFabricPlus Bedrock");
    private static final Map<UUID, Appearance> APPEARANCES = new HashMap<>();
    private static final Set<UUID> PREVIEWS = new HashSet<>();
    private static final int ABSENT_TICKS = 600;
    private static int pruneTick;
    private static final Map<Identifier, UUID> PLAYER_BY_TEXTURE = new HashMap<>();
    private static final NativeSkinAssembler SKIN_ASSEMBLER = new NativeSkinAssembler();
    private static Connection skinConnection;
    private static volatile EntityRendererProvider.Context rendererContext;
    private static volatile long rendererEpoch;
    private static FirstPersonFrame firstPersonFrame;
    private static ResourcePackStorage cachedServerPacks;
    private static ServerResources cachedServerResources;
    private static final List<DefaultSkin> DEFAULT_SKINS = List.of(
            new DefaultSkin("alex", PlayerModelType.SLIM),
            new DefaultSkin("noor", PlayerModelType.SLIM),
            new DefaultSkin("ari", PlayerModelType.WIDE),
            new DefaultSkin("sunny", PlayerModelType.SLIM),
            new DefaultSkin("makena", PlayerModelType.SLIM),
            new DefaultSkin("efe", PlayerModelType.SLIM),
            new DefaultSkin("zuri", PlayerModelType.WIDE),
            new DefaultSkin("kai", PlayerModelType.WIDE),
            new DefaultSkin("steve", PlayerModelType.WIDE));
    /** The first-person sample prepared by the world pass for this frame's hands, or null. */
    private static FirstPersonSample presampledFirstPerson;
    private static Map<String, Object> standardWideQueries;
    private static Map<String, Object> standardSlimQueries;

    private BedrockPlayerSkins() {
    }

    /** Accepts the same complete skin transport from direct connections and ViaProxy. */
    public static void accept(final Connection connection, final NativeSkinFragment fragment) {
        Minecraft.getInstance().execute(() -> {
            if (!isCurrent(connection)) {
                return;
            }
            if (skinConnection != connection) {
                SKIN_ASSEMBLER.clear();
                skinConnection = connection;
            }
            try {
                final SkinData skin = SKIN_ASSEMBLER.accept(fragment);
                if (skin != null) {
                    final UUID id = fragment.localPlayer()
                            ? Minecraft.getInstance().getConnection().getLocalGameProfile().id() : fragment.player();
                    accept(connection, id, skin);
                }
            } catch (final RuntimeException e) {
                SKIN_ASSEMBLER.clear();
                ViaFabricPlusBedrock.impl().logger().warn("Could not receive native player skin", e);
            }
        });
    }

    /** Installs a received or locally selected skin only in the connection that supplied it. */
    public static void accept(final Connection connection, final UUID playerUuid, final SkinData skin) {
        if (!FeelFeature.NATIVE_PLAYER_SKINS.enabled()) {
            return;
        }
        if (skin != null && skin.skinData() == null) {
            // Native draws a skin without image data, such as one the level restricts, as the default skin.
            Minecraft.getInstance().execute(() -> {
                if (!isCurrent(connection)) {
                    return;
                }
                if (FeelFeature.NATIVE_PLAYER_ANIMATIONS.enabled() || FeelFeature.NATIVE_ATTACHABLES.enabled()) {
                    installDefault(playerUuid);
                } else {
                    forget(playerUuid);
                }
            });
            return;
        }
        if (skin == null || !PlayerSkinGeometry.supportedImage(skin.skinData())) {
            return;
        }
        Minecraft.getInstance().execute(() -> {
            if (isCurrent(connection)) {
                install(playerUuid, skin);
            }
        });
    }

    static void installDefault(final UUID playerUuid) {
        final Appearance previous = APPEARANCES.get(playerUuid);
        if (previous != null && previous.source == null) {
            return;
        }
        forget(playerUuid);
        final int index = Integer.remainderUnsigned(playerUuid.toString().hashCode(), DEFAULT_SKINS.size());
        final DefaultSkin fallback = DEFAULT_SKINS.get(index);
        final boolean slim = fallback.model() == PlayerModelType.SLIM;
        // Default textures are shared, but animation and equipment state belong to one player.
        final Identifier id = textureId(playerUuid, "default");
        final PlayerSkin skin = PlayerSkin.insecure(new ClientAsset.ResourceTexture(id, fallback.texture()),
                null, null, fallback.model());
        remember(playerUuid, new Appearance(skin, skin, id, standardGeometry(slim), slim, id, null,
                List.of(), BedrockClassicOptions.EMPTY));
    }

    private static boolean isCurrent(final Connection connection) {
        final var listener = Minecraft.getInstance().getConnection();
        return connection.isConnected() && listener != null && listener.getConnection() == connection;
    }

    /** Creates a private menu appearance. Call and close it on the Minecraft thread. */
    public static Preview preview(final SkinData skin) throws IOException {
        if (skin == null || skin.skinData() == null || !PlayerSkinGeometry.supportedImage(skin.skinData())) {
            throw new IllegalArgumentException("Invalid skin preview");
        }
        final UUID id = UUID.randomUUID();
        final PlayerSkin installed = install(id, skin);
        if (installed == null) {
            throw new IOException("The skin preview geometry is unsupported");
        }
        PREVIEWS.add(id);
        return new Preview(id, installed);
    }

    private static void forget(final UUID playerUuid) {
        final Appearance previous = APPEARANCES.remove(playerUuid);
        if (previous != null) {
            PLAYER_BY_TEXTURE.remove(previous.bodyId);
            release(previous);
        }
    }

    private static PlayerSkin install(final UUID playerUuid, final SkinData skin) {
        // Servers republish player-list entries, and each entry carries the full skin again. An identical skin keeps
        // its installed textures, models and animation state instead of rebuilding them.
        final Appearance installed = APPEARANCES.get(playerUuid);
        if (installed != null && BedrockSkinImages.sameSkin(installed.source, skin)) {
            return installed.skin;
        }
        forget(playerUuid);
        final Geometry geometry = PlayerSkinGeometry.decodeSkin(skin);
        if (skin.persona() && geometry == null) {
            // A persona can contain a separate animated face or unsupported mesh
            // layout. Keep the Java player visible with its ordinary fallback.
            return null;
        }
        final Identifier bodyId = textureId(playerUuid, "body");
        register(bodyId, skin.skinData());
        final BufferedImage headImage = BedrockSkinImages.javaHeadTexture(skin.skinData(), geometry == null ? null : geometry.model());
        final Identifier headId = headImage == skin.skinData() ? bodyId : textureId(playerUuid, "head");
        if (!headId.equals(bodyId)) {
            register(headId, headImage);
        }
        final Identifier capeId = PlayerSkinGeometry.supportedImage(skin.capeData()) ? textureId(playerUuid, "cape") : null;

        if (capeId != null) {
            register(capeId, skin.capeData());
        }
        final List<AnimatedSurface> surfaces = new ArrayList<>();
        if (geometry != null) {
            for (final Surface surface : geometry.surfaces()) {
                final Identifier id =
                        textureId(playerUuid, "animation_" + surface.animation().type());
                final BedrockSkinAnimation animation = new BedrockSkinAnimation(surface.animation(), surface.model());
                register(id, animation.frame(0));
                surfaces.add(new AnimatedSurface(surface, id, animation));
            }
        }
        final boolean slim =
                "slim".equalsIgnoreCase(skin.armSize())
                        || PlayerSkinGeometry.geometryName(skin).toLowerCase(Locale.ROOT).contains("slim");
        final PlayerModelType modelType = slim ? PlayerModelType.SLIM : PlayerModelType.WIDE;
        final PlayerSkin playerSkin =
                PlayerSkin.insecure(
                        new ClientAsset.ResourceTexture(bodyId, bodyId),
                        capeId == null ? null : new ClientAsset.ResourceTexture(capeId, capeId),
                        null,
                        modelType);
        final Appearance appearance =
                new Appearance(
                        playerSkin,
                        headId.equals(bodyId) ? playerSkin : PlayerSkin.insecure(
                                new ClientAsset.ResourceTexture(headId, headId), null, null, modelType),
                        headId,
                        geometry,
                        slim,
                        bodyId,
                        capeId,
                        List.copyOf(surfaces),
                        options(skin));
        appearance.source = skin;
        remember(playerUuid, appearance);
        return playerSkin;
    }

    private static void remember(final UUID playerUuid, final Appearance appearance) {
        final var animations = BedrockClassicAssets.animations(appearance.options);
        appearance.animations = new BedrockPlayerAnimations(animations);
        animations.whenComplete((_, error) -> {
            if (error != null) {
                LOGGER.warn("Could not load native player animations", error);
            }
        });
        APPEARANCES.put(playerUuid, appearance);
        PLAYER_BY_TEXTURE.put(appearance.bodyId, playerUuid);
    }

    public static PlayerSkin skin(final UUID playerUuid, final PlayerSkin fallback) {
        final Appearance appearance = APPEARANCES.get(playerUuid);
        return appearance == null ? fallback : appearance.skin;
    }

    /** Supplies the square layout sampled by Java player glyphs and skull models. */
    public static PlayerSkin headSkin(final UUID playerUuid, final PlayerSkin fallback) {
        final Appearance appearance = APPEARANCES.get(playerUuid);
        return appearance == null ? fallback : appearance.headSkin;
    }

    public static boolean hasInstalledSkins() {
        return !APPEARANCES.isEmpty();
    }

    /** Returns options belonging to this installed skin, including standard player models. */
    public static BedrockClassicOptions options(final PlayerSkin skin) {
        if (skin == null || skin.body() == null) {
            return BedrockClassicOptions.EMPTY;
        }
        final UUID id = PLAYER_BY_TEXTURE.get(skin.body().id());
        final Appearance appearance = id == null ? null : APPEARANCES.get(id);
        return appearance == null ? BedrockClassicOptions.EMPTY : appearance.options;
    }

    private static BedrockClassicOptions options(final SkinData skin) {
        if (skin.skinResourcePatch() == null || skin.skinResourcePatch().isBlank()) {
            return BedrockClassicOptions.EMPTY;
        }
        try {
            return BedrockClassicOptions.read(com.google.gson.JsonParser.parseString(skin.skinResourcePatch()).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            ViaFabricPlusBedrock.impl().logger().warn("Failed to parse Bedrock skin options", e);
            return BedrockClassicOptions.EMPTY;
        }
    }

    public static AvatarRenderer<?> renderer(final UUID playerUuid) {
        if (!FeelFeature.NATIVE_PLAYER_SKINS.enabled()) {
            return null;
        }
        final Appearance appearance = APPEARANCES.get(playerUuid);
        final var nativeDefinition = serverDefinition();
        final ResourcePackStorage packs = nativeDefinition == null ? null : nativeDefinition.packs();
        final ServerResources resources = serverResources(nativeDefinition);
        final boolean serverPlayer = resources != null && resources.override();
        final boolean graphActive = resources != null;
        if (appearance != null && (appearance.serverPacks != packs || appearance.serverGraphActive != graphActive)) {
            appearance.releaseServerTextures();
            appearance.serverPacks = packs;
            appearance.serverMaterials = serverPlayer ? BedrockActorMaterialDefinitions.load(packs) : null;
            appearance.serverGraphActive = graphActive;
            appearance.serverControllers = null;
            appearance.serverSelection = null;
            appearance.serverActor = null;
            appearance.renderer = null;
            if (serverPlayer) {
                final var definition = packs.resources().entities().get("minecraft:player");
                appearance.serverControllers = new BedrockPlayerControllers(definition, packs.getRenderControllers().renderControllers());
            }
            if (graphActive && resources.graph() != null) {
                try {
                    appearance.serverActor = nativeDefinition.animation(appearance.options).playback();
                } catch (final IOException invalid) {
                    LOGGER.warn("Could not load native skin animation aliases", invalid);
                }
            }
        }
        final Geometry geometry = geometry(appearance, serverPlayer || BedrockEmotePlayback.playing(playerUuid) || actor(appearance) != null);
        if (appearance == null || geometry == null || rendererContext == null) {
            return null;
        }
        if (appearance.renderer == null || appearance.rendererEpoch != rendererEpoch) {
            final var surfaces = appearance.surfaces.stream().map(surface -> new BedrockPlayerRenderer.Surface(
                BedrockGeometry.playerModel(surface.geometry().model(), appearance.slim, surface.geometry().meshes()),
                surface.texture())).toList();
            appearance.renderer = BedrockPlayerLayerModels.construct(rendererContext, () -> new BedrockPlayerRenderer(rendererContext,
                BedrockGeometry.playerModel(geometry.model(), appearance.slim, geometry.meshes()),
                appearance.slim, surfaces));
            appearance.rendererEpoch = rendererEpoch;
        }
        return appearance.renderer;
    }

    private static BedrockEntityResources.Definition serverDefinition() {
        if (!FeelFeature.NATIVE_PLAYER_SKINS.enabled()) {
            return null;
        }
        return BedrockEntityResources.get(BedrockActorResources.get(), "minecraft:player");
    }

    private static ServerResources serverResources(final BedrockEntityResources.Definition definition) {
        final ResourcePackStorage packs = definition == null ? null : definition.packs();
        if (cachedServerPacks == packs) {
            return cachedServerResources;
        }
        cachedServerPacks = packs;
        cachedServerResources = null;
        if (packs == null || packs.resources().entities().get("minecraft:player") == null) {
            return null;
        }
        boolean override = false;
        for (final var pack : packs.getPackStackTopToBottom()) {
            if (!packs.isServerPack(pack)) {
                continue;
            }
            if (!pack.content().files("animations/", ".json").isEmpty()
                    || !pack.content().files("animation_controllers/", ".json").isEmpty()
                    || !pack.content().files("render_controllers/", ".json").isEmpty()) {
                override = true;
            }
            for (final String path : pack.content().files("entity/", ".json")) {
                final JsonObject entity = pack.content().getJson(path).getAsJsonObject("minecraft:client_entity");
                if (entity != null && "minecraft:player".equals(entity.getAsJsonObject("description").get("identifier").getAsString())) {
                    override = true;
                }
            }
        }

        BedrockActorAnimation graph = null;
        try {
            graph = definition.animation();
        } catch (final IOException e) {
            LOGGER.warn("Could not load the server's player animation graph", e);
        }
        cachedServerResources = new ServerResources(graph, override);
        return cachedServerResources;
    }

    private static Appearance appearance(final PlayerSkin skin) {
        final UUID id = skin == null || skin.body() == null ? null : PLAYER_BY_TEXTURE.get(skin.body().id());
        return id == null ? null : APPEARANCES.get(id);
    }

    private static BedrockPlayerControllers.Selection serverSelection(final AvatarRenderState state) {
        final Appearance appearance = appearance(state.skin);
        if (appearance == null || appearance.serverControllers == null) {
            return null;
        }
        final UUID player = PLAYER_BY_TEXTURE.get(appearance.bodyId);
        final var actor = BedrockActorState.state(player);
        final boolean emoting = BedrockActorQueries.isEmoting(player, actor);
        final var gui = BedrockGuiActorContext.frame(state);
        if (gui != null && gui.selection() != null) {
            return gui.selection();
        }
        if (gui == null && appearance.serverSelection != null && appearance.selectionAge == state.ageInTicks
                && appearance.selectionActor == actor && appearance.selectionEmoting == emoting) {
            return appearance.serverSelection;
        }
        try {
            // Native evaluates render controllers in the actor scope its scripts and animations just ran in. When this
            // frame already sampled the server player's graph, select there instead of running pre_animation again.
            if (gui == null && !emoting && appearance.serverActor != null && appearance.sampledState == state
                    && appearance.sampledAge == state.ageInTicks) {
                return cacheSelection(appearance, actor, emoting, state, appearance.serverActor.renderControllers(appearance.serverControllers));
            }
            final Map<String, Object> queries = new HashMap<>();
            queries.put("is_emoting", emoting);
            queries.put("mark_variant", actor == null ? 0 : actor.markVariant());
            queries.put("variant", actor == null ? 0 : actor.variant());
            queries.put("is_sneaking", state.isCrouching);
            queries.put("is_gliding", state.isFallFlying);
            queries.put("is_swimming", state.isVisuallySwimming);
            queries.put("is_riding", state.isPassenger);
            queries.put("is_alive", true);
            lookQueries(queries, state);
            queries.put("modified_move_speed", state.walkAnimationSpeed);
            queries.put("modified_distance_moved", state.walkAnimationPos);
            if (gui != null) {
                queries.put("is_in_ui", true);
            }
            final var selection = appearance.serverControllers.select(state.ageInTicks / 20F,
                    actor == null ? Map.of() : actor.properties(), queries,
                    Map.of("is_first_person", 0F, "is_paperdoll", 0F, "map_face_icon", 0F, "attack_time", state.swingAnimation,
                            "player_x_rotation", state.xRot, "player_y_rotation", state.yRot, "gliding_speed_value", Math.max(1, state.speedValue)), Map.of(), true);
            if (gui != null) {
                gui.selection(selection);
                return selection;
            }
            appearance.serverSelection = selection;
            appearance.selectionAge = state.ageInTicks;
            appearance.selectionActor = actor;
            appearance.selectionEmoting = emoting;
            return appearance.serverSelection;
        } catch (IOException | RuntimeException e) {
            if (!appearance.controllerError) {
                LOGGER.warn("Could not evaluate the server's player render controllers", e);
            }
            appearance.controllerError = true;
            return null;
        }
    }

    private static BedrockPlayerControllers.Selection cacheSelection(final Appearance appearance, final NativeActorMessage.Snapshot actor,
            final boolean emoting, final AvatarRenderState state, final BedrockPlayerControllers.Selection selection) {
        appearance.serverSelection = selection;
        appearance.selectionAge = state.ageInTicks;
        appearance.selectionActor = actor;
        appearance.selectionEmoting = emoting;
        return selection;
    }

    public static boolean serverBodyVisible(final AvatarRenderState state) {
        final var selection = serverSelection(state);
        return selection == null || selection.bodyVisible() && replacementBody(costumes(state, selection)) == null;
    }

    private static CostumeSurface replacementBody(final List<CostumeSurface> surfaces) {
        for (final var surface : surfaces) {
            if (surface.replacesBody()) {
                return surface;
            }
        }
        return null;
    }

    static List<CostumeSurface> costumes(final AvatarRenderState state) {
        return costumes(state, serverSelection(state));
    }

    private static List<CostumeSurface> costumes(final AvatarRenderState state, final BedrockPlayerControllers.Selection selection) {
        final Appearance appearance = appearance(state.skin);
        if (selection == null || appearance == null) {
            return List.of();
        }
        final List<CostumeSurface> surfaces = new ArrayList<>();
        final Set<CostumeKey> materials = new HashSet<>();
        for (final var surface : selection.surfaces()) {
            final var global = appearance.serverMaterials.material(surface.materials().getOrDefault("*", "")).orElse(null);
            // A uniform ordinary skin keeps its existing renderer; authored bone materials need their own draws.
            if (surface.nativeBody() && surface.materials().keySet().equals(Set.of("*"))
                    && (global == null || !global.masked())) {
                continue;
            }
            final boolean nativeBody = surface.geometry().equals("geometry.humanoid.custom") || surface.geometry().equals("geometry.humanoid.customSlim");
            // The skin's geometry replaces the player's default geometry, so it shadows the vanilla humanoid model.
            final Geometry skinGeometry = nativeBody ? geometry(appearance, true) : null;
            final var geometry = skinGeometry != null ? null : appearance.serverPacks.getModels().entityModels().get(surface.geometry());
            if (geometry == null && skinGeometry == null) {
                unresolvedCostume(appearance, "geometry", surface.geometry());
                continue;
            }
            final List<CostumeSurface> selected = new ArrayList<>();
            boolean complete = costumeDraws(appearance, surface, surface.geometry(),
                    geometry == null ? skinGeometry.model() : geometry,
                    geometry == null ? skinGeometry.meshes() : Map.of(), null, selected, materials);
            if (complete && surface.nativeBody()) {
                for (final var layer : appearance.surfaces) {
                    if (!costumeDraws(appearance, surface, "skin:" + layer.texture(), layer.geometry().model(),
                        layer.geometry().meshes(), layer.texture(), selected, materials)) {
                        complete = false;
                        break;
                    }
                }
            }
            if (complete) {
                surfaces.addAll(selected);
            }
        }
        // Animated material groups replace the current cache instead of retaining every historical bone subset.
        appearance.costumeModels.values().retainAll(surfaces.stream().map(CostumeSurface::model).toList());
        appearance.costumeMaterials.keySet().retainAll(materials);
        return List.copyOf(surfaces);
    }

    private static boolean costumeDraws(final Appearance appearance, final BedrockPlayerControllers.Surface surface,
            final String identity, final BedrockGeometryModel geometry, final Map<String, JsonObject> meshes,
            final Identifier primary, final List<CostumeSurface> draws, final Set<CostumeKey> activeMaterials) {
        final var visibility = costumeVisibility(surface);
        for (final var group : BedrockGeometry.partitionMaterials(geometry, meshes, surface.materials()).entrySet()) {
            final var material = appearance.serverMaterials.material(group.getKey()).orElse(null);
            final var modelKey = new CostumeModelKey(identity, group.getValue());
            final var model = appearance.costumeModels.computeIfAbsent(modelKey, _ ->
                    new BedrockPlayerCostumeModel(BedrockGeometry.playerModel(geometry, appearance.slim, meshes, group.getValue())));
            if (material == null) {
                if (surface.nativeBody()) {
                    unresolvedCostume(appearance, "material", group.getKey());
                    return false;
                }
                final Identifier texture = costumeTexture(appearance, surface.textures().getFirst(), surface.uv());
                if (texture == null) {
                    unresolvedCostume(appearance, "texture", surface.textures().getFirst());
                    return false;
                }
                draws.add(new CostumeSurface(model,
                        !group.getKey().contains("alphablend") && !group.getKey().contains("transfluent")
                                ? RenderTypes.entityCutout(texture)
                                : RenderTypes.entityTranslucent(texture), false, false, visibility));
                continue;
            }
            final var bindings = costumeTextures(appearance, surface, material);
            if (bindings == null) {
                return false;
            }
            final List<Identifier> textures = new ArrayList<>(bindings);
            if (primary != null) {
                textures.set(0, primary);
            }
            final var key = new CostumeKey(surface.controller(), modelKey);
            activeMaterials.add(key);
            draws.add(new CostumeSurface(model, costumeRenderType(appearance, key, List.copyOf(textures),
                    costumeMaterial(surface, material)), surface.ignoreLighting(), surface.nativeBody(), visibility));
        }
        return true;
    }

    static PlayerModel equipmentOwner(final AvatarRenderState state, final PlayerModel skin) {
        final var selection = serverSelection(state);
        if (selection == null) {
            return skin;
        }
        return equipmentOwner(state, skin, selection.bodyVisible(), costumes(state, selection));
    }

    static PlayerModel equipmentOwner(final AvatarRenderState state, final PlayerModel skin,
            final boolean bodyVisible, final List<CostumeSurface> surfaces) {
        if (surfaces.isEmpty()) {
            return skin;
        }
        // An accessory controller can precede the player. Only take its pose if the pack hides the body.
        final var surface = bodyVisible ? replacementBody(surfaces) : surfaces.getFirst();
        if (surface == null) {
            return skin;
        }
        // Every material model keeps all bone transforms, including bones without its surfaces.
        surface.model().setupAnim(new BedrockPlayerCostumeModel.Draw(state, surface.visibility()));
        return surface.model().player();
    }

    private static void unresolvedCostume(final Appearance appearance, final String kind, final String name) {
        if (appearance.unresolvedCostumes.add(kind + ':' + name)) {
            LOGGER.warn("Unresolved server player costume {}: {}", kind, name);
        }
    }

    private static RenderType costumeRenderType(final Appearance appearance,
            final CostumeKey key, final List<Identifier> textures, final SurfaceMaterial shading) {
        final boolean nether = BedrockActorRenderTypes.usesNetherLighting();
        var cached = appearance.costumeMaterials.get(key);
        if (cached == null || !cached.textures().equals(textures) || !cached.material().equals(shading) || cached.nether() != nether) {
            cached = new CostumeRenderType(textures, shading, nether, BedrockActorRenderTypes.create(textures, shading.material(),
                    shading.ignoreLighting(), shading.multiplier(), shading.uv(), nether));
            appearance.costumeMaterials.put(key, cached);
        }
        return cached.renderType();
    }

    private static BedrockActorAnimation.Visibility costumeVisibility(final BedrockPlayerControllers.Surface surface) {
        return new BedrockActorAnimation.Visibility(true, List.of(surface.visibility().stream()
                .map(rule -> new BedrockActorAnimation.PartVisibility(rule.compiled(), rule.visible())).toList()));
    }

    private static SurfaceMaterial costumeMaterial(final BedrockPlayerControllers.Surface surface,
                                                       final BedrockActorMaterialDefinitions.Material material) {
        final var uv = surface.uv();
        return new SurfaceMaterial(material, surface.ignoreLighting(), surface.lightMultiplier(),
                material.uvAnimation() ? new BedrockActorUvTransform(uv.offsetX(), uv.offsetY(), uv.scaleX(), uv.scaleY()) : BedrockActorUvTransform.IDENTITY);
    }

    private static List<Identifier> costumeTextures(final Appearance appearance, final BedrockPlayerControllers.Surface surface,
                                                     final BedrockActorMaterialDefinitions.Material material) {
        if (surface.textures().size() < material.textureCount()) {
            unresolvedCostume(appearance, "samplers", surface.controller());
            return null;
        }
        final List<Identifier> textures = new ArrayList<>();
        for (int index = 0; index < material.textureCount(); index++) {
            final String path = surface.textures().get(index);
            final Identifier texture = index == 0 && surface.nativeBody() ? appearance.skin.body().texturePath()
                    : costumeTexture(appearance, path, BedrockPlayerControllers.Uv.IDENTITY);
            if (texture == null) {
                unresolvedCostume(appearance, "texture", path);
                return null;
            }
            textures.add(texture);
        }
        return List.copyOf(textures);
    }

    private static Identifier costumeTexture(final Appearance appearance, final String path, final BedrockPlayerControllers.Uv uv) {
        final String key = path + ':' + uv;
        final Identifier cached = appearance.costumeTextures.get(key);
        if (cached != null) {
            return cached;
        }
        for (final var pack : appearance.serverPacks.getPackStackTopToBottom()) {
            final var resource = pack.content().getShortnameImage(path);
            if (resource == null) {
                continue;
            }
            final BufferedImage image = resource.getImage();
            if (!PlayerSkinGeometry.supportedImage(image)) {
                return null;
            }
            final int x = Math.round(uv.offsetX() * image.getWidth());
            final int y = Math.round(uv.offsetY() * image.getHeight());
            final int width = Math.round(uv.scaleX() * image.getWidth());
            final int height = Math.round(uv.scaleY() * image.getHeight());
            if (x < 0 || y < 0 || width < 1 || height < 1 || x + width > image.getWidth() || y + height > image.getHeight()) {
                return null;
            }
            final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "costumes/" + appearance.bodyId.getPath().replace('/', '_') + '/' + appearance.costumeTextures.size());
            register(id, image.getSubimage(x, y, width, height));
            appearance.costumeTextures.put(key, id);
            return id;
        }
        return null;
    }

    private static Geometry geometry(final Appearance appearance, final boolean animated) {
        if (appearance == null) {
            return null;
        }
        if (appearance.geometry != null) {
            return appearance.geometry;
        }
        if (!animated) {
            return null;
        }
        if (appearance.standardGeometry == null) {
            appearance.standardGeometry = standardGeometry(appearance.slim);
        }
        return appearance.standardGeometry;
    }

    static Geometry standardGeometry(final boolean slim) {
        final var definitions = BedrockVanillaSkins.geometry();
        final String name = "geometry.humanoid.custom" + (slim ? "Slim" : "");
        final var model = BedrockGeometryModel.fromJson(definitions).stream()
                .filter(value -> value.identifier().equals(name))
                .findFirst().orElse(null);
        return model == null ? null : new Geometry(model, Map.of(), List.of(),
                BedrockModelLocators.model(model, definitions.has("minecraft:geometry")));
    }

    private static BedrockActorAnimation.Playback actor(final Appearance appearance) {
        if (appearance != null && appearance.serverActor != null) {
            return appearance.serverActor;
        }
        return appearance == null ? null : appearance.animations.body();
    }

    public static BedrockActorAnimation.Visibility bodyVisibility(final UUID uuid) {
        final var gui = BedrockGuiActorContext.current();
        final var playback = gui == null ? actor(APPEARANCES.get(uuid)) : gui.playback(actor(APPEARANCES.get(uuid)));
        return playback == null ? BedrockActorAnimation.Visibility.UNSPECIFIED : playback.visibility();
    }

    private static BedrockActorAnimation.Playback firstPersonActor(final Appearance appearance) {
        return appearance == null ? null : appearance.animations.firstPerson(actor(appearance),
                ViaFabricPlusBedrock.impl().settings().alwaysUseJavaHand().isActive());
    }

    /** Samples the native actor graph once for the body and all of its attached surfaces. */
    public static Map<String, BedrockBoneAnimation.Transform> pose(
            final Avatar entity, final AvatarRenderState state, final float partialTick) {
        return pose(entity, state, partialTick, actorQueries(entity, state, partialTick));
    }

    public static Map<String, BedrockBoneAnimation.Transform> pose(final Avatar entity, final AvatarRenderState state,
            final float partialTick, final Map<String, Object> actorQueries) {
        final PendingPose pending = preparePose(entity, state, partialTick, actorQueries);
        pending.sample();
        return pending.finish();
    }

    /**
     * Prepares an avatar frame on the render thread. {@link PendingPose#sample} only advances this avatar's own
     * playback, so the samples of different avatars can run concurrently; {@link PendingPose#finish} then applies
     * effects and shared state on the render thread in extraction order.
     */
    public static PendingPose preparePose(final Avatar entity, final AvatarRenderState state,
            final float partialTick, final Map<String, Object> actorQueries) {
        final Appearance appearance = APPEARANCES.get(entity.getUUID());
        final var gui = BedrockGuiActorContext.current();
        if (gui != null) {
            return new PendingPose(guiPose(gui, appearance, entity, state, partialTick));
        }
        final var actor = actor(appearance);
        final List<BedrockActorAnimation.SoundCue> sounds = new ArrayList<>();
        final List<BedrockActorAnimation.ParticleCue> particles = new ArrayList<>();
        final boolean eventsEnabled = !Minecraft.getInstance().isPaused();
        final Geometry geometry = geometry(appearance, true);
        final Map<String, Object> queries = BedrockQueryLayer.of(actorQueries, geometry == null ? Map.of() : geometry.queries());
        if (appearance != null) {
            appearance.particleQueries = queries;
        }
        final var emote = BedrockEmotePlayback.sample(entity.getUUID(), entity.position(), queries, eventsEnabled, sound -> {
            if (actor != null) {
                final var cue = actor.soundCue(sound);
                if (cue != null) {
                    sounds.add(cue);
                }
            }
        }, particle -> {
            if (actor != null) {
                final var cue = actor.particleCue(particle);
                if (cue != null) {
                    particles.add(cue);
                }
            }
        });
        if (BedrockEmotePlayback.playing(entity.getUUID()) || !emote.isEmpty()) {
            playEffects(appearance, entity, state, emote, sounds, particles);
            return new PendingPose(emote);
        }
        if (actor == null || !FeelFeature.NATIVE_PLAYER_ANIMATIONS.enabled()) {
            return new PendingPose(Map.of());
        }
        actor.commands(BedrockActorState.animations(entity.getUUID()));
        final var frame = new BedrockActorAnimation.Frame(queries, actorVariables(entity, state, false));
        return new PendingPose(appearance, actor, entity, state, (System.nanoTime() - appearance.started) / 1_000_000_000F,
                frame.withParentSetup(BedrockPlayerAttachables.parentSetup(entity, state, frame, false, null, null)),
                eventsEnabled, sounds, particles);
    }

    private static Map<String, BedrockBoneAnimation.Transform> guiPose(final BedrockGuiActorContext gui,
            final Appearance appearance, final Avatar entity, final AvatarRenderState state, final float partialTick) {
        final var actor = gui.playback(actor(appearance));
        final Map<String, Object> queries = new HashMap<>(actorQueries(entity, state, partialTick));
        queries.put("is_in_ui", true);
        final Geometry geometry = geometry(appearance, true);
        if (geometry != null) {
            queries.putAll(geometry.queries());
        }
        final var emote = gui.emote().sample(entity.getUUID(), queries, sound -> {
            if (actor != null) {
                final var cue = actor.soundCue(sound);
                if (cue != null) {
                    gui.sound(cue);
                }
            }
        }, particle -> {
            if (actor != null) {
                final var cue = actor.particleCue(particle);
                if (cue != null) {
                    gui.particle(cue);
                }
            }
        });
        if (BedrockEmotePlayback.playing(entity.getUUID()) || !emote.isEmpty()) {
            return emote;
        }
        if (actor == null) {
            return Map.of();
        }
        actor.commands(BedrockActorState.animations(entity.getUUID()));
        final var frame = new BedrockActorAnimation.Frame(queries, actorVariables(entity, state, false));
        return actor.sample(gui.seconds(), frame.withParentSetup(BedrockPlayerAttachables.parentSetup(entity, state, frame, false, null, null)),
                true, gui::sound, gui::particle);
    }

    /** Haste or conduit power shorten the swing by their level. Otherwise mining fatigue lengthens it by twice its level. */
    static int modifiedSwingTicks(final int baseTicks, final int digSpeedAmplifier, final int fatigueAmplifier) {
        if (digSpeedAmplifier >= 0) {
            return baseTicks - (1 + digSpeedAmplifier);
        }
        return fatigueAmplifier >= 0 ? baseTicks + (1 + fatigueAmplifier) * 2 : baseTicks;
    }

    private static Map<String, Float> actorVariables(final Avatar entity, final AvatarRenderState state,
                                                     final boolean firstPerson) {
        final Map<String, Float> variables = new HashMap<>();
        final ItemStack useItem = entity.getUseItem();
        final ItemStack carriedItem = entity.getMainHandItem();
        variables.putAll(
                new BedrockItemAnimation.Use(
                        item(useItem, entity),
                        item(carriedItem, entity),
                        remainingUseTicks(entity),
                        action(carriedItem.getUseAnimation()))
                        .variables());
        variables.put("attack_time", state.swingAnimation);
        variables.put("player_x_rotation", state.xRot);
        variables.put("player_y_rotation", state.yRot);
        variables.put("gliding_speed_value", Math.max(1, state.speedValue));
        variables.put(
                "is_holding_right",
                state.rightHandItemStack == null || state.rightHandItemStack.isEmpty() ? 0F : 1F);
        variables.put(
                "is_holding_left",
                state.leftHandItemStack == null || state.leftHandItemStack.isEmpty() ? 0F : 1F);
        variables.put("swim_amount", state.swimAmount);
        variables.put("leftarmswim_amount", state.swimAmount);
        variables.put("rightarmswim_amount", state.swimAmount);
        variables.put("bob_animation", 1F);
        variables.put("is_first_person", firstPerson ? 1F : 0F);
        variables.put("is_paperdoll", 0F);
        variables.put("map_face_icon", 0F);
        return variables;
    }

    /** Keeps native first-person state local to hand submission, including nested submissions and failures. */
    public static void submitFirstPerson(final float partialTick, final AvatarRenderState state,
                                         final FirstPersonHandsAndItemsRenderState items,
                                         final Runnable submission) {
        final FirstPersonFrame previous = firstPersonFrame;
        try {
            firstPersonFrame = firstPersonFrame(state, items, partialTick);
            submission.run();
        } finally {
            firstPersonFrame = previous;
        }
    }

    /**
     * Prepares this frame's first-person sample during the world pass, so it samples on a worker with the avatars.
     * Returns null when the hands draw with Java or the body samples in the same pass, since the first-person playback
     * shares its graph with the body.
     */
    public static Runnable prepareFirstPerson(final AvatarRenderState state, final FirstPersonHandsAndItemsRenderState items,
                                              final float partialTick) {
        presampledFirstPerson = null;
        final var player = Minecraft.getInstance().player;
        if (player == null || state == null || BedrockFirstPersonItemRendering.usesJavaRenderer(items.mainHandItem, items.offHandItem)) {
            return null;
        }
        final FirstPersonSample sample = firstPersonSample(player, state, items, partialTick);
        if (sample == null) {
            return null;
        }
        presampledFirstPerson = sample;
        return sample::run;
    }

    private static FirstPersonSample firstPersonSample(final LocalPlayer player, final AvatarRenderState state,
                                                       final FirstPersonHandsAndItemsRenderState items,
                                                       final float partialTick) {
        final Appearance appearance = firstPersonAppearance(state);
        if (appearance == null) {
            return null;
        }
        final var source = firstPersonActor(appearance);
        if (appearance.firstPersonSource != source) {
            appearance.firstPersonSource = source;
            appearance.firstPersonActor = source.fork();
        }
        final Map<String, Object> firstPerson = new HashMap<>();
        firstPerson.put("is_first_person", true);
        firstPerson.put("is_spectator", state.isSpectator);
        final Geometry geometry = geometry(appearance, true);
        if (geometry != null) {
            firstPerson.putAll(geometry.queries());
        }
        // Layered instead of copied, since the frame would otherwise flatten the actor queries every frame.
        final Map<String, Object> queries = BedrockQueryLayer.owning(actorQueries(player, state, partialTick), firstPerson);
        final boolean viewBobbing = Minecraft.getInstance().options.bobView().get();
        final Map<String, Float> variables = actorVariables(player, state, true);
        variables.put("bob_animation", viewBobbing ? 1F : 0F);
        final var frame = BedrockFirstPersonInput.bind(
                new BedrockActorAnimation.Frame(queries, variables, Map.of("is_first_person", 1)),
                itemAnimation(player, items.mainHandItem, items.offHandItem), items.oldMainHandHeight,
                items.mainHandHeight, items.oldOffHandHeight, items.offHandHeight, partialTick);
        appearance.firstPersonActor.commands(BedrockActorState.animations(player.getUUID()));
        return new FirstPersonSample(state, items, partialTick, appearance, geometry, viewBobbing, frame,
                frame.withParentSetup(BedrockPlayerAttachables.parentSetup(player, state, frame, true, items.mainHandItem, items.offHandItem)));
    }

    private static FirstPersonFrame firstPersonFrame(final AvatarRenderState state,
                                                     final FirstPersonHandsAndItemsRenderState items,
                                                     final float partialTick) {
        final var player = Minecraft.getInstance().player;
        final FirstPersonSample presampled = presampledFirstPerson;
        presampledFirstPerson = null;
        if (player == null || BedrockFirstPersonItemRendering.usesJavaRenderer(items.mainHandItem, items.offHandItem)) {
            return null;
        }
        final FirstPersonSample sample;
        if (presampled != null && presampled.matches(state, items, partialTick)) {
            sample = presampled;
        } else {
            sample = firstPersonSample(player, state, items, partialTick);
            if (sample == null) {
                return null;
            }
            sample.run();
        }
        if (sample.failure != null) {
            throw sample.failure;
        }
        final Appearance appearance = sample.appearance;
        final Geometry geometry = sample.geometry;
        final boolean viewBobbing = sample.viewBobbing;
        final var frame = sample.frame;
        final var pose = sample.pose;
        final var camera = viewBobbing
                ? appearance.firstPersonCamera.sample(player.xRotO, player.getXRot(), player.yRotO, player.getYRot(),
                    partialTick, System.nanoTime() / 1_000_000_000D)
                : BedrockFirstPersonCamera.Rotation.ZERO;
        final var scale = appearance.firstPersonActor.scale();
        final var nativeState = BedrockActorState.state(player.getUUID());
        final HandSelection selection = appearance.serverControllers == null ? null : firstPersonCostumes(appearance, pose);
        final var visibility = selection == null ? appearance.firstPersonActor.visibility() : selection.visibility();
        if (geometry != null && appearance.firstPersonModels == null) {
            final List<FirstPersonSurface> surfaces = new ArrayList<>();
            surfaces.add(new FirstPersonSurface(BedrockGeometry.animatedModel(geometry.model(), geometry.meshes()), List.of(appearance.skin.body().texturePath())));
            for (final var surface : appearance.surfaces) {
                surfaces.add(new FirstPersonSurface(BedrockGeometry.animatedModel(surface.geometry().model(), surface.geometry().meshes()), List.of(surface.texture())));
            }
            appearance.firstPersonModels = List.copyOf(surfaces);
        }
        final List<FirstPersonSurface> draws = selection == null ? appearance.firstPersonModels : selection.surfaces();
        final boolean nativeDrawing = !state.isInvisible && visibility.specified() && draws != null && !draws.isEmpty();
        if (nativeDrawing && selection == null) {
            for (final var surface : draws) {
                surface.model.pose(pose);
                surface.model.visibility(visibility);
            }
        }
        final List<BedrockPlayerAttachables.Surface> attachables = nativeDrawing
                ? BedrockPlayerAttachables.firstPerson(player, state, partialTick, items.mainHandItem, items.offHandItem, frame,
                        appearance.firstPersonActor.variables()) : List.of();
        return new FirstPersonFrame(appearance.skin.body().texturePath(), visibility, camera,
                nativeDrawing ? draws : List.of(),
                attachables,
                nativeDrawing ? BedrockFirstPersonActor.root(BedrockFirstPersonActor.PLAYER_RENDER_HEIGHT, player.getScale() / 16F,
                        new Vector3f(scale.x(), scale.y(), scale.z()), false,
                        BedrockFirstPersonActor.global(player.deathTime, partialTick,
                                nativeState == null ? "" : nativeState.name(), player.getBbHeight())) : null);
    }

    private static HandSelection firstPersonCostumes(final Appearance appearance,
                                                     final Map<String, BedrockBoneAnimation.Transform> pose) {
        final List<FirstPersonSurface> draws = new ArrayList<>();
        final Set<FirstPersonCostumeKey> active = new HashSet<>();
        final List<List<BedrockActorAnimation.PartVisibility>> controllers = new ArrayList<>();
        try {
            final var selection = appearance.firstPersonActor.renderControllers(appearance.serverControllers);
            for (final var surface : selection.surfaces()) {
                final var visibility = costumeVisibility(surface);
                controllers.add(visibility.controllers().getFirst());
                final boolean skinModel = surface.geometry().equals("geometry.humanoid.custom") || surface.geometry().equals("geometry.humanoid.customSlim");
                final Geometry original = skinModel ? geometry(appearance, true) : null;
                final var geometry = original != null ? null : appearance.serverPacks.getModels().entityModels().get(surface.geometry());
                if (geometry == null && original == null) {
                    unresolvedCostume(appearance, "geometry", surface.geometry());
                    return null;
                }
                if (!firstPersonDraws(appearance, surface, surface.geometry(), geometry == null ? original.model() : geometry,
                        geometry == null ? original.meshes() : Map.of(), null, pose, visibility, draws, active)) {
                    return null;
                }
                if (surface.nativeBody()) {
                    for (final var layer : appearance.surfaces) {
                        if (!firstPersonDraws(appearance, surface, "skin:" + layer.texture(), layer.geometry().model(),
                            layer.geometry().meshes(), layer.texture(), pose, visibility, draws, active)) {
                            return null;
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException invalid) {
            if (!appearance.controllerError) {
                LOGGER.warn("Could not evaluate first-person player render controllers", invalid);
            }
            appearance.controllerError = true;
            return null;
        } finally {
            appearance.firstPersonCostumes.keySet().retainAll(active);
        }
        return new HandSelection(List.copyOf(draws), new BedrockActorAnimation.Visibility(true, List.copyOf(controllers)));
    }

    private static boolean firstPersonDraws(final Appearance appearance, final BedrockPlayerControllers.Surface surface,
            final String identity, final BedrockGeometryModel geometry, final Map<String, JsonObject> meshes,
            final Identifier primary, final Map<String, BedrockBoneAnimation.Transform> pose,
            final BedrockActorAnimation.Visibility visibility, final List<FirstPersonSurface> draws,
            final Set<FirstPersonCostumeKey> active) {
        for (final var group : BedrockGeometry.partitionMaterials(geometry, meshes, surface.materials()).entrySet()) {
            final var material = appearance.serverMaterials.material(group.getKey()).orElse(null);
            if (material == null) {
                unresolvedCostume(appearance, "material", group.getKey());
                return false;
            }
            final var bindings = costumeTextures(appearance, surface, material);
            if (bindings == null) {
                return false;
            }
            final List<Identifier> textures = new ArrayList<>(bindings);
            if (primary != null) {
                textures.set(0, primary);
            }
            final var key = new FirstPersonCostumeKey(surface.controller(), identity, List.copyOf(textures), group.getValue());
            active.add(key);
            final var draw = appearance.firstPersonCostumes.computeIfAbsent(key, _ -> new FirstPersonSurface(
                    BedrockGeometry.animatedModel(geometry, meshes, group.getValue()), List.copyOf(textures)));
            prepareFirstPerson(draw, pose, visibility, costumeMaterial(surface, material));
            draws.add(draw);
        }
        return true;
    }

    private static void prepareFirstPerson(final FirstPersonSurface surface, final Map<String, BedrockBoneAnimation.Transform> pose,
                                           final BedrockActorAnimation.Visibility visibility, final SurfaceMaterial material) {
        surface.model.pose(pose);
        surface.model.visibility(visibility);
        surface.material(material);
    }

    /** Submits the actor once before Java's per-hand item transforms. */
    public static void submitFirstPersonActor(final PoseStack poses, final SubmitNodeCollector collector,
                                              final int packedLight) {
        final var frame = firstPersonFrame;
        if (frame == null || frame.surfaces.isEmpty()) {
            return;
        }
        poses.pushPose();
        try {
            poses.mulPose(frame.root);
            for (int index = 0; index < frame.surfaces.size(); index++) {
                final var surface = frame.surfaces.get(index);
                collector.order(index == 0 ? 0 : 1).submitModelPart(surface.model.model().root(), poses, surface.material(),
                        BedrockActorRenderTypes.lightCoords(packedLight, surface.material.ignoreLighting()),
                        OverlayTexture.NO_OVERLAY, null);
            }
            final var owner = frame.surfaces.getFirst().model;
            for (final var surface : frame.attachables) {
                collector.order(1).submitModel(surface.model(), new BedrockPlayerAttachables.Draw(owner.deformations(),
                        owner.boneMatrices(), surface.bindings(), surface.selection(), surface.pose()), poses,
                        surface.renderType(), BedrockActorRenderTypes.lightCoords(packedLight, surface.selection().ignoreLighting()),
                        OverlayTexture.NO_OVERLAY, 0);
            }
        } finally {
            poses.popPose();
        }
    }

    public static boolean firstPersonItemSubmitted(final InteractionHand hand) {
        if (firstPersonFrame == null || firstPersonFrame.surfaces.isEmpty()) {
            return false;
        }
        final EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
        return firstPersonFrame.attachables.stream().anyMatch(surface -> surface.slot() == slot);
    }

    public static boolean firstPersonActorSubmitted() {
        return firstPersonFrame != null && !firstPersonFrame.surfaces.isEmpty();
    }

    public static float firstPersonRotation(final boolean pitch, final float fallback) {
        final var frame = firstPersonFrame;
        return frame == null ? fallback : pitch ? frame.camera.pitch() : frame.camera.yaw();
    }

    /** Applies native bobbing only when the submitted player uses our native actor graph. */
    public static boolean firstPersonBobbing(final AvatarRenderState state, final PoseStack poses, final float partialTick) {
        final var player = Minecraft.getInstance().player;
        if (!(player instanceof BedrockWalkingAnimation.Provider walking)
                || firstPersonAppearance(state) == null) {
            return false;
        }
        final var animation = walking.bedrockWalkingAnimation();
        poses.mulPose(animation.viewBobbing.matrix(animation.sample(partialTick), partialTick));
        return true;
    }

    /** Uses the native hand camera only for the matching, loaded actor appearance. */
    public static FirstPersonProjection firstPersonProjection(final AvatarRenderState state, final FogType fog,
                                                              final float partialTick) {
        if (firstPersonAppearance(state) == null) {
            return null;
        }
        final var client = Minecraft.getInstance();
        final var player = client.player;
        final float fov = BedrockFirstPersonProjection.fieldOfView(client.options.fovEffectScale().get() > 0,
                fog == FogType.WATER, player.getHealth() > 0, player.deathTime, partialTick);
        return new FirstPersonProjection(BedrockFirstPersonProjection.NEAR_PLANE, fov);
    }

    /** Uses native hand updates only for the matching, loaded actor appearance. */
    public static boolean hasNativeFirstPersonAppearance(final LocalPlayer player) {
        if (BedrockFirstPersonItemRendering.usesJavaRenderer(player.getMainHandItem(), player.getOffhandItem())) {
            return false;
        }
        return firstPersonAppearance(player.getUUID()) != null;
    }

    private static Appearance firstPersonAppearance(final AvatarRenderState state) {
        final var player = Minecraft.getInstance().player;
        if (player == null || state == null || state.id != player.getId()) {
            return null;
        }
        if (BedrockFirstPersonItemRendering.usesJavaRenderer(player.getMainHandItem(), player.getOffhandItem())) {
            return null;
        }
        return firstPersonAppearance(player.getUUID());
    }

    /** Keys the local appearance by player UUID; client skin mods can replace the texture returned by getSkin(). */
    private static Appearance firstPersonAppearance(final UUID uuid) {
        final Appearance appearance = APPEARANCES.get(uuid);
        return firstPersonActor(appearance) != null ? appearance : null;
    }

    static HandVisibility firstPersonHand(final Identifier texture, final boolean right, final boolean hasSleeve) {
        final var frame = firstPersonFrame;
        if (frame == null || !frame.texture.equals(texture)) {
            return new HandVisibility(true, hasSleeve);
        }
        return new HandVisibility(frame.visibility.visible(right ? "rightArm" : "leftArm"),
                hasSleeve && frame.visibility.visible(right ? "rightSleeve" : "leftSleeve"));
    }

    /**
     * Without a Bedrock appearance the owner keeps the default humanoid model. Native geometry queries then read the
     * standard humanoid geometry, whose bones have pivots and which declares no armor_offset locators.
     */
    static Map<String, Object> geometryQueries(final AvatarRenderState state) {
        final Geometry geometry = geometry(appearance(state.skin), true);
        if (geometry != null) {
            return geometry.queries();
        }
        final boolean slim = state.skin != null && state.skin.model() == PlayerModelType.SLIM;
        final Map<String, Object> standard = slim ? standardSlimQueries : standardWideQueries;
        if (standard != null) {
            return standard;
        }
        final Geometry fallback = standardGeometry(slim);
        final Map<String, Object> queries = fallback == null
                ? Map.of("get_root_locator_offset", (BedrockActorAnimation.Query) _ -> 0F) : fallback.queries();
        if (slim) {
            standardSlimQueries = queries;
        } else {
            standardWideQueries = queries;
        }
        return queries;
    }

    public static void extractPitch(final Avatar entity, final AvatarRenderState state, final float partialTick) {
        if (BedrockActorState.state(entity.getUUID()) == null) {
            return;
        }
        // Native queries interpolate the shortest angular delta without wrapping the published result.
        final float previousPitch = entity.getInterpolation() instanceof BedrockPlayerPitch history ? history.previousPitch() : entity.xRotO;
        state.xRot = previousPitch + partialTick * wrapAngle(entity.getXRot() - previousPitch);
    }

    private static float wrapAngle(final float angle) {
        float wrapped = (angle + 180F) % 360F;
        if (wrapped < 0F) {
            wrapped += 360F;
        }
        return wrapped - 180F;
    }

    static float targetYaw(final float relativeYaw) {
        final float wrapped = wrapAngle(relativeYaw);
        // Native MAXSS selects the lower bound for an unordered wrapped angle.
        return Float.isNaN(wrapped) ? -85F : Math.clamp(wrapped, -85F, 85F);
    }

    /**
     * The head look queries. query.target_y_rotation is the head yaw relative to the body. The inventory preview's
     * extracted state carries native's cursor head and body yaws, so the preview head turns by their difference as
     * well, not by the whole actor yaw.
     */
    static void lookQueries(final Map<String, Object> queries, final AvatarRenderState state) {
        queries.put("target_x_rotation", state.xRot);
        queries.put("head_x_rotation", BedrockPlayerQueries.headPitch(state.xRot));
        queries.put("target_y_rotation", targetYaw(state.yRot));
    }

    /** The actor queries for one avatar frame. Extract them once and pass them to the pose and its attachables. */
    public static Map<String, Object> actorQueries(final Avatar entity, final AvatarRenderState state, final float partialTick) {
        final Map<String, Object> queries = new HashMap<>();
        final UUID actorId = entity.getUUID();
        final var actorState = BedrockActorState.state(actorId);
        queries.putAll(BedrockActorQueries.equipmentAndVehicle(entity));
        queries.putAll(BedrockActorQueries.actorMotion(entity, partialTick));
        queries.put("is_emoting", BedrockActorQueries.isEmoting(actorId, actorState));
        if (BedrockGuiActorContext.current() != null) {
            queries.put("is_in_ui", true);
        }
        queries.put("life_time", state.ageInTicks / 20F);
        queries.put("frame_alpha", partialTick);
        queries.put("is_alive", entity.isAlive());
        final var owner = BedrockActorState.lifetime(actorId);
        queries.put("spellcolor", (BedrockActorAnimation.Query) _ -> BedrockActorState.spellColor(actorId, owner));
        queries.put("is_on_ground", entity.onGround());
        // Cached actor scopes must retain frame values rather than their weakly keyed avatar.
        queries.put("is_in_water", entity.isInWater());
        queries.put("ground_speed", BedrockActorQueries.groundSpeed(BedrockActorQueries.positionDelta(entity)));
        queries.put("is_sneaking", state.isCrouching);
        queries.put("is_riding", state.isPassenger);
        // Remote players keep their native SLEEPING and SWIMMING flags from nativeState. The Java swimming pose also
        // covers crawling. Java state stands in for the local player and for players without a native snapshot.
        if (actorState == null || actorState.localPlayer()) {
            queries.put("is_sleeping", entity.isSleeping());
            queries.put("is_swimming", state.isVisuallySwimming);
        }
        queries.put("is_gliding", state.isFallFlying);
        queries.put(
                "is_charging",
                BedrockActorState.isCharging(entity.getUUID()));
        queries.put("blocking", BedrockActorState.isBlocking(entity.getUUID(), entity.isBlocking()));
        queries.put("shield_blocking_bob", BedrockActorState.shieldBlockingBob(entity.getUUID(), partialTick));
        lookQueries(queries, state);
        queries.put("body_y_rotation", state.bodyRot);
        queries.put("walk_distance", entity instanceof BedrockWalkingAnimation.Provider walking
                ? walking.bedrockWalkingAnimation().sample(partialTick) : 0F);
        queries.put("modified_distance_moved", state.walkAnimationPos);
        queries.put("modified_move_speed", Math.min(state.walkAnimationSpeed, 1F));
        // Target 1.26.60.5 query.sleep_rotation (0x142cba400) maps the bed direction S, W, N, E to 90, 0, 270, 180.
        queries.put(
                "sleep_rotation",
                state.bedOrientation == null ? 0F : (float) Math.floorMod(90 - (int) state.bedOrientation.toYRot(), 360));
        // query.has_cape (0x142cb9140) is 1 for a player whose skin carries cape data.
        queries.put("has_cape", state.skin != null && state.skin.cape() != null);
        final Minecraft client = Minecraft.getInstance();
        if (client != null) {
            queries.put("distance_from_camera", (float) client.gameRenderer.mainCamera().position().distanceTo(entity.getPosition(partialTick)));
        }
        queries.put("cape_flap_amount", Math.clamp(state.capeFlap / 32F, 0, 1));
        final boolean mainRight = entity.getMainArm() == HumanoidArm.RIGHT;
        queries.putAll(
                itemAnimation(entity,
                        mainRight ? state.rightHandItemStack : state.leftHandItemStack,
                        mainRight ? state.leftHandItemStack : state.rightHandItemStack)
                        .queries());
        // Target 1.26.60.5 query.modified_swing_duration (0x143f6d7f0, helper 0x142c24e10) applies haste or conduit power
        // and mining fatigue to the held item's swing ticks, like Java's LivingEntity.getModifiedSwingDuration.
        if (queries.get("base_swing_duration") instanceof Float base) {
            queries.put("modified_swing_duration", modifiedSwingTicks(Math.round(base / 0.05F),
                    MobEffectUtil.hasDigSpeed(entity) ? MobEffectUtil.getDigSpeedAmplification(entity) : -1,
                    entity.hasEffect(MobEffects.MINING_FATIGUE) ? entity.getEffect(MobEffects.MINING_FATIGUE).getAmplifier() : -1) * 0.05F);
        }
        queries.putAll(equipmentQueries(entity));
        queries.put("is_using_item", entity.isUsingItem());
        final double deltaX = entity.getX() - entity.xo;
        final double deltaY = entity.getY() - entity.yo;
        final double deltaZ = entity.getZ() - entity.zo;
        queries.put(
                "position_delta",
                (BedrockActorAnimation.Query)
                        arguments ->
                // Target 1.26.60.5 query.position_delta (0x142cba170) needs exactly one index.
                switch (arguments.size() != 1 || !(arguments.getFirst() instanceof Number index)
                                        ? -1
                                        : index.intValue()) {
                    case 0 -> deltaX;
                    case 1 -> deltaY;
                    case 2 -> deltaZ;
                    default -> 0D;
                });
        // Frame values replace the snapshot's native state, which is shared instead of copied for every frame.
        return BedrockQueryLayer.owning(BedrockActorQueries.nativeState(actorState), queries);
    }

    private static void playEffects(
            final Appearance appearance, final Avatar entity, final AvatarRenderState state,
            final Map<String, BedrockBoneAnimation.Transform> pose, final List<BedrockActorAnimation.SoundCue> sounds,
            final List<BedrockActorAnimation.ParticleCue> particles) {
        if (appearance == null) {
            return;
        }
        if (sounds.isEmpty() && particles.isEmpty() && appearance.soundModel == null) {
            return;
        }
        final Geometry geometry = geometry(appearance, true);
        if (geometry != null && appearance.soundModel == null) {
            appearance.soundModel = BedrockGeometry.animatedModel(geometry.model(), geometry.meshes());
        }
        if (appearance.soundModel != null) {
            appearance.soundModel.pose(pose);
        }
        for (final var sound : sounds) {
            sound.play(effectPosition(appearance, geometry, entity, state.bodyRot, sound.locator()));
        }
        final var world = entity.level();
        final var registryOwner = BedrockActorState.lifetime(entity.getUUID());
        for (final var particle : particles) {
            if (particle.attached()) {
                particle.play(Vec3.ZERO,
                        () -> Minecraft.getInstance().level != world || entity.isRemoved() && registryOwner == null
                                || registryOwner != null && !registryOwner.equals(BedrockActorState.lifetime(entity.getUUID()))
                                ? null : particleAttachment(appearance, geometry, entity, particle.locator()));
            } else {
                final var position = effectPosition(appearance, geometry, entity, state.bodyRot, particle.locator());
                particle.play(position, null);
            }
        }
    }

    private static BedrockParticleAttachment particleAttachment(
            final Appearance appearance, final Geometry geometry, final Avatar entity, final String name) {
        final float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        final float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        final var position = entity.getPosition(partialTick);
        final var locator = geometry == null ? null : geometry.locators().get(name);
        final var world = locator == null || appearance.soundModel == null ? null
                : appearance.soundModel.worldLocator(locator, position, yaw);
        if (entity.isRemoved()) {
            return BedrockParticleAttachment.registry(new Vec3(entity.xo, entity.yo, entity.zo),
                    entity.position(), entity.yBodyRotO, entity.yBodyRot, partialTick, world);
        }
        return new BedrockParticleAttachment(position, yaw, world, entity.getBoundingBox(),
                BedrockActorQueries.sample(entity, BedrockActorState.state(entity.getUUID()), appearance.particleQueries));
    }

    private static Vec3 effectPosition(
            final Appearance appearance, final Geometry geometry, final Avatar entity, final float bodyRot,
            final String name) {
        var position = entity.position();
        final var locator = geometry == null ? null : geometry.locators().get(name);
        final var local = locator == null || appearance.soundModel == null ? null : appearance.soundModel.locator(locator);
        if (local != null) {
            // Match the world model's X/Y flip, floor origin, pixel units, and body yaw.
            local.set(-local.x, 24 - local.y, local.z).div(16)
                    .rotateY((float) Math.toRadians(180 - bodyRot));
            position = position.add(local.x, local.y, local.z);
        }
        return position;
    }

    private static BedrockItemAnimation.Action action(final ItemUseAnimation animation) {
        return switch (animation) {
            case TRIDENT -> BedrockItemAnimation.Action.TRIDENT;
            case SPYGLASS -> BedrockItemAnimation.Action.SPYGLASS;
            case TOOT_HORN -> BedrockItemAnimation.Action.GOAT_HORN;
            case BRUSH -> BedrockItemAnimation.Action.BRUSH;
            default -> BedrockItemAnimation.Action.OTHER;
        };
    }

    /** Native equipment queries such as equipped_item_any_tag read the same slots for players and mobs. */
    static Map<String, Object> equipmentQueries(final LivingEntity entity) {
        return BedrockItemAnimation.equipmentQueries(Map.of(
                "slot.weapon.mainhand", item(entity.getMainHandItem(), entity),
                "slot.weapon.offhand", item(entity.getOffhandItem(), entity),
                "slot.armor.head", item(entity.getItemBySlot(EquipmentSlot.HEAD), entity),
                "slot.armor.chest", item(entity.getItemBySlot(EquipmentSlot.CHEST), entity),
                "slot.armor.legs", item(entity.getItemBySlot(EquipmentSlot.LEGS), entity),
                "slot.armor.feet", item(entity.getItemBySlot(EquipmentSlot.FEET), entity),
                "slot.armor.body", item(entity.getItemBySlot(EquipmentSlot.BODY), entity)));
    }

    private static BedrockItemAnimation.Item item(final ItemStack stack, final LivingEntity entity) {
        if (stack == null || stack.isEmpty()) {
            return BedrockItemAnimation.Item.EMPTY;
        }
        final var metadata = BedrockItemMetadata.get(stack.get(DataComponents.CUSTOM_DATA));
        return BedrockItemAnimation.Item.fromIdentifiers(
                metadata.identifier(), BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(),
                stack.getItem() instanceof CrossbowItem ? BedrockFirstPersonItemRendering.crossbowDuration(stack) : stack.getUseDuration(entity),
                CrossbowItem.isCharged(stack), metadata.animation());
    }

    private static BedrockItemAnimation itemAnimation(final Avatar entity, final ItemStack renderedMainHand,
                                                     final ItemStack renderedOffHand) {
        return new BedrockItemAnimation(item(entity.getMainHandItem(), entity), item(entity.getOffhandItem(), entity),
                item(renderedMainHand, entity), item(renderedOffHand, entity), remainingUseTicks(entity));
    }

    /**
     * Native held-item queries read the main-hand item's use duration on every living actor, including mobs whose
     * animations pose an item that Java does not render.
     */
    static Map<String, Object> heldItemQueries(final LivingEntity entity) {
        final var main = item(entity.getMainHandItem(), entity);
        final var off = item(entity.getOffhandItem(), entity);
        return new BedrockItemAnimation(main, off, main, off, remainingUseTicks(entity)).queries();
    }

    private static int remainingUseTicks(final LivingEntity entity) {
        final ItemStack active = entity.getUseItem();
        if (active == null) {
            return 0;
        }
        return BedrockItemAnimation.remainingTicks(item(active, entity).maxUseTicks(),
                active.getUseDuration(entity), entity.getUseItemRemainingTicks(), entity.isUsingItem());
    }

    public static AvatarRenderer<?> renderer(final PlayerSkin skin, final float ageInTicks) {
        if (skin == null || skin.body() == null) {
            return null;
        }
        final UUID playerUuid = PLAYER_BY_TEXTURE.get(skin.body().id());
        if (playerUuid == null) {
            return null;
        }
        final AvatarRenderer<?> renderer = renderer(playerUuid);
        final Appearance appearance = APPEARANCES.get(playerUuid);
        if (renderer != null) {
            for (final AnimatedSurface surface : appearance.surfaces) {
                surface.animation().update(surface.texture(), ageInTicks / 20F);
            }
        }
        return renderer;
    }

    public static Model.Simple previewModel(final Identifier texture) {
        final UUID id = PLAYER_BY_TEXTURE.get(texture);
        final Appearance appearance = id == null ? null : APPEARANCES.get(id);
        final var actor = actor(appearance);
        final Geometry geometry =
                geometry(
                        appearance,
                        actor != null || appearance != null && appearance.playback != null);
        if (appearance == null || geometry == null) {
            return null;
        }
        if (appearance.previewModel == null) {
            appearance.previewModel =
                    BedrockGeometry.animatedModel(geometry.model(), geometry.meshes());
        }
        appearance.previewPose = Map.of();
        if (actor != null) {
            if (appearance.previewSource != actor) {
                appearance.previewSource = actor;
                appearance.previewActor = actor.fork();
            }
            final Map<String, Float> variables =
                    Map.of(
                            "is_paperdoll",
                            1F,
                            "is_first_person",
                            0F,
                            "map_face_icon",
                            0F,
                            "gliding_speed_value",
                            1F);
            appearance.previewPose =
                    appearance.previewActor.sample(
                            (System.nanoTime() - appearance.started) / 1_000_000_000F,
                            new BedrockActorAnimation.Frame(previewQueries(geometry), variables));
        }
        if (appearance.playback != null) {
            final PreviewPlayback playback = appearance.playback;
            final float elapsed = (System.nanoTime() - playback.started()) / 1_000_000_000F;
            final var pose = playback.sample().sample(elapsed, Map.of());
            if (playback.sample().stopped()) {
                appearance.playback = null;
            } else if (!pose.isEmpty()) {
                appearance.previewPose = pose;
            }
        }
        appearance.previewModel.pose(appearance.previewPose);
        appearance.previewModel.visibility(appearance.previewActor == null ? BedrockActorAnimation.Visibility.UNSPECIFIED
                : appearance.previewActor.visibility());
        return appearance.previewModel.model();
    }

    private static Map<String, Object> previewQueries(final Geometry geometry) {
        final Map<String, Object> queries = new HashMap<>(geometry.queries());
        queries.put("is_alive", true);
        queries.put("frame_alpha", Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        return Map.copyOf(queries);
    }

    /** Supplies the additional animated surfaces in the same pose as a menu's primary skin. */
    public static List<PreviewSurface> previewSurfaces(final Identifier texture) {
        final UUID id = PLAYER_BY_TEXTURE.get(texture);
        final Appearance appearance = id == null ? null : APPEARANCES.get(id);
        if (appearance == null || appearance.surfaces.isEmpty()) {
            return List.of();
        }
        if (appearance.previewSurfaces == null) {
            appearance.previewSurfaces = appearance.surfaces.stream().map(surface -> new PreviewSurface(
                BedrockGeometry.animatedModel(surface.geometry().model(), surface.geometry().meshes()),
                surface.texture())).toList();
        }
        final float lifeTime = (System.nanoTime() - appearance.started) / 1_000_000_000F;
        for (final AnimatedSurface surface : appearance.surfaces) {
            surface.animation().update(surface.texture(), lifeTime);
        }
        for (final PreviewSurface surface : appearance.previewSurfaces) {
            surface.animatedModel().pose(appearance.previewPose);
        }
        return appearance.previewSurfaces;
    }

    public static void rendererContext(final EntityRendererProvider.Context context) {
        BedrockActorResources.prepare(Minecraft.getInstance().getResourceManager());
        final var client = Minecraft.getInstance();
        rendererContext = BedrockPlayerLayerModels.context(context, client.getAtlasManager(), client.getPalettedTextureManager());
        rendererEpoch++;
        BedrockPlayerAttachables.clear();
    }

    /**
     * Releases appearances whose player left. Servers send a player's skin through the player list, and lobby NPCs
     * stay in the level after their list entry is removed, so an appearance lives while either holds its UUID. A skin
     * can arrive before its list entry or entity, so only an absence that lasts {@link #ABSENT_TICKS} releases it.
     * Without this, every player who passed through a busy lobby kept its textures, models and actor graph.
     */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(BedrockPlayerSkins::prune);
    }

    private static void prune(final Minecraft client) {
        if (APPEARANCES.isEmpty() || ++pruneTick % 20 != 0) {
            return;
        }
        final var connection = client.getConnection();
        final var level = client.level;
        final var iterator = APPEARANCES.entrySet().iterator();
        while (iterator.hasNext()) {
            final var entry = iterator.next();
            final UUID id = entry.getKey();
            final Appearance appearance = entry.getValue();
            if (PREVIEWS.contains(id) || connection != null && connection.getPlayerInfo(id) != null
                    || level != null && level.getPlayerByUUID(id) != null) {
                appearance.absentSince = -1;
                continue;
            }
            if (appearance.absentSince < 0) {
                appearance.absentSince = pruneTick;
            } else if (pruneTick - appearance.absentSince >= ABSENT_TICKS) {
                iterator.remove();
                PLAYER_BY_TEXTURE.remove(appearance.bodyId);
                release(appearance);
            }
        }
    }

    public static void clear() {
        BedrockActorResources.clear();
        BedrockPlayerAttachables.clear();
        APPEARANCES.values().forEach(BedrockPlayerSkins::release);
        APPEARANCES.clear();
        PLAYER_BY_TEXTURE.clear();
        BedrockItemMetadata.clear();
        SKIN_ASSEMBLER.clear();
        skinConnection = null;
        cachedServerPacks = null;
        cachedServerResources = null;
    }

    private static void release(final Appearance appearance) {
        final var textureManager = Minecraft.getInstance().getTextureManager();
        textureManager.release(appearance.bodyId);
        if (!appearance.headId.equals(appearance.bodyId)) {
            textureManager.release(appearance.headId);
        }
        if (appearance.capeId != null) {
            textureManager.release(appearance.capeId);
        }
        for (final AnimatedSurface surface : appearance.surfaces) {
            textureManager.release(surface.texture());
        }
        appearance.releaseServerTextures();
    }

    private static Identifier textureId(final UUID playerUuid, final String kind) {
        return Identifier.fromNamespaceAndPath(
                "viafabricplus-bedrock", "skins/" + playerUuid + '/' + kind);
    }

    private static void register(final Identifier id, final BufferedImage image) {
        final int width = image.getWidth();
        final NativeImage nativeImage = new NativeImage(width, image.getHeight(), false);
        // One bulk read avoids a temporary pixel array for every getRGB(x, y) call.
        final int[] pixels = BedrockSkinImages.abgrPixels(image);
        for (int index = 0; index < pixels.length; index++) {
            nativeImage.setPixelABGR(index % width, index / width, pixels[index]);
        }
        Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, nativeImage));
    }

    // Bedrock 1.26.70.3 selects one model per character, including its arm width.
    private record DefaultSkin(Identifier texture, PlayerModelType model) {
        DefaultSkin(final String name, final PlayerModelType model) {
            this(Identifier.withDefaultNamespace("textures/entity/player/"
                    + (model == PlayerModelType.SLIM ? "slim/" : "wide/") + name + ".png"), model);
        }
    }

    public record Preview(UUID id, PlayerSkin skin) implements AutoCloseable {
        public void play(final BedrockBoneAnimation animation) {
            final Appearance appearance = APPEARANCES.get(this.id);
            if (appearance != null) {
                appearance.playback = new PreviewPlayback(animation, animation.playback(), System.nanoTime());
            }
        }

        public void stop() {
            final Appearance appearance = APPEARANCES.get(this.id);
            if (appearance != null) {
                appearance.playback = null;
            }
        }

        @Override
        public void close() {
            PREVIEWS.remove(this.id);
            final Appearance appearance = APPEARANCES.remove(this.id);
            if (appearance != null) {
                PLAYER_BY_TEXTURE.remove(appearance.bodyId);
                release(appearance);
            }
        }
    }

    private record ServerResources(BedrockActorAnimation graph, boolean override) {
    }

    record CostumeSurface(BedrockPlayerCostumeModel model,
                          RenderType renderType, boolean ignoreLighting, boolean replacesBody, BedrockActorAnimation.Visibility visibility) {
    }

    private record CostumeModelKey(String geometry, Set<String> bones) {
    }

    private record CostumeKey(String controller, CostumeModelKey model) {
    }

    private record CostumeRenderType(List<Identifier> textures, SurfaceMaterial material, boolean nether,
                                     RenderType renderType) {
    }

    /** One avatar frame split around its playback sample. */
    public static final class PendingPose {
        private final Appearance appearance;
        private final BedrockActorAnimation.Playback actor;
        private final Avatar entity;
        private final AvatarRenderState state;
        private final float time;
        private final BedrockActorAnimation.Frame frame;
        private final boolean eventsEnabled;
        private final List<BedrockActorAnimation.SoundCue> sounds;
        private final List<BedrockActorAnimation.ParticleCue> particles;
        private Map<String, BedrockBoneAnimation.Transform> pose;
        private RuntimeException failure;
        private BedrockPlayerControllers.Selection selection;

        PendingPose(final Map<String, BedrockBoneAnimation.Transform> pose) {
            this(null, null, null, null, 0, null, false, null, null);
            this.pose = pose;
        }

        private PendingPose(final Appearance appearance, final BedrockActorAnimation.Playback actor, final Avatar entity,
                            final AvatarRenderState state, final float time, final BedrockActorAnimation.Frame frame,
                            final boolean eventsEnabled, final List<BedrockActorAnimation.SoundCue> sounds,
                            final List<BedrockActorAnimation.ParticleCue> particles) {
            this.appearance = appearance;
            this.actor = actor;
            this.entity = entity;
            this.state = state;
            this.time = time;
            this.frame = frame;
            this.eventsEnabled = eventsEnabled;
            this.sounds = sounds;
            this.particles = particles;
        }

        /** Advances this avatar's playback. Cues are collected, not played, so this may run off the render thread. */
        public void sample() {
            if (this.actor == null) {
                return;
            }
            try {
                this.pose = this.actor.sample(this.time, this.frame, this.eventsEnabled, this.sounds::add, this.particles::add);
            } catch (final RuntimeException failure) {
                this.failure = failure;
                return;
            }
            // Server render controllers select in the scope this sample just left, so they run on the same worker.
            if (this.appearance.serverActor == this.actor && this.appearance.serverControllers != null) {
                try {
                    this.selection = this.actor.renderControllers(this.appearance.serverControllers);
                } catch (final IOException | RuntimeException _) {
                    // Submission selects again and reports the error once.
                }
            }
        }

        /** Applies the sampled frame on the render thread and returns its pose. */
        public Map<String, BedrockBoneAnimation.Transform> finish() {
            if (this.failure != null) {
                throw this.failure;
            }
            if (this.actor == null) {
                return this.pose;
            }
            this.appearance.sampledState = this.state;
            this.appearance.sampledAge = this.state.ageInTicks;
            if (this.selection != null && appearance(this.state.skin) == this.appearance) {
                final UUID player = PLAYER_BY_TEXTURE.get(this.appearance.bodyId);
                final var actorState = BedrockActorState.state(player);
                final boolean emoting = BedrockActorQueries.isEmoting(player, actorState);
                if (!emoting) {
                    cacheSelection(this.appearance, actorState, false, this.state, this.selection);
                }
            }
            BedrockPlayerAttachables.ownerVariables(this.entity, this.actor.variables());
            playEffects(this.appearance, this.entity, this.state, this.pose, this.sounds, this.particles);
            return this.pose;
        }
    }

    /** One first-person playback sample with the inputs it was prepared for. */
    private static final class FirstPersonSample implements Runnable {
        private final AvatarRenderState state;
        private final FirstPersonHandsAndItemsRenderState items;
        private final float partialTick;
        private final Appearance appearance;
        private final BedrockActorAnimation.Playback actor;
        private final Geometry geometry;
        private final boolean viewBobbing;
        private final BedrockActorAnimation.Frame frame;
        private final BedrockActorAnimation.Frame input;
        private final float time;
        private Map<String, BedrockBoneAnimation.Transform> pose;
        private RuntimeException failure;

        private FirstPersonSample(final AvatarRenderState state, final FirstPersonHandsAndItemsRenderState items,
                                  final float partialTick, final Appearance appearance, final Geometry geometry,
                                  final boolean viewBobbing, final BedrockActorAnimation.Frame frame,
                                  final BedrockActorAnimation.Frame input) {
            this.state = state;
            this.items = items;
            this.partialTick = partialTick;
            this.appearance = appearance;
            this.actor = appearance.firstPersonActor;
            this.geometry = geometry;
            this.viewBobbing = viewBobbing;
            this.frame = frame;
            this.input = input;
            this.time = (System.nanoTime() - appearance.started) / 1_000_000_000F;
        }

        @Override
        public void run() {
            try {
                this.pose = this.actor.sample(this.time, this.input, false, null, null);
            } catch (final RuntimeException error) {
                this.failure = error;
            }
        }

        private boolean matches(final AvatarRenderState state, final FirstPersonHandsAndItemsRenderState items,
                                final float partialTick) {
            return this.pose != null && this.state == state && this.items == items && this.partialTick == partialTick
                    && this.appearance.firstPersonActor == this.actor;
        }
    }

    private record FirstPersonCostumeKey(String controller, String geometry, List<Identifier> textures, Set<String> bones) {
    }

    private record HandSelection(List<FirstPersonSurface> surfaces, BedrockActorAnimation.Visibility visibility) {
    }

    public record FirstPersonProjection(float nearPlane, float fieldOfView) {
    }

    record HandVisibility(boolean arm, boolean sleeve) {
    }

    private static final class FirstPersonSurface {
        private final BedrockAnimatedModel model;
        private final List<Identifier> textures;
        private final Map<Boolean, RenderType> materials = new HashMap<>();
        private SurfaceMaterial material = SurfaceMaterial.DEFAULT;

        private FirstPersonSurface(final BedrockAnimatedModel model, final List<Identifier> textures) {
            this.model = model;
            this.textures = List.copyOf(textures);
        }

        private void material(final SurfaceMaterial material) {
            if (!this.material.equals(material)) {
                this.materials.clear();
            }
            this.material = material;
        }

        private RenderType material() {
            return this.materials.computeIfAbsent(BedrockActorRenderTypes.usesNetherLighting(), nether ->
                    BedrockActorRenderTypes.create(this.textures, this.material.material(), this.material.ignoreLighting(), this.material.multiplier(), this.material.uv(), nether));
        }
    }

    private record SurfaceMaterial(BedrockActorMaterialDefinitions.Material material, boolean ignoreLighting,
                                       float multiplier, BedrockActorUvTransform uv) {
        private static final SurfaceMaterial DEFAULT = new SurfaceMaterial(BedrockActorMaterialDefinitions.Material.CUTOUT, false, 1F, BedrockActorUvTransform.IDENTITY);
    }

    private record FirstPersonFrame(Identifier texture, BedrockActorAnimation.Visibility visibility,
                                    BedrockFirstPersonCamera.Rotation camera, List<FirstPersonSurface> surfaces,
                                    List<BedrockPlayerAttachables.Surface> attachables, Matrix4f root) {
    }

    public record PreviewSurface(BedrockAnimatedModel animatedModel, Identifier texture) {
        public Model.Simple model() {
            return this.animatedModel.model();
        }
    }

    private record PreviewPlayback(BedrockBoneAnimation animation, BedrockBoneAnimation.Playback sample, long started) {
    }

    private record AnimatedSurface(Surface geometry, Identifier texture, BedrockSkinAnimation animation) {
    }

    private static final class Appearance {
        private int absentSince = -1;
        private AvatarRenderState sampledState;
        private float sampledAge = Float.NaN;
        private final PlayerSkin skin;
        private final PlayerSkin headSkin;
        private final Identifier headId;
        private final long started = System.nanoTime();
        private final Geometry geometry;
        private BedrockAnimatedModel soundModel;
        private Map<String, Object> particleQueries = Map.of();
        private Geometry standardGeometry;
        private BedrockPlayerAnimations animations;
        private BedrockActorAnimation.Playback firstPersonSource;
        private BedrockActorAnimation.Playback firstPersonActor;
        private BedrockActorAnimation.Playback previewSource;
        private BedrockActorAnimation.Playback previewActor;
        private List<FirstPersonSurface> firstPersonModels;
        private final BedrockFirstPersonCamera firstPersonCamera = new BedrockFirstPersonCamera();
        private final boolean slim;
        private final Identifier bodyId;
        private final Identifier capeId;
        private SkinData source;
        private final BedrockClassicOptions options;
        private final List<AnimatedSurface> surfaces;
        private AvatarRenderer<?> renderer;
        private BedrockAnimatedModel previewModel;
        private PreviewPlayback playback;
        private Map<String, BedrockBoneAnimation.Transform> previewPose = Map.of();
        private List<PreviewSurface> previewSurfaces;
        private long rendererEpoch;
        private ResourcePackStorage serverPacks;
        private BedrockActorMaterialDefinitions serverMaterials;
        private final Map<FirstPersonCostumeKey, FirstPersonSurface> firstPersonCostumes = new HashMap<>();
        private boolean serverGraphActive;
        private BedrockPlayerControllers serverControllers;
        private BedrockActorAnimation.Playback serverActor;
        private BedrockPlayerControllers.Selection serverSelection;
        private float selectionAge = Float.NaN;
        private NativeActorMessage.Snapshot selectionActor;
        private boolean selectionEmoting;
        private boolean controllerError;
        private final Map<CostumeModelKey, BedrockPlayerCostumeModel> costumeModels = new HashMap<>();
        private final Map<CostumeKey, CostumeRenderType> costumeMaterials = new HashMap<>();
        private final Map<String, Identifier> costumeTextures = new HashMap<>();
        private final Set<String> unresolvedCostumes = new HashSet<>();

        private Appearance(final PlayerSkin skin, final PlayerSkin headSkin, final Identifier headId, final Geometry geometry, final boolean slim,
                           final Identifier bodyId, final Identifier capeId, final List<AnimatedSurface> surfaces, final BedrockClassicOptions options) {

            this.skin = skin;
            this.headSkin = headSkin;
            this.headId = headId;
            this.geometry = geometry;
            this.slim = slim;
            this.bodyId = bodyId;
            this.capeId = capeId;
            this.options = options;
            this.surfaces = surfaces;
        }

        private void releaseServerTextures() {
            this.costumeTextures.values().forEach(Minecraft.getInstance().getTextureManager()::release);
            this.costumeTextures.clear();
            this.costumeModels.clear();
            this.costumeMaterials.clear();
            this.firstPersonCostumes.clear();
            this.unresolvedCostumes.clear();
            this.controllerError = false;
        }
    }

}
