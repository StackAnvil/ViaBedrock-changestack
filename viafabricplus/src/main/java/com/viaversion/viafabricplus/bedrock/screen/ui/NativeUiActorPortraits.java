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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockGuiActorAppearance;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiActorRenderer;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import com.viaversion.viafabricplus.bedrock.render.BedrockGuiActorContext;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerAnimationState;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/** Native UID selection and independent cameras for player and actor portraits. */
public final class NativeUiActorPortraits {

    public static final String RENDERER = "live_horse_renderer";
    public static final String ACTOR_RENDERER = "actor_portrait_renderer";
    public static final String PLAYER_RENDERER = "live_player_renderer";
    private final Map<String, BedrockGuiActorContext> contexts = new HashMap<>();
    private final Map<NativeUiScene.Node, String> paths = new IdentityHashMap<>();
    private Object level;

    public void clear() {
        this.contexts.values().forEach(BedrockGuiActorContext::close);
        this.contexts.clear();
        this.paths.clear();
        this.level = null;
    }

    public void prepare(final NativeUiScene.Node root) {
        this.paths.clear();
        this.path(root, "");
        final var retained = new HashSet<>(this.paths.values());
        this.contexts.entrySet().removeIf(entry -> {
            if (retained.contains(entry.getKey())) {
                return false;
            }
            entry.getValue().close();
            return true;
        });
    }

    private void path(final NativeUiScene.Node node, final String parent) {
        final String path = parent + "/" + node.name();
        this.paths.put(node, path);
        final Map<String, Integer> occurrences = new HashMap<>();
        for (final var child : node.children()) {
            final int occurrence = occurrences.merge(child.name(), 1, Integer::sum);
            this.path(child, path + "/" + occurrence);
        }
    }

    public static long uniqueId(final NativeUiScene.Node node) {
        if (node.string("renderer", "").equals(ACTOR_RENDERER)) {
            final var portrait = node.properties().getAsJsonObject("actor_portrait");
            if (portrait == null || !portrait.has("unique_id")) {
                throw new IllegalArgumentException("Native actor portrait has no identity");
            }
            return portrait.get("unique_id").getAsBigDecimal().longValueExact();
        }
        final var bag = node.properties().getAsJsonObject("property_bag");
        final JsonElement value = bag == null ? null : bag.get("#entity_id");
        if (value == null) {
            return -1;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Native portrait actor ID must be a string");
        }
        final String text = value.getAsString();
        int start = 0;
        while (start < text.length() && " \t\n\r\f\013".indexOf(text.charAt(start)) >= 0) {
            start++;
        }
        int end = start;
        if (end < text.length() && (text.charAt(end) == '+' || text.charAt(end) == '-')) {
            end++;
        }
        final int digits = end;
        while (end < text.length() && text.charAt(end) >= '0' && text.charAt(end) <= '9') {
            end++;
        }
        if (end == digits) {
            throw new IllegalArgumentException("Invalid native portrait actor ID");
        }
        return Long.parseLong(text.substring(start, end));
    }

    public static Camera camera(final NativeUiLayout.Rect rect, final int mode, final float mouseX, final float mouseY) {
        final float dx = mode == 1 ? (mouseX - rect.x() - rect.width() / 2F) / 40F : 3F;
        final float dy = mode == 1 ? (mouseY - rect.y() - rect.height() / 2F) / 40F : 1F;
        return new Camera((float) Math.atan(dy) * 20F, (float) -Math.atan(dx) * 20F, rect.width());
    }

    /** Cancels Java's model origin for the native GUI player renderer. */
    public static Vector3f playerTranslation(final Quaternionfc rotation, final float playerScale) {
        if (playerScale < 0 || !Float.isFinite(playerScale)) {
            throw new IllegalArgumentException("Invalid native portrait player scale");
        }
        // Native GUI actor draws skip both the eye offset and world model-root translation.
        // Cancel Java's Living/Avatar origin shift; converted bones already use the GUI origin.
        return rotation.transform(new Vector3f(0, -1.501F * .9375F * playerScale, 0)).add(0, 0, -5);
    }

    /** The native renderer uses the inherited scissor, not the custom control as a viewport. */
    public static NativeUiLayout.Rect viewport(final NativeUiLayout.Rect clip, final int width, final int height) {
        final var visible = clip.intersect(new NativeUiLayout.Rect(0, 0, width, height));
        final int left = Math.round(visible.x());
        final int top = Math.round(visible.y());
        return new NativeUiLayout.Rect(left, top, Math.round(visible.x() + visible.width()) - left,
                Math.round(visible.y() + visible.height()) - top);
    }

    /** Keeps the native control center when Java's intermediate texture uses a larger viewport. */
    public static Vector3f viewportTranslation(final NativeUiLayout.Rect control, final NativeUiLayout.Rect viewport,
                                               final Quaternionfc rotation, final float playerScale) {
        if (!(control.width() > 0) || !Float.isFinite(control.width())) {
            throw new IllegalArgumentException("Invalid native portrait control width");
        }
        return playerTranslation(rotation, playerScale).add(
                (control.x() + control.width() / 2F - viewport.x() - viewport.width() / 2F) / control.width(),
                (viewport.y() + viewport.height() / 2F - control.y() - control.height() / 2F) / control.width(), 0);
    }

    public void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box,
                     final float mouseX, final float mouseY, final float partialTick) {
        this.draw(graphics, box, mouseX, mouseY, partialTick, 1);
    }

    public void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box,
                     final float mouseX, final float mouseY, final float partialTick, final float opacity) {
        final Minecraft client = Minecraft.getInstance();
        if (client.level != this.level) {
            this.contexts.values().forEach(BedrockGuiActorContext::close);
            this.contexts.clear();
            this.level = client.level;
        }
        final String key = this.paths.get(box.node());
        if (key == null) {
            throw new IllegalStateException("Native portrait scene was not prepared");
        }
        final String renderer = box.node().string("renderer", "");
        final boolean localPlayer = renderer.equals(PLAYER_RENDERER);
        if (!localPlayer && !BedrockActorState.supportsUniqueIds()) {
            throw new IllegalArgumentException("Native portrait identity capability is unavailable");
        }
        final var uuid = localPlayer
                ? client.player == null ? null : client.player.getUUID()
                : BedrockActorState.uuidByUniqueId(uniqueId(box.node()));
        if (uuid == null || client.level == null) {
            this.retire(key);
            return;
        }
        final var entity = localPlayer ? client.player : client.level.getEntity(uuid);
        if (entity == null || entity.isRemoved() || renderer.equals(RENDERER) && !(entity instanceof LivingEntity)) {
            this.retire(key);
            return;
        }
        final var snapshot = BedrockActorState.state(uuid);
        if (snapshot == null || localPlayer && !snapshot.localPlayer() || !localPlayer && snapshot.uniqueId() == null) {
            throw new IllegalArgumentException("Native portrait identity is unavailable");
        }
        var context = this.contexts.get(key);
        if (context == null || !context.owns(uuid, snapshot.lifetime())) {
            if (context != null) {
                context.close();
            }
            context = new BedrockGuiActorContext(uuid, snapshot.lifetime());
            this.contexts.put(key, context);
        }
        context.opacity(renderer.equals(ACTOR_RENDERER) ? 1 : opacity);
        if (renderer.equals(ACTOR_RENDERER)) {
            this.actor(graphics, box, entity, snapshot, context, opacity);
            return;
        }
        if (localPlayer) {
            if (entity instanceof Avatar player) {
                this.player(graphics, box, player, snapshot, context, mouseX, mouseY, partialTick);
            }
            return;
        }
        final var camera = camera(box.bounds(), 1, mouseX, mouseY);
        if (camera.scale() <= 0) {
            return;
        }
        context.camera(camera.pitch(), camera.yaw());
        final var state = context.scoped(() -> {
            final var extracted = client.getEntityRenderDispatcher().extractEntity(entity, partialTick);
            if (!(extracted instanceof LivingEntityRenderState mob)) {
                throw new IllegalArgumentException("Invalid native portrait mob state");
            }
            BedrockGuiActorContext.extracted(mob);
            preparePortrait(mob);
            return mob;
        });
        context.requireSupportedEffects();
        final var rotation = new Quaternionf().rotateX((float) Math.toRadians(camera.pitch()));
        final var viewport = viewport(box.clip(), graphics.guiWidth(), graphics.guiHeight());
        if (viewport.width() <= 0 || viewport.height() <= 0) {
            return;
        }
        // Ordinary living models are anchored at the feet. Only converted player bones need the origin correction.
        final float playerScale = state instanceof AvatarRenderState ? state.scale : 0;
        graphics.entity(state, camera.scale(), viewportTranslation(box.bounds(), viewport, rotation, playerScale),
                rotation, null, (int) viewport.x(), (int) viewport.y(),
                (int) (viewport.x() + viewport.width()), (int) (viewport.y() + viewport.height()));
    }

    static void preparePortrait(final LivingEntityRenderState state) {
        state.nameTag = null;
        state.scoreText = null;
        state.leashStates = null;
        state.shadowPieces.clear();
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
    }

    static Vector3f previewTranslation(final NativeUiPlayerCamera camera, final AvatarRenderState state) {
        // Java rotates the flying model around its root. The upright feet offset would move it below the control.
        return state.isFallFlying ? camera.translation() : camera.translation(state.scale);
    }

    private void player(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final Avatar player,
                        final NativeActorMessage.Snapshot snapshot,
                        final BedrockGuiActorContext context, final float mouseX, final float mouseY, final float partialTick) {
        if (box.bounds().width() <= 0 || box.bounds().height() <= 0) {
            return;
        }
        final var viewport = viewport(box.clip(), graphics.guiWidth(), graphics.guiHeight());
        if (viewport.width() <= 0 || viewport.height() <= 0) {
            return;
        }
        final var flags = snapshot.flags();
        final var camera = NativeUiPlayerCamera.resolve(box.bounds(), viewport, box.layer(), box.node().properties(),
                new NativeUiPlayerCamera.Cursor(mouseX, mouseY),
                new NativeUiPlayerCamera.Rotation(player.getXRot(), player.getYRot(), player.yBodyRot, player.yBodyRotO,
                        player.yHeadRot, player.yHeadRotO),
                flags.contains(ActorFlags.GLIDING),
                flags.contains(ActorFlags.SWIMMING),
                flags.contains(ActorFlags.CRAWLING));
        context.pose(camera.pitch(), camera.yaw(), camera.bodyYaw(), camera.headYaw(), camera.modelTransform());
        final var renderState = context.scoped(() -> Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(player, partialTick));
        context.requireSupportedEffects();
        if (!(renderState instanceof AvatarRenderState state)) {
            throw new IllegalArgumentException("Invalid native player preview state");
        }
        preparePortrait(state);
        // The extracted Bedrock pose already includes the swimming rotation.
        if (state.isVisuallySwimming && state instanceof BedrockPlayerAnimationState animated && !animated.bedrockAnimationPose().isEmpty()) {
            context.swimmingWings(state.swimAmount, state.isInWater ? state.xRot : 0);
            state.swimAmount = 0;
        }
        graphics.entity(state, camera.scale(), previewTranslation(camera, state), new Quaternionf(), null,
                (int) viewport.x(), (int) viewport.y(), (int) (viewport.x() + viewport.width()),
                (int) (viewport.y() + viewport.height()));
    }

    private void actor(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box,
                       final Entity entity,
                       final NativeActorMessage.Snapshot snapshot,
                       final BedrockGuiActorContext context, final float opacity) {
        final var viewport = viewport(box.clip(), graphics.guiWidth(), graphics.guiHeight());
        if (viewport.width() <= 0 || viewport.height() <= 0) {
            return;
        }
        final var portrait = box.node().properties().getAsJsonObject("actor_portrait");
        final var data = portrait.getAsJsonObject("actor_data");
        final var properties = box.node().properties().deepCopy();
        final var bag = properties.getAsJsonObject("property_bag");
        if (bag != null) {
            bag.entrySet().forEach(entry -> properties.add(entry.getKey(), entry.getValue()));
        }
        final String offsetType = portrait.has("offsets") ? portrait.get("offsets").getAsString() : "portrait_offsets";
        if (!offsetType.equals("portrait_offsets") && !offsetType.equals("picker_offsets")) {
            throw new IllegalArgumentException("Invalid native portrait offset type");
        }
        final JsonObject offsets = data.getAsJsonObject(offsetType);
        final var nativeBounds = BedrockActorState.bounds(entity.getUUID());
        if (nativeBounds == null) {
            throw new IllegalArgumentException("Native portrait bounding box is unavailable");
        }
        final var client = Minecraft.getInstance();
        final float automaticRotation = properties.has("rotate_mode") && properties.get("rotate_mode").getAsString().equals("auto")
            ? context.seconds() * 30F : 0;
        final var camera = NativeUiActorCamera.resolve(box.bounds(), viewport, box.layer(),
            NativeActorBoundsMessage.scaledDimension(nativeBounds.width(), snapshot.scale()),
            NativeActorBoundsMessage.scaledDimension(nativeBounds.height(), snapshot.scale()),
            NativeActorBoundsMessage.scaledDimension(nativeBounds.width(), snapshot.scale()),
            NativeUiViewport.current().scale(), properties, offsets, offsetType.equals("picker_offsets"), automaticRotation);
        context.camera(0, 0);
        try {
            final var resources = BedrockGuiActorAppearance.resources();
            final var appearance = context.resource(resources, snapshot.identifier(), () -> {
                try {
                    return BedrockGuiActorAppearance.load(resources, snapshot.identifier());
                } catch (final IOException error) {
                    throw new UncheckedIOException(error);
                }
            });
            final int variant = portrait.has("variant")
                    ? portrait.get("variant").getAsBigDecimal().intValueExact() : snapshot.variant();
            final int markVariant = portrait.has("mark_variant")
                    ? portrait.get("mark_variant").getAsBigDecimal().intValueExact() : snapshot.markVariant();
            final var state = context.scoped(() -> {
                try {
                    final var frame = appearance.sample(context.seconds(), snapshot, variant, markVariant, 0, 0);
                    return ((IBedrockGuiActorRenderer) client.getEntityRenderDispatcher()).viaFabricPlusBedrock$guiActorRenderer()
                        .extract(appearance, frame, camera.modelTransform(), opacity);
                } catch (final IOException error) {
                    throw new UncheckedIOException(error);
                }
            });
            graphics.entity(state, camera.scale(), camera.translation(), new Quaternionf(), null,
                (int) viewport.x(), (int) viewport.y(), (int) (viewport.x() + viewport.width()),
                (int) (viewport.y() + viewport.height()));
        } catch (final IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void retire(final String key) {
        final var context = this.contexts.remove(key);
        if (context != null) {
            context.close();
        }
    }

    public record Camera(float pitch, float yaw, float scale) {
    }

}
