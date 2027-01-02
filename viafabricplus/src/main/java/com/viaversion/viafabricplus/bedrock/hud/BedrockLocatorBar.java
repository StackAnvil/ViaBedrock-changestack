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
package com.viaversion.viafabricplus.bedrock.hud;

import net.pistonmaster.stackanvil.hud.LocatorBarExperience;

import net.pistonmaster.stackanvil.hud.LocatorBarProjection;

import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRidingBar;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScissor;
import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.util.ARGB;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.Connection;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.LocatorBarSnapshot;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint;

/** Retains native groups and uses the current camera and interpolated actor positions. */
public final class BedrockLocatorBar {

    private static final LocatorBarSession SESSION = new LocatorBarSession();
    static final LocatorBarImages IMAGES = new LocatorBarImages();
    private static final LocatorBarExperience EXPERIENCE = new LocatorBarExperience();
    private static final LocatorBarGeometry GEOMETRY = new LocatorBarGeometry();
    private static final long ANIMATION_START = Util.getNanos();
    private static long previousFrame;

    private BedrockLocatorBar() {
    }

    public static void accept(final Connection connection, final LocatorBarSnapshot snapshot) {
        final long generation = SESSION.generation();
        Minecraft.getInstance().execute(() -> {
            final var listener = Minecraft.getInstance().getConnection();
            if (connection.isConnected() && listener != null && listener.getConnection() == connection) {
                SESSION.accept(generation, snapshot);
            }
        });
    }

    /** Native groups replace the Java bar only when their background resolves from accepted or bundled images. */
    public static boolean active() {
        return SESSION.snapshot() != null && IMAGES.hasBackground();
    }

    /**
     * Native 1.26.60.5 predicate 0x144b64630 shows groups in Creative and otherwise only after five quiet seconds of
     * experience, including in Spectator. The experience bar or an empty slot takes its place meanwhile.
     */
    public static boolean hasWaypoints(final boolean javaWaypoints, final boolean creative, final int level,
            final float progress) {
        if (!active()) {
            return javaWaypoints;
        }
        return !SESSION.snapshot().waypoints().isEmpty()
                && EXPERIENCE.showsLocator(Util.getNanos(), creative, level, progress);
    }

    public static boolean hasNativeMount() {
        if (!FeelFeature.NATIVE_LOCATOR.enabled()) {
            return false;
        }
        final var player = Minecraft.getInstance().player;
        final var mount = player == null ? null : player.getVehicle();
        return mount != null && BedrockActorState.state(mount.getUUID()) != null;
    }

    public static boolean riding(final GuiGraphicsExtractor graphics, final boolean locator) {
        final var client = Minecraft.getInstance();
        if (!hasNativeMount() || client.gameMode == null || client.player.isSpectator()) {
            return false;
        }
        final var geometry = geometry(graphics, locator);
        boolean drawn = false;
        for (final var control : geometry.riding()) {
            final var clip = control.bar().scissor(client.getWindow().getGuiScale(), graphics.guiWidth(), graphics.guiHeight());
            if (clip != null) {
                NativeUiScissor.enablePixels(graphics, clip);
            }
            try {
                drawn |= NativeUiRidingBar.draw(graphics, control.bar().bounds(), control.bar().alpha(), control.dash(), control.replaced(), texture -> {
                    final var image = IMAGES.image(texture.path());
                    return image == null ? null : image.id();
                });
            } finally {
                if (clip != null) {
                    graphics.disableScissor();
                }
            }
        }
        return drawn;
    }

    public static boolean independentLocator(final GuiGraphicsExtractor graphics) {
        return FeelFeature.NATIVE_LOCATOR.enabled() && BedrockUiContext.currentProgram() != null
                && geometry(graphics, false).visible() && IMAGES.hasBackground();
    }

    public static void background(final GuiGraphicsExtractor graphics, final boolean locator) {
        final var geometry = geometry(graphics, locator);
        for (final var bar : geometry.locators()) {
            final var bounds = bar.bounds();
            clipped(graphics, bar, () -> IMAGES.background(graphics, bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                    bar.alpha(), geometry.borders()));
        }
    }

    private static void clipped(final GuiGraphicsExtractor graphics, final LocatorBarGeometry.Bar bar, final Runnable draw) {
        final var clip = bar.scissor(Minecraft.getInstance().getWindow().getGuiScale(), graphics.guiWidth(), graphics.guiHeight());
        if (clip == null) {
            draw.run();
            return;
        }
        NativeUiScissor.enablePixels(graphics, clip);
        try {
            draw.run();
        } finally {
            graphics.disableScissor();
        }
    }

    public static void drawHotbar(final GuiGraphicsExtractor graphics, final boolean locator, final Consumer<Boolean> draw) {
        for (final var hotbar : geometry(graphics, locator).hotbars()) {
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(hotbar.x(), hotbar.y());
                final var clip = hotbar.scissor(Minecraft.getInstance().getWindow().getGuiScale(), graphics.guiWidth(), graphics.guiHeight());
                if (clip == null) {
                    draw.accept(false);
                    continue;
                }
                // Classic clips the slot contents and selection, but an admitted frame spans all nine slots.
                final boolean skipFrame = !hotbar.showsFrame(graphics.guiWidth())
                        || BedrockHotbar.drawFrame(graphics, graphics.guiWidth() / 2 - 91, graphics.guiHeight() - 22);
                NativeUiScissor.enablePixels(graphics, clip);
                try {
                    draw.accept(skipFrame);
                } finally {
                    graphics.disableScissor();
                }
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    public static boolean showsExperience(final GuiGraphicsExtractor graphics, final boolean locator) {
        return BedrockUiContext.currentProgram() == null || geometry(graphics, locator).experience();
    }

    public static boolean drawExperience(final GuiGraphicsExtractor graphics, final boolean locator) {
        final var layers = geometry(graphics, locator).layers();
        final var images = new ArrayList<NativeUiImages.Image>(layers.size());
        for (final var layer : layers) {
            final Identifier id = Identifier.tryParse(layer.box().node().string("texture", ""));
            final var image = id == null ? null : IMAGES.resolvedImage(id);
            if (image == null) {
                return false;
            }
            images.add(new NativeUiImages.Image(image.id(), image.width(), image.height(), image.source()));
        }
        final int scale = Minecraft.getInstance().getWindow().getGuiScale();
        for (int index = 0; index < layers.size(); index++) {
            final var layer = layers.get(index);
            final var box = layer.box();
            final var image = images.get(index);
            final var regions = layer.regions(image.width(), image.height());
            if (box.clip() != null) {
                NativeUiScissor.enablePixels(graphics, NativeUiScissor.scaled(box.clip(), scale));
            }
            try {
                NativeUiImages.drawRegions(graphics, LocatorBarProjection.alpha(-1, layer.alpha()), image, regions, scale);
            } finally {
                if (box.clip() != null) {
                    graphics.disableScissor();
                }
            }
        }
        return !layers.isEmpty();
    }

    public static boolean drawLevel(final GuiGraphicsExtractor graphics, final Font font, final int level, final boolean locator) {
        final var layout = geometry(graphics, locator);
        final var label = layout.label();
        if (label == null) {
            return !layout.level();
        }
        final var node = label.box().node();
        final var bounds = label.box().bounds();
        final var color = NativeUiColor.parse(node.get("color"));
        final int x = Math.round(bounds.x());
        final int y = Math.round(bounds.y());
        final String text = Integer.toString(level);
        final float alpha = color.alpha() * label.alpha();
        final var clip = label.box().clip();
        if (clip != null) {
            NativeUiScissor.enablePixels(graphics, NativeUiScissor.scaled(clip, Minecraft.getInstance().getWindow().getGuiScale()));
        }
        try {
            if (node.flag("shadow", false)) {
                final var shadow = new NativeUiColor(color.red() / 4, color.green() / 4, color.blue() / 4, color.alpha());
                graphics.text(font, text, x + 1, y + 1, shadow.argb(label.alpha()), false);
            }
            graphics.text(font, text, x, y, ARGB.colorFromFloat(alpha, color.red(), color.green(), color.blue()), false);
        } finally {
            if (clip != null) {
                graphics.disableScissor();
            }
        }
        return true;
    }

    private static LocatorBarGeometry.Geometry geometry(final GuiGraphicsExtractor graphics, final boolean locator) {
        final var client = Minecraft.getInstance();
        final boolean creative = !locator && client.gameMode != null && client.gameMode.getPlayerMode().isCreative();
        final int level = client.player == null ? 0 : client.player.experienceLevel;
        return GEOMETRY.geometry(BedrockUiContext.currentProgram(), client.player != null && client.player.isSpectator(),
                graphics.guiWidth(), graphics.guiHeight(), locator, creative,
                client.player == null || locator || creative ? 0 : client.player.experienceProgress, level,
                level > 0 ? client.font.width(Integer.toString(level)) : 0);
    }

    public static void icons(final GuiGraphicsExtractor graphics, final boolean locator) {
        final var delta = graphics.deltaTracker();
        final var snapshot = SESSION.snapshot();
        final var minecraft = Minecraft.getInstance();
        if (snapshot == null || minecraft.level == null || minecraft.player == null) {
            return;
        }
        final var camera = minecraft.gameRenderer.mainCamera();
        // Native 1.26.60.5 checks all six default marker images before it draws any groups.
        if (!camera.isInitialized() || !IMAGES.hasMarkerTextures()) {
            return;
        }
        final Vec3 observer = minecraft.player.getEyePosition(delta.getGameTimeDeltaPartialTick(!minecraft.player.isRemoved()));
        final long now = Util.getNanos();
        final float elapsed = previousFrame == 0 ? 0 : (now - previousFrame) / 1_000_000_000F;
        previousFrame = now;
        final float arrowOffset = (now - ANIMATION_START) / 1_000_000_000F % 0.7F > 0.45F ? 1.5F : 0.5F;
        final var geometry = geometry(graphics, locator);
        if (geometry.locators().isEmpty()) {
            return;
        }
        final var icons = new ArrayList<Icon>();
        for (final var entry : snapshot.waypoints().entrySet()) {
            // Native 0x145745690 smooths only visible groups and clears the smoothed position of hidden ones.
            final Vec3 target = entry.getValue().visible() ? position(entry.getValue(), delta) : null;
            final Vec3 position = SESSION.motion.advance(entry.getKey(), target, observer, elapsed);
            if (position != null) {
                icons.add(new Icon(entry.getValue(), position, target.distanceToSqr(observer)));
            }
        }
        icons.sort(Comparator.comparingDouble(Icon::distanceSquared).reversed());
        // Advance motion once, then project the same positions into each authored bar.
        for (final var bar : geometry.locators()) {
            clipped(graphics, bar, () -> drawIcons(graphics, bar, icons, observer, arrowOffset));
        }
    }

    private static void drawIcons(final GuiGraphicsExtractor graphics, final LocatorBarGeometry.Bar bar, final List<Icon> icons,
                                  final Vec3 observer, final float arrowOffset) {
        final var bounds = bar.bounds();
        final float alpha = bar.alpha();
        final float barHeight = bounds.height();
        final var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        for (final Icon icon : icons) {
            final LocatorBarWaypoint waypoint = icon.waypoint();
            if (!LocatorBarProjection.drawableTexture(waypoint.texture())
                    || !Float.isFinite(waypoint.size().width()) || !Float.isFinite(waypoint.size().height())) {
                continue;
            }
            final Vec3 target = icon.position();
            final float width = LocatorBarProjection.iconExtent(waypoint.size().width(), barHeight);
            final float height = LocatorBarProjection.iconExtent(waypoint.size().height(), barHeight);
            if (!Float.isFinite(width) || !Float.isFinite(height)) {
                continue;
            }
            final var forward = camera.forwardVector();
            final var projection = LocatorBarProjection.project(target.x - observer.x, target.y - observer.y,
                    target.z - observer.z, forward.x(), forward.z(), camera.xRot(), bounds.width(), barHeight, width, camera.getFov());
            if (projection == null) {
                continue;
            }
            final float x = bounds.x() + bounds.width() / 2F + projection.offset();
            final float y = bounds.y() + barHeight / 2F;
            final var image = IMAGES.marker(waypoint.texture());
            if (image == null) {
                continue;
            }
            image.draw(graphics, x - width / 2, y - height / 2, width, height,
                    LocatorBarProjection.alpha(waypoint.color(), alpha));
            if (projection.arrow() != 0) {
                final var arrow = IMAGES.image(projection.arrow() > 0
                        ? LocatorBarImages.ARROW_UP : LocatorBarImages.ARROW_DOWN);
                if (arrow != null) {
                    final float top = y + (projection.arrow() > 0 ? -barHeight - arrowOffset : barHeight + arrowOffset)
                            - (barHeight - 1) / 2F;
                    arrow.draw(graphics, x - (barHeight + 2) / 2F, top, barHeight + 2, barHeight - 1,
                            LocatorBarProjection.alpha(-1, alpha));
                }
            }
        }
    }

    private static Vec3 position(final LocatorBarWaypoint waypoint, final DeltaTracker delta) {
        final var minecraft = Minecraft.getInstance();
        if (waypoint.clientPositionAuthority() && waypoint.actorUniqueId() != null) {
            final var uuid = BedrockActorState.uuidByUniqueId(waypoint.actorUniqueId());
            final var entity = uuid == null ? null : minecraft.level.getEntity(uuid);
            if (entity != null) {
                // Native 0x1425147e0 copies the actor's Bedrock position, which sits above the Java one for these types.
                return entity.getPosition(delta.getGameTimeDeltaPartialTick(!entity.isRemoved())).add(0, bedrockOffset(entity), 0);
            }
        }
        if (waypoint.position() == null) {
            return null;
        }
        final var position = waypoint.position().position();
        return new Vec3(position.x(), position.y(), position.z());
    }

    /** Matches the eye offsets ViaBedrock removes when it converts Bedrock actor positions to Java. */
    private static double bedrockOffset(final Entity entity) {
        if (entity instanceof Player) {
            return 1.62001F;
        }
        if (entity instanceof AbstractBoat) {
            return 0.375F;
        }
        if (entity instanceof FallingBlockEntity || entity instanceof PrimedTnt) {
            return 0.49F;
        }
        return 0;
    }

    public static void clear() {
        SESSION.clear();
        IMAGES.clear();
        GEOMETRY.clear();
        EXPERIENCE.clear();
        previousFrame = 0;
    }

    private record Icon(LocatorBarWaypoint waypoint, Vec3 position, double distanceSquared) {
    }

}
