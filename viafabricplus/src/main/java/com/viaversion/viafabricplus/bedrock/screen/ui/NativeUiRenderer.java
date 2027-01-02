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

import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import net.pistonmaster.stackanvil.jsonui.NativeUiFont;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import com.mojang.serialization.JsonOps;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraItem;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import java.util.concurrent.ThreadLocalRandom;
import java.util.IdentityHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import java.util.Set;
import java.util.Map;
import com.viaversion.viafabricplus.bedrock.hud.BedrockMobEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;

/** Shared accepted-pack text, image and intrinsic metrics, independent of screen authority. */
public final class NativeUiRenderer implements NativeUiLayout.Metrics {

    /** Bedrock's two-color fill, used by vanilla screen backgrounds and The Hive's form panels. */
    public static final String GRADIENT_RENDERER = "gradient_renderer";
    private static final String SPLASH_RENDERER = "splash_text_renderer";
    private static final String TRIAL_TIME_RENDERER = "trial_time_renderer";
    private static final String CAMERA_RENDERER = "camera_renderer";
    private static final String HOTBAR_RENDERER = "hotbar_renderer";
    private static final String HOTBAR_SLOTS_RENDERER = "hotbar_slots_renderer";
    private static final String HOTBAR_COOLDOWN_RENDERER = "hotbar_cooldown_renderer";
    private static final String JUMP_RENDERER = "horse_jump_renderer";
    private static final String DASH_RENDERER = "dash_renderer";
    private static final String MOUNT_HEART_RENDERER = "horse_heart_renderer";
    private static final String HEART_RENDERER = "heart_renderer";
    private static final String HUNGER_RENDERER = "hunger_renderer";
    private static final String BUBBLES_RENDERER = "bubbles_renderer";
    private static final Identifier AIR_FULL = Identifier.withDefaultNamespace("hud/air");
    private static final Identifier AIR_POP = Identifier.withDefaultNamespace("hud/air_bursting");
    private static final Identifier AIR_EMPTY = Identifier.withDefaultNamespace("hud/air_empty");
    static final String ARMOR_RENDERER = "armor_renderer";
    private static final Identifier ARMOR_FULL = Identifier.withDefaultNamespace("hud/armor_full");
    private static final Identifier ARMOR_HALF = Identifier.withDefaultNamespace("hud/armor_half");
    private static final Identifier ARMOR_EMPTY = Identifier.withDefaultNamespace("hud/armor_empty");
    private static final NativeUiScene.Node HOVER_BACKGROUND = hoverBackground();

    private final BedrockCameraItem camera = new BedrockCameraItem();
    private final NativeUiActorPortraits portraits = new NativeUiActorPortraits();
    private final Map<NativeUiScene.Node, NativeUiPanorama> panoramas = new IdentityHashMap<>();
    private NativeUiSplash splash;
    private final Font font;
    private final NativeUiImages images;
    private final Map<NativeUiScene.Node, NativeUiHearts> hearts = new IdentityHashMap<>();
    private final Map<NativeUiScene.Node, NativeUiHunger> hunger = new IdentityHashMap<>();
    private final Map<NativeUiScene.Node, Component> texts = new IdentityHashMap<>();
    private final Map<NativeUiScene.Node, WrappedText> wrapped = new IdentityHashMap<>();

    public NativeUiRenderer(final Font font, final NativeUiImages images) {
        this.font = font;
        this.images = images;
    }

    static boolean shared(final String renderer) {
        return renderer.equals(SPLASH_RENDERER) || renderer.equals(TRIAL_TIME_RENDERER) || renderer.equals(NativeUiQrCodes.RENDERER) || renderer.equals(NativeUiProgress.RENDERER)
            || renderer.equals(HOTBAR_RENDERER) || renderer.equals(HOTBAR_SLOTS_RENDERER) || renderer.equals(HOTBAR_COOLDOWN_RENDERER)
            || renderer.equals(JUMP_RENDERER) || renderer.equals(DASH_RENDERER)
            || renderer.equals(HEART_RENDERER) || renderer.equals(MOUNT_HEART_RENDERER)
            || renderer.equals(HUNGER_RENDERER) || renderer.equals(BUBBLES_RENDERER) || renderer.equals(BedrockMobEffects.RENDERER)
            || renderer.equals(CAMERA_RENDERER) || renderer.equals(ARMOR_RENDERER) || renderer.equals(GRADIENT_RENDERER)
            || renderer.equals(NativeUiPanorama.RENDERER);
    }

    public void reset() {
        this.splash = null;
        this.panoramas.clear();
        this.texts.clear();
        this.wrapped.clear();
        this.hunger.clear();
        this.hearts.clear();
        this.camera.reset();
    }

    public void retain(final List<NativeUiScene.Node> roots) {
        final Set<NativeUiScene.Node> live = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final var root : roots) {
            collect(root, live);
        }
        this.texts.keySet().retainAll(live);
        this.wrapped.keySet().retainAll(live);
        this.panoramas.keySet().retainAll(live);
    }

    private static void collect(final NativeUiScene.Node node, final Set<NativeUiScene.Node> live) {
        live.add(node);
        for (final var child : node.children()) {
            collect(child, live);
        }
    }

    public void close() {
        this.reset();
        this.portraits.clear();
    }

    public void prepare(final NativeUiScene.Node root) {
        this.portraits.prepare(root);
    }

    public void portrait(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box,
                         final float mouseX, final float mouseY, final float partialTick, final float alpha) {
        this.portraits.draw(graphics, box, mouseX, mouseY, partialTick, alpha);
    }

    @Override
    public NativeUiLayout.Size constrained(final NativeUiScene.Node node, final float width) {
        if (!node.type().equals("label")) {
            return this.intrinsic(node);
        }
        final Component text = this.text(node);
        final int lines = this.lines(node, text, this.splitWidth(node, text, width)).lines.size();
        return NativeUiFont.constrained(node, width, lines);
    }

    /**
     * Java splits on whole label units, but native measures a line as its advances times the font scale rounded up in
     * screen units. A paragraph whose native width fits the box stays on one row even when the box is a fraction of a
     * unit narrower than Java's rounded width, as a label sized by its own text is.
     */
    private int splitWidth(final NativeUiScene.Node node, final Component text, final float width) {
        final int wrap = NativeUiFont.wrapWidth(node, width);
        final float scale = NativeUiFont.scale(node);
        if (scale == 0) {
            return wrap;
        }
        float widest = 0;
        for (final var paragraph : NativeUiText.labelParagraphs(text)) {
            final float advances = this.font.getSplitter().stringWidth(paragraph);
            if (NativeUiFont.lineWidth(advances, scale) * scale > width + 1.0E-3F) {
                return wrap;
            }
            widest = Math.max(widest, advances);
        }
        return Math.max(wrap, (int) Math.ceil(widest));
    }

    public static boolean visible(final NativeUiPresentation.Draw draw) {
        if (draw.alpha() <= 0) {
            return false;
        }
        final var box = draw.box();
        final var node = box.node();
        // A flying item travels between slot anchors, independent of the renderer's layout bounds.
        final var visible = switch (node.type().equals("custom") ? node.string("renderer", "") : "") {
            case "flying_item_renderer" -> box.clip();
            case HOTBAR_SLOTS_RENDERER -> NativeUiHotbar.strip(box.bounds()).intersect(box.clip());
            default -> box.visibleBounds();
        };
        return visible.width() > 0 && visible.height() > 0;
    }

    private static NativeUiScene.Node hoverBackground() {
        final JsonObject properties = new JsonObject();
        properties.addProperty("texture", JsonUiProgram.textureId("textures/ui/purpleBorder.png"));
        properties.addProperty("allow_debug_missing_texture", false);
        properties.addProperty("nineslice_size", 4);
        final JsonArray base = new JsonArray();
        base.add(16);
        base.add(16);
        properties.add("base_size", base);
        return new NativeUiScene.Node("hover_background", "image", properties, List.of(), Integer.MIN_VALUE);
    }

    public boolean hoverText(final GuiGraphicsExtractor graphics, final List<FormattedCharSequence> lines,
                             final double mouseX, final double mouseY, final int screenWidth, final int screenHeight,
                             final NativeUiAnimations animations) {
        return this.hoverText(graphics, lines, mouseX, mouseY, screenWidth, screenHeight, animations, null);
    }

    public boolean hoverText(final GuiGraphicsExtractor graphics, final List<FormattedCharSequence> lines,
                             final double mouseX, final double mouseY, final int screenWidth, final int screenHeight,
                             final NativeUiAnimations animations, final NativeUiInput.Bounds focus) {
        if (lines.isEmpty()) {
            return false;
        }
        // Java includes the last glyph's spacing in the advance. The panel ends five units after its ink.
        final int width = Math.max(0, lines.stream().mapToInt(this.font::width).max().orElseThrow() - 1) + 10;
        final int height = 8 + lines.size() * 10;
        if (width > screenWidth || height > screenHeight) {
            return false;
        }
        try {
            if (this.images.image(HOVER_BACKGROUND) == null) {
                return false;
            }
        } catch (final IllegalArgumentException _) {
            return false;
        }
        final double anchorX = focus == null ? mouseX : focus.x() + focus.width() * .5;
        final double anchorY = focus == null ? mouseY : focus.y() + focus.height() * .5;
        double left = anchorX + 10;
        double top = Math.min(anchorY + (focus == null ? -10 : 10), screenHeight - height);
        if (left + width > screenWidth) {
            left = anchorX - 10 - width;
        }
        if (left < 0) {
            left = anchorX - width / 2D;
            top = anchorY - height;
        }
        left = Math.clamp(left, 0, screenWidth - width);
        top = Math.max(top, 0);
        final int x = (int) left;
        final int y = (int) top;
        final var bounds = new NativeUiLayout.Rect(x, y, width, height);
        graphics.nextStratum();
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate((float) (left - x), (float) (top - y));
            this.images.draw(graphics, new NativeUiLayout.Box(HOVER_BACKGROUND, bounds, bounds,
                new NativeUiLayout.Size(width, height), bounds, 0, List.of()), 0xFFFFFFFF, animations);
            for (int i = 0; i < lines.size(); i++) {
                graphics.text(this.font, lines.get(i), x + 5, y + 5 + i * 10, 0xFFFFFFFF, false);
            }
        } finally {
            graphics.pose().popMatrix();
        }
        return true;
    }

    public void draw(final GuiGraphicsExtractor graphics, final NativeUiPresentation.Draw draw, final NativeUiAnimations animations) {
        final var node = draw.box().node();
        if (node.type().equals("image") && !node.string("texture", "").isEmpty()) {
            this.images.draw(graphics, draw.box(), imageColor(node, draw.alpha(), animations), animations);
        } else if (node.type().equals("label")) {
            this.label(graphics, draw.box(), draw.alpha());
        } else if (node.type().equals("custom")) {
            switch (node.string("renderer", "")) {
                case NativeUiPanorama.RENDERER -> {
                    if (!node.string("texture", "").isEmpty()) {
                        this.images.draw(graphics, draw.box(), imageColor(node, draw.alpha(), animations), animations,
                            this.panoramas.computeIfAbsent(node, _ -> new NativeUiPanorama()));
                    }
                }
                case NativeUiItem.RENDERER -> NativeUiItem.drawAuthored(graphics, draw.box(), draw.alpha());
                case SPLASH_RENDERER -> this.drawSplash(graphics, draw.box(), draw.alpha());
                case TRIAL_TIME_RENDERER -> this.drawTrialTime(graphics, draw.box(), draw.alpha());
                case NativeUiQrCodes.RENDERER -> this.images.qrCodes.draw(graphics, draw.box(), draw.alpha());
                case NativeUiProgress.RENDERER -> NativeUiProgress.draw(graphics, draw.box(), draw.alpha(), NativeUiViewport.current().scale(), false);
                case HOTBAR_RENDERER -> NativeUiHotbar.slot(graphics, draw.box(), draw.alpha(), this.images);
                case HOTBAR_SLOTS_RENDERER -> NativeUiHotbar.slots(graphics, draw.box(), draw.alpha(), this.images);
                case HOTBAR_COOLDOWN_RENDERER -> NativeUiHotbar.cooldown(graphics, draw.box(), draw.alpha());
                case CAMERA_RENDERER -> {
                    final var bounds = draw.box().bounds();
                    graphics.pose().pushMatrix();
                    try {
                        graphics.pose().translate(bounds.x(), bounds.y());
                        this.camera.draw(graphics, Math.round(bounds.width()), Math.round(bounds.height()), draw.alpha());
                    } finally {
                        graphics.pose().popMatrix();
                    }
                }
                case GRADIENT_RENDERER -> gradient(graphics, draw.box(), draw.alpha());
                case JUMP_RENDERER, DASH_RENDERER -> NativeUiRidingBar.draw(graphics, draw.box(), draw.alpha(), this.images,
                    node.string("renderer", "").equals(DASH_RENDERER));
                case MOUNT_HEART_RENDERER -> this.hearts.computeIfAbsent(node, _ -> new NativeUiHearts())
                    .drawMount(graphics, draw.box(), draw.alpha(), this.images);
                case HEART_RENDERER -> this.hearts.computeIfAbsent(node, _ -> new NativeUiHearts())
                    .draw(graphics, draw.box(), draw.alpha());
                case HUNGER_RENDERER -> this.hunger.computeIfAbsent(node, _ -> new NativeUiHunger())
                    .draw(graphics, draw.box(), draw.alpha());
                case BedrockMobEffects.RENDERER -> {
                    final var bounds = draw.box().bounds();
                    BedrockMobEffects.draw(graphics, bounds.x(), bounds.width(), bounds.height(), draw.alpha(),
                            NativeUiViewport.current().scale());
                }
                case BUBBLES_RENDERER -> bubbles(graphics, draw.box(), draw.alpha());
                case ARMOR_RENDERER -> armor(graphics, draw.box(), draw.alpha());
            }
        }
    }

    private void drawSplash(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        if (this.splash == null) {
            final var listener = Minecraft.getInstance().getConnection();
            if (listener == null || !(listener.getConnection() instanceof IConnection connection)) {
                return;
            }
            final var user = connection.viaFabricPlus$getUserConnection();
            final var packs = user == null ? null : user.get(ResourcePackStorage.class);
            if (packs == null) {
                return;
            }
            this.splash = new NativeUiSplash(packs.getPackStackBottomToTop().stream().map(pack -> pack.content()).toList());
        }
        this.splash.draw(graphics, this.font, box.bounds().x(), box.bounds().y(), textChannel(alpha) << 24 | 0xFFFF00);
    }

    private void drawTrialTime(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final var game = Minecraft.getInstance();
        final var listener = game.getConnection();
        if (game.level == null || listener == null || !(listener.getConnection() instanceof IConnection connection)) {
            return;
        }
        final var user = connection.viaFabricPlus$getUserConnection();
        final var packs = user == null ? null : user.get(ResourcePackStorage.class);
        final var session = user == null ? null : user.get(GameSessionStorage.class);
        if (packs == null || session == null) {
            return;
        }

        final var text = NativeUiText.component(trialTime(packs.getTexts(), game.level.getGameTime(), session.getLevelTime()));
        final var bounds = box.bounds();
        // The native control ends the caption at the right edge, centered on the bottom edge.
        graphics.text(this.font, text, Math.round(bounds.x() + bounds.width()) - this.font.width(text),
            Math.round(bounds.y() + bounds.height() - 4), textChannel(alpha) << 24 | 0xFFFFFF, true);
    }

    static String trialTime(final LanguageTable texts, final long gameTime, final long initialLevelTime) {
        // Java includes server uptime in game time. Bedrock starts this control at the client level's first tick.
        final long ticks = gameTime - initialLevelTime;
        final long seconds = (108000L - Math.clamp(ticks, 0L, 108000L)) / 20;
        return texts.translate("trial.pauseScreen.remainingTime", String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60));
    }

    private static void bubbles(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final var client = Minecraft.getInstance();
        if (client.player == null || client.gameMode == null || !client.gameMode.getPlayerMode().isSurvival()) {
            return;
        }
        final var actor = BedrockActorState.state(client.player.getUUID());
        if (actor == null || actor.numericMetadata() == null) {
            return;
        }
        final var metadata = actor.numericMetadata();
        if (!(metadata.get(ActorDataIds.AIR_SUPPLY_MAX) instanceof Short capacity)) {
            return;
        }
        final short air = metadata.get(ActorDataIds.AIR_SUPPLY) instanceof Short value ? value : 0;
        final var row = BubbleRow.layout(air, capacity, actor.flags().contains(ActorFlags.BREATHING));
        if (row == null) {
            return;
        }
        final int color = NativeUiColor.WHITE.argb(alpha);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(box.bounds().x(), box.bounds().y());
            for (int i = 0; i < 10; i++) {
                final Identifier sprite = i < row.full() ? AIR_FULL : i == row.full() && row.pop() ? AIR_POP : AIR_EMPTY;
                final int y = row.full() == 0 && !row.pop() ? ThreadLocalRandom.current().nextInt(2) - 1 : 0;
                graphics.blitSprite(GuiPipeline.TEXTURED, sprite, -8 * (i + 1), y, 9, 9, color);
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private static void armor(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        final var row = ArmorRow.layout(box.node(), player.getMaxHealth(), player.getAbsorptionAmount(), player.getArmorValue());
        final int color = NativeUiColor.WHITE.argb(alpha);
        // The one-unit control is an anchor. Adjacent nine-unit sprites share an edge.
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(box.bounds().x(), box.bounds().y() + row.offsetY());
            for (int i = 0; i < row.slots(); i++) {
                final Identifier sprite = i < row.full() ? ARMOR_FULL : i == row.full() && row.half() ? ARMOR_HALF : ARMOR_EMPTY;
                graphics.blitSprite(GuiPipeline.TEXTURED, sprite, i * 8, 0, 9, 9, color);
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private static int gradientColor(final NativeUiColor color, final float alpha) {
        // Both native gradient paths truncate each channel after applying the control opacity.
        return textChannel(color.alpha() * alpha) << 24 | textChannel(color.red()) << 16
            | textChannel(color.green()) << 8 | textChannel(color.blue());
    }

    /** Gradients run from top to bottom unless the pack asks for a horizontal fill. */
    static void gradient(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final var bounds = box.bounds();
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            return;
        }
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(bounds.x(), bounds.y());
            graphics.pose().scale(bounds.width(), bounds.height());
            // Rotate the unit square around its center before scaling to the control bounds.
            if (box.node().string("gradient_direction", "vertical").equals("horizontal")) {
                graphics.pose().translate(0, 1).rotate((float) (-Math.PI / 2));
            }
            graphics.fillGradient(0, 0, 1, 1, gradientColor(NativeUiColor.parse(box.node().get("color1")), alpha),
                gradientColor(NativeUiColor.parse(box.node().get("color2")), alpha));
        } finally {
            graphics.pose().popMatrix();
        }
    }

    public NativeUiLayout.Size intrinsic(final NativeUiScene.Node node) {
        return switch (node.type()) {
            case "label" -> {
                final var paragraphs = NativeUiText.labelParagraphs(this.text(node));
                final float scale = NativeUiFont.scale(node);
                final float width = (float) paragraphs.stream()
                    .mapToDouble(paragraph -> NativeUiFont.lineWidth(this.font.getSplitter().stringWidth(paragraph), scale))
                    .max().orElse(0);
                yield NativeUiFont.intrinsic(node, width, paragraphs.size());
            }
            case "image" -> {
                if (node.string("texture", "").isEmpty()) {
                    yield new NativeUiLayout.Size(0, 0);
                }
                final var image = this.images.image(node);
                yield image == null ? new NativeUiLayout.Size(16, 16) : new NativeUiLayout.Size(image.width(), image.height());
            }
            case "button", "toggle" -> new NativeUiLayout.Size(200, 20);
            default -> new NativeUiLayout.Size(0, 0);
        };
    }

    public void label(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        this.label(graphics, box, alpha, this.text(box.node()));
    }

    public void label(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha, final Component text) {
        final var node = box.node();
        final float scale = NativeUiFont.scale(node);
        if (scale == 0) {
            return;
        }
        final int width = NativeUiFont.wrapWidth(node, box.bounds().width());
        final var lines = this.lines(node, text, this.splitWidth(node, text, box.bounds().width())).visible(this.font, NativeUiFont.visibleLines(node, box.bounds().height()));
        final String alignment = node.string("text_alignment", "left");
        final int uiScale = NativeUiViewport.current().scale();
        float y = box.bounds().y();
        final boolean msdf = !node.flag("font_origin_snap", true);
        final int color = color(node, alpha);
        final boolean shadow = node.flag("shadow", false);
        for (final var line : lines) {
            final int lineWidth = this.font.width(line);
            final float x;
            if (msdf && alignment.equals("center")) {
                final float nativeWidth = NativeUiFont.lineWidth(this.font.getSplitter().stringWidth(line), scale) * scale;
                x = NativeUiFont.msdfCenterOffset(box.bounds().width(), nativeWidth, scale, uiScale);
            } else {
                x = (alignment.equals("center") ? (width - lineWidth) / 2 : alignment.equals("right") ? width - lineWidth : 0) * scale;
            }
            final var origin = NativeUiFont.origin(node, box.bounds().x() + x, y, scale, uiScale);
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(origin.x(), origin.y());
                graphics.pose().scale(scale, scale);
                graphics.text(this.font, line, 0, 0, color, shadow);
                // Shadowed Bedrock labels composite the foreground twice over a single shadow.
                if (shadow && (color >>> 24) < 255) {
                    graphics.text(this.font, line, 0, 0, color, false);
                }
            } finally {
                graphics.pose().popMatrix();
            }
            y += NativeUiFont.lineHeight(node) * scale;
        }
    }

    private WrappedText lines(final NativeUiScene.Node node, final Component text, final int width) {
        final var previous = this.wrapped.get(node);
        if (previous != null && previous.text == text && previous.width == width) {
            return previous;
        }
        final var value = new WrappedText(text, width, NativeUiText.labelLines(this.font, text, width));
        this.wrapped.put(node, value);
        return value;
    }

    public Component text(final NativeUiScene.Node node) {
        return this.texts.computeIfAbsent(node, value -> {
            final Component text = value.has("text_component")
                ? ComponentSerialization.CODEC.parse(JsonOps.INSTANCE,
                    value.get("text_component")).getOrThrow()
                : value.flag("localize", false) ? Component.translatable(value.string("text", ""))
                    : NativeUiText.component(value.string("text", ""));
            return this.styled(value, text);
        });
    }

    public Component styled(final NativeUiScene.Node node, final Component text) {
        final String font = node.string("font", "");
        return font.isEmpty() ? text : text.copy().withStyle(style -> style.withFont(new FontDescription.Resource(Identifier.parse(font))));
    }

    static int imageColor(final NativeUiScene.Node node, final float alpha, final NativeUiAnimations animations) {
        final NativeUiColor animated = animations.color(node);
        return (animated == null ? NativeUiColor.parse(node.get("color")) : animated).argb(alpha);
    }

    public static int color(final NativeUiScene.Node node, final float alpha) {
        return color(node, "color", alpha);
    }

    static int color(final NativeUiScene.Node node, final String property, final float alpha) {
        final var value = node.get(property);
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            // Labels accept the same color names as images, such as BonfireMC's "yellow" form title.
            final NativeUiColor named = NativeUiColor.parse(value);
            return textChannel(alpha) << 24 | textChannel(named.red()) << 16 | textChannel(named.green()) << 8
                | textChannel(named.blue());
        }
        final int red = textChannel(NativeUiLayout.vector(node, property, 0, 1));
        final int green = textChannel(NativeUiLayout.vector(node, property, 1, 1));
        final int blue = textChannel(NativeUiLayout.vector(node, property, 2, 1));
        return textChannel(alpha) << 24 | red << 16 | green << 8 | blue;
    }

    private static int textChannel(final float value) {
        return Math.clamp((int) (value * 255), 0, 255);
    }

    record BubbleRow(int full, boolean pop) {
        static BubbleRow layout(final int air, final int capacity, final boolean breathing) {
            if (capacity <= 0 || breathing && air >= capacity) {
                return null;
            }
            if (air <= 0) {
                return new BubbleRow(0, false);
            }
            if (air >= capacity) {
                return new BubbleRow(10, false);
            }
            // Bedrock reserves the last two air ticks of each bubble for its pop sprite.
            final int full = (int) Math.ceil((air - 2) * 10F / capacity);
            if (full < 0) {
                return new BubbleRow(0, false);
            }
            final boolean pop = !breathing && full < 10 && full != (int) Math.ceil(air * 10F / capacity);
            return new BubbleRow(full, pop);
        }
    }

    record ArmorRow(int slots, int full, boolean half, int offsetY) {
        static ArmorRow layout(final NativeUiScene.Node node, final float maxHealth, final float absorption, final int armor) {
            final var bag = node.get("property_bag");
            final boolean useHearts = bag == null || !bag.isJsonObject()
                || NativeUiScene.flag(bag.getAsJsonObject(), "#use_heart_offset", true);
            final int hearts = (points(maxHealth) + (useHearts ? points(absorption) : 0)) / 2;
            final int slots = Math.min(10, hearts);
            final int filled = Math.clamp(armor, 0, slots * 2);
            return new ArmorRow(slots, filled / 2, (filled & 1) != 0, -10 * ((hearts + 9) / 10));
        }

        private static int points(final float value) {
            return Math.clamp((int) Math.ceil(value), 0, 80);
        }
    }

    private static final class WrappedText {
        final Component text;
        final int width;
        final List<NativeUiText.Line> lines;
        private int visible = -1;
        private List<FormattedCharSequence> display = List.of();

        WrappedText(final Component text, final int width, final List<NativeUiText.Line> lines) {
            this.text = text;
            this.width = width;
            this.lines = lines;
        }

        List<FormattedCharSequence> visible(final Font font, final int limit) {
            final int count = Math.min(limit, this.lines.size());
            if (this.visible == count) {
                return this.display;
            }
            final List<FormattedCharSequence> result = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                final var line = this.lines.get(i);
                result.add(i + 1 == count && count < this.lines.size() ? line.ellipsis(font, this.width) : line.text());
            }
            this.visible = count;
            return this.display = List.copyOf(result);
        }
    }

}
