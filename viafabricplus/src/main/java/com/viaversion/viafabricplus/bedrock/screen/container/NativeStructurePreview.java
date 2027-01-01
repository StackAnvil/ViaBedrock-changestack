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
package com.viaversion.viafabricplus.bedrock.screen.container;

import net.pistonmaster.stackanvil.structures.StructurePreview;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.vertex.PoseStack;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws an authored structure from the client world without requesting chunks or changing the level. */
public final class NativeStructurePreview {

    static final String RENDERER = "3d_structure_renderer";
    // Share the previous four full-screen targets' worst-case cost across all previews.
    private static final int FRAME_VOLUME = StructurePreview.FRAME_VOLUME;
    private static final int FRAME_ACTORS = 4 * 64;
    private static final float INITIAL_YAW = 95F;
    private static final float INITIAL_PITCH = 10F;

    private final List<Object> pictures = new ArrayList<>();
    private NativeUiLayout.Box axesRoot;
    private final Map<NativeUiScene.Node, Float> parentWidths = new IdentityHashMap<>();
    private int used;
    private int volume;
    private int actors;
    private long pixels;
    private final Map<NativeUiScene.Node, Camera> cameras = new IdentityHashMap<>();
    private NativeUiScene.Node heldPanel;
    private int heldButton;

    static boolean tracks(final NativeUiScene.Node panel) {
        return !panel.name().isEmpty() && !panel.string("gesture_tracking_button", "").isEmpty()
                && findTargets(panel, panel, null);
    }

    private static boolean findTargets(final NativeUiScene.Node panel, final NativeUiScene.Node parent,
                                       final Map<NativeUiScene.Node, Camera> targets) {
        boolean found = false;
        for (final var child : parent.children()) {
            if (RENDERER.equals(child.string("renderer", "")) && panel.name().equals(child.string("gesture_source", ""))) {
                if (targets == null) {
                    return true;
                }
                targets.put(child, new Camera(panel));
                found = true;
            }
            if (!panel.name().equals(child.name())) {
                found |= findTargets(panel, child, targets);
            }
        }
        return found;
    }

    void prepare(final NativeUiScene.Node root) {
        this.prepare(root, Map.of());
    }

    void prepare(final NativeUiScene.Node root, final Map<NativeUiScene.Node, NativeUiScene.Node> replacements) {
        this.axesRoot = null;
        this.parentWidths.clear();
        final var previous = new IdentityHashMap<>(this.cameras);
        final var held = this.heldPanel;
        this.heldPanel = null;
        this.cameras.clear();
        this.collect(root);
        // Keep orientation only for the same control and gesture source, including the collection row.
        previous.forEach((node, camera) -> {
            final var current = this.cameras.get(replacements.get(node));
            if (current == null || current.panel != replacements.get(camera.panel)
                    || !current.panel.string("gesture_tracking_button", "").equals(camera.panel.string("gesture_tracking_button", ""))) {
                return;
            }
            current.yaw = camera.yaw;
            current.pitch = camera.pitch;
            if (camera.panel == held) {
                this.heldPanel = current.panel;
            }
        });
    }

    private void collect(final NativeUiScene.Node node) {
        if (!node.name().isEmpty() && !node.string("gesture_tracking_button", "").isEmpty()) {
            findTargets(node, node, this.cameras);
        }
        for (final var child : node.children()) {
            this.collect(child);
        }
    }

    boolean interactive() {
        return !this.cameras.isEmpty();
    }

    boolean press(final int button, final NativeContainerInput.Result result, final List<NativeUiPresentation.Draw> draws) {
        if (this.heldPanel != null || this.cameras.isEmpty()) {
            return false;
        }
        for (final var event : result.events()) {
            final var input = event.button();
            if (input == null || !input.pressed() || !input.transition()) {
                continue;
            }
            final String target = event.node().string("gesture_tracking_button", "");
            if (target.isEmpty() || input.target() != NativeUiInput.symbol(target)) {
                continue;
            }
            for (final var draw : draws) {
                final Camera camera = this.cameras.get(draw.box().node());
                if (camera == null || camera.panel != event.node() || !draw.enabled() || !NativeUiRenderer.visible(draw)) {
                    continue;
                }
                this.heldPanel = camera.panel;
                this.heldButton = button;
                return true;
            }
        }
        return false;
    }

    void drag(final int button, final double dx, final double dy, final List<NativeUiPresentation.Draw> draws) {
        if (this.heldPanel == null || this.heldButton != button) {
            return;
        }
        boolean active = false;
        for (final var draw : draws) {
            final Camera camera = this.cameras.get(draw.box().node());
            if (camera == null || camera.panel != this.heldPanel || !draw.enabled() || !NativeUiRenderer.visible(draw)) {
                continue;
            }
            // Bedrock source 3 normalizes by the full control, including any part clipped by a scroll view.
            final var bounds = draw.box().bounds();
            camera.yaw += 360F * (float) dx / bounds.width();
            camera.pitch = Math.clamp(camera.pitch + 360F * (float) dy / bounds.height(), -90F, 90F);
            active = true;
        }
        if (!active) {
            this.heldPanel = null;
        }
    }

    void release(final int button) {
        if (this.heldButton == button) {
            this.heldPanel = null;
        }
    }

    Quaternionf rotation(final NativeUiScene.Node node) {
        final var camera = this.cameras.get(node);
        // PIP reverses Z. Flip Y and Z together before applying Bedrock's pitch and yaw.
        return new Quaternionf().rotationX((float) Math.PI)
                .rotateX((float) Math.toRadians(camera == null ? INITIAL_PITCH : camera.pitch))
                .rotateY((float) Math.toRadians(camera == null ? INITIAL_YAW : camera.yaw));
    }

    private void indexParents(final NativeUiLayout.Box parent) {
        for (final var child : parent.children()) {
            if (RENDERER.equals(child.node().string("renderer", ""))) {
                this.parentWidths.put(child.node(), parent.bounds().width());
            }
            this.indexParents(child);
        }
    }

    // Bedrock sizes the orientation marker against the parent width, independently of the world camera fit.
    void drawAxes(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box root, final NativeUiLayout.Box box,
                  final float alpha, final int guiScale) {
        if (this.axesRoot != root) {
            this.axesRoot = root;
            this.parentWidths.clear();
            this.indexParents(root);
        }
        final float parentWidth = this.parentWidths.getOrDefault(box.node(), 0F);
        final var bounds = box.bounds();
        if (parentWidth <= 0 || bounds.width() <= 0 || bounds.height() <= 0) {
            return;
        }
        final float size = 15F * bounds.width() / parentWidth;
        final float x = bounds.x() + bounds.width() - 1.1F * size;
        final float y = bounds.y() + 1.1F * size;
        if (!Float.isFinite(size)) {
            return;
        }
        final var visible = new NativeUiLayout.Rect(x - size, y - size, 2 * size, 2 * size).intersect(box.clip());
        if (visible.width() <= 0 || visible.height() <= 0) {
            return;
        }
        final var rotation = this.rotation(box.node());
        final int opacity = (int) (255 * alpha) << 24;
        axis(graphics, x, y, rotation.transformPositiveY(new Vector3f()), size, guiScale, opacity | 0x00FF00);
        axis(graphics, x, y, rotation.transformPositiveX(new Vector3f()), size, guiScale, opacity | 0xFF0000);
        axis(graphics, x, y, rotation.transformPositiveZ(new Vector3f()), size, guiScale, opacity | 0x00A2FF);
    }

    private static void axis(final GuiGraphicsExtractor graphics, final float x, final float y, final Vector3f direction,
                             final float size, final int scale, final int color) {
        final float length = size * (float) Math.hypot(direction.x, direction.y);
        if (length <= 0) {
            return;
        }
        final var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y);
            pose.rotate((float) Math.atan2(direction.y, direction.x));
            pose.scale(length, 1F / scale);
            pose.translate(0, -.5F);
            graphics.fill(0, 0, 1, 1, color);
        } finally {
            pose.popMatrix();
        }
    }

    void beginFrame() {
        this.used = 0;
        this.volume = 0;
        this.actors = 0;
        this.pixels = 0;
    }

    Frame extract(final Minecraft client, final Region region, final Object picture, final float alpha, final float delta) {
        final var level = client.level;
        final var bounds = region.bounds;
        final var frame = new Frame(picture, bounds.getCenter(), alpha);
        if (level == null) {
            return frame;
        }
        if (region.blocks) {
            final var resolver = new BlockModelResolver(client.getModelManager());
            final var context = BlockDisplayContext.create();
            final var models = new HashMap<BlockState, BlockModelRenderState>();
            final var lower = BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ);
            final var upper = BlockPos.containing(bounds.maxX - 1, bounds.maxY - 1, bounds.maxZ - 1);
            for (int x = SectionPos.blockToSectionCoord(lower.getX()); x <= SectionPos.blockToSectionCoord(upper.getX()); x++) {
                for (int z = SectionPos.blockToSectionCoord(lower.getZ()); z <= SectionPos.blockToSectionCoord(upper.getZ()); z++) {
                    if (!level.getChunkSource().hasChunk(x, z)) {
                        continue;
                    }
                    final int startX = SectionPos.sectionToBlockCoord(x);
                    final int startZ = SectionPos.sectionToBlockCoord(z);
                    for (final var pos : BlockPos.betweenClosed(
                            Math.max(lower.getX(), startX), lower.getY(), Math.max(lower.getZ(), startZ),
                            Math.min(upper.getX(), startX + 15), upper.getY(), Math.min(upper.getZ(), startZ + 15))) {
                        if (!level.isInsideBuildHeight(pos)) {
                            continue;
                        }
                        final var state = level.getBlockState(pos);
                        if (state.isAir()) {
                            continue;
                        }
                        final var model = models.computeIfAbsent(state, key -> {
                            final var result = new BlockModelRenderState();
                            resolver.update(result, key, context);
                            return result;
                        });
                        if (!model.isEmpty()) {
                            frame.blocks.add(new Block(pos.immutable(), model));
                        }
                    }
                }
            }
        }
        if ((region.players || region.entities) && this.actors < FRAME_ACTORS) {
            final var entities = level.getEntities((Entity) null, bounds);
            // Bedrock runs the player pass first, independently of the other actors.
            if (region.players) {
                this.extractActors(client, frame, entities, true, delta);
            }
            if (region.entities) {
                this.extractActors(client, frame, entities, false, delta);
            }
        }
        return frame;
    }

    private void extractActors(final Minecraft client, final Frame frame, final List<Entity> entities, final boolean players, final float delta) {
        for (final var entity : entities) {
            if (this.actors >= FRAME_ACTORS) {
                break;
            }
            if ((entity instanceof Player) != players || entity.isInvisible() || entity.isRemoved()) {
                continue;
            }
            final var actor = client.getEntityRenderDispatcher().extractEntity(entity, delta);
            actor.nameTag = null;
            actor.scoreText = null;
            actor.leashStates = null;
            actor.shadowPieces.clear();
            actor.lightCoords = LightCoordsUtil.FULL_BRIGHT;
            frame.actors.add(actor);
            this.actors++;
        }
    }

    void draw(final Minecraft client, final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box,
              final float alpha, final float delta) {
        final var region = Region.read(box.node().properties().get("property_bag"));
        if (region == null || this.volume + region.volume > FRAME_VOLUME) {
            return;
        }
        // Keep the authored zoom even when a large stage needs a smaller render target.
        final var bounds = box.bounds();
        final float side = Math.min(bounds.width(), bounds.height());
        final int width = Math.round(Math.min(side, graphics.guiWidth()));
        final int height = Math.round(Math.min(side, graphics.guiHeight()));
        if (width <= 0 || height <= 0) {
            return;
        }
        final int left = Math.round(bounds.x() + (bounds.width() - width) / 2);
        final int top = Math.round(bounds.y() + (bounds.height() - height) / 2);
        final var visible = new NativeUiLayout.Rect(left, top, width, height).intersect(box.clip());
        if (visible.width() <= 0 || visible.height() <= 0) {
            return;
        }
        // Each picture also owns a renderer and a depth target, even for one-pixel controls.
        final long screen = (long) graphics.guiWidth() * graphics.guiHeight();
        final long cost = Math.max((long) width * height, Math.ceilDiv(screen, 16L));
        if (this.pixels + cost > 4 * screen) {
            return;
        }
        this.volume += region.volume;
        if (this.used == this.pictures.size()) {
            this.pictures.add(new Object());
        }
        final var frame = this.extract(client, region, this.pictures.get(this.used), alpha, delta);
        if (frame.blocks.isEmpty() && frame.actors.isEmpty()) {
            return;
        }
        this.pixels += cost;
        this.used++;
        final float scale = 0.95F * side / (float) region.bounds.getMaxPosition().distanceTo(region.bounds.getMinPosition());
        graphics.entity(frame, scale, new Vector3f(), this.rotation(box.node()), null, left, top, left + width, top + height);
    }

    private static final class Camera {
        private final NativeUiScene.Node panel;
        private float yaw = INITIAL_YAW;
        private float pitch = INITIAL_PITCH;

        Camera(final NativeUiScene.Node panel) {
            this.panel = panel;
        }
    }

    record Region(AABB bounds, int volume, boolean blocks, boolean entities, boolean players) {
        static Region read(final JsonElement properties) {
            final var region = StructurePreview.Region.read(properties);
            if (region == null) {
                return null;
            }
            final var b = region.bounds();
            return new Region(new AABB(b.x(), b.y(), b.z(), b.endX(), b.endY(), b.endZ()),
                    region.volume(), region.blocks(), region.entities(), region.players());
        }
    }

    private record Block(BlockPos pos, BlockModelRenderState model) {
    }

    /** One depth buffer for blocks and actors. Each visible control retains its own picture until the GUI blit. */
    public static final class Frame extends EntityRenderState {
        private final Object picture;
        private final Vec3 center;
        private final List<Block> blocks = new ArrayList<>();
        private final List<EntityRenderState> actors = new ArrayList<>();
        private final float alpha;

        Frame(final Object picture, final Vec3 center, final float alpha) {
            this.picture = picture;
            this.center = center;
            this.alpha = alpha;
        }

        public Object picture() {
            return this.picture;
        }

        public float alpha() {
            return this.alpha;
        }

        public void submit(final EntityRenderDispatcher dispatcher, final CameraRenderState camera,
                           final PoseStack pose, final SubmitNodeCollector collector) {
            for (final var block : this.blocks) {
                final var pos = block.pos;
                pose.pushPose();
                try {
                    pose.translate(pos.getX() - this.center.x, pos.getY() - this.center.y, pos.getZ() - this.center.z);
                    block.model.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, NO_OUTLINE);
                } finally {
                    pose.popPose();
                }
            }
            for (final var actor : this.actors) {
                dispatcher.submit(actor, camera, actor.x - this.center.x, actor.y - this.center.y, actor.z - this.center.z, pose, collector);
            }
        }
    }

}
