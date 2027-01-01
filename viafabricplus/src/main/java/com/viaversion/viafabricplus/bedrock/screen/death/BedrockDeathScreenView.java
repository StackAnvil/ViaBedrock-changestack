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
package com.viaversion.viafabricplus.bedrock.screen.death;

import net.minecraft.client.gui.GuiPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen.DeathScreenAccess;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen.GuiGraphicsExtractorAccess;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.pistonmaster.stackanvil.oreui.OreUiAnimation;
import net.pistonmaster.stackanvil.oreui.OreUiAssets;
import net.pistonmaster.stackanvil.oreui.OreUiImages;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenMotion.Stage;
import com.viaversion.viafabricplus.bedrock.screen.form.BedrockDataDrivenText;
import com.viaversion.viafabricplus.bedrock.screen.form.BedrockDataDrivenText.Face;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Draws a Java death screen as the 1.26.60.5 OreUI {@code /gameplay/death} route for keyboard and mouse.
 *
 * <p>The full-screen wrapper is a column. Its 32rem main column holds the message and the actions, with the free
 * height split 3:5:2 above, between and below them. The message is a {@code header3} title over the reason in
 * {@code body} type. The actions are a hero button, a 0.4rem spacer, a secondary button and a 1.2rem spacer. The
 * respawn progress sits 6.4rem above the bottom edge: the 2rem animation, a 0.4rem spacer and a {@code body} line.</p>
 *
 * <p>Layout and pointer input share Java GUI units unless the player selects a Bedrock scale override.</p>
 *
 * <p>The Java screen keeps its widgets, stage timer, lifetimes and actions. This view only replaces drawing and
 * pointer input, so a Java fallback remains when the OreUI bundle is unavailable.</p>
 */
public final class BedrockDeathScreenView implements AutoCloseable {

    /** One rem in GUI pixels. */
    static final float REM = 5F;
    static final float MAIN_WIDTH = 32 * REM;
    static final float BUTTON_HEIGHT = 4.8F * REM;
    static final float BUTTON_FACE = 4 * REM;
    static final float BUTTON_GAP = .4F * REM;
    static final float ACTION_END = 1.2F * REM;
    static final float LABEL_PADDING = 2 * REM;
    static final float LINE = .2F * REM;
    static final float STRIP = .4F * REM;
    static final float PROGRESS_BOTTOM = 6.4F * REM;
    static final float PROGRESS_IMAGE = 2 * REM;
    static final float PROGRESS_GAP = .4F * REM;
    /** Typography {@code shadow}: a 0.2rem offset in rgba(0, 0, 0, 0.3). */
    static final int TEXT_SHADOW = 0x4D000000;
    static final int TEXT = 0xFFFFFFFF;
    private static final String KEYS = "hbui.gameplay.DeathScreen.";

    private final DeathScreen screen;
    private final OreUiAssets assets;
    private final BedrockDataDrivenText text;
    private final BedrockDeathScreenMotion motion = new BedrockDeathScreenMotion();
    private final long created = Util.getMillis();
    private final List<Identifier> frames = new ArrayList<>();
    private OreUiAnimation spinner;
    private boolean returning;
    private Button pressed;
    private Layout layout;

    private BedrockDeathScreenView(final DeathScreen screen, final OreUiAssets assets) {
        this.screen = screen;
        this.assets = assets;
        this.text = new BedrockDataDrivenText(Minecraft.getInstance().font);
    }

    /* The native view, or null when the OreUI bundle is unavailable and Java should draw the screen. */
    /**
     * Whether the native death route covers the HUD, Bedrock's {@code #on_new_death_screen}. The vanilla HUD hides its
     * chat items, subtitles and boss health grid with {@code (not #on_new_death_screen)}, and the 1.26.60.5 client also
     * hides the position line while the route is open.
     */
    public static boolean coversHud() {
        return Minecraft.getInstance().gui.screen() instanceof DeathScreen && BedrockInputPermissions.isBedrockConnection();
    }

    public static BedrockDeathScreenView create(final DeathScreen screen) {
        try {
            return new BedrockDeathScreenView(screen, OreUiAssets.bundled());
        } catch (final IOException | RuntimeException failure) {
            ViaFabricPlusBedrock.impl().logger().warn("The OreUI death screen is unavailable; using the Java screen", failure);
            return null;
        }
    }

    /**
     * Native shows only the background behind the game menu and fades the content in again on return. Text and image
     * resources are released until the screen draws again, which a respawned player's screen never does.
     */
    public void hidden() {
        this.motion.enter(Stage.BACKGROUND, Util.getMillis(), BedrockDeathScreenStages.screenAnimations());
        this.returning = true;
        this.pressed = null;
        this.close();
    }

    // Stages ----------------------------------------------------------------------------------------------------------

    private void updateStage(final long now) {
        final boolean pending = BedrockDeathScreenUpdates.respawning(this.screen);
        final Stage next;
        if (pending) {
            next = BedrockDeathScreenUpdates.loading(this.screen) ? Stage.RESPAWNING : Stage.CONTENT_END;
        } else if (BedrockDeathScreenStages.buttonsShown(this.screen, false)) {
            // ContentButtonInstant moves on to ContentButton with a zero timeout.
            next = this.returning ? Stage.CONTENT_BUTTON_INSTANT : Stage.CONTENT_BUTTON;
            this.returning = false;
        } else if (BedrockDeathScreenStages.messageShown(this.screen, false)) {
            next = Stage.CONTENT_PROMPT;
        } else {
            next = Stage.OVERLAY_START;
        }
        this.motion.enter(next, now, BedrockDeathScreenStages.screenAnimations());
    }

    /** Lays out the route in the native viewport's units. */
    static Layout layout(final NativeUiViewport viewport, final List<BedrockDeathScreenText.Line> reason) {
        return layout(viewport.width(), viewport.height(), reason);
    }

    /** Lays out the route for a screen of {@code width} by {@code height} GUI pixels. */
    static Layout layout(final float width, final float height, final List<BedrockDeathScreenText.Line> reason) {
        final float title = Face.TYPOGRAPHY_HEADER3.lineHeight();
        final float message = title + reason.size() * Face.TYPOGRAPHY_BODY.lineHeight();
        final float actions = BUTTON_HEIGHT + BUTTON_GAP + BUTTON_HEIGHT + ACTION_END;
        final float free = Math.max(0, height - message - actions);
        final float top = free * 3 / 10;
        final float actionTop = top + message + free * 5 / 10;
        final float progressText = height - PROGRESS_BOTTOM - Face.TYPOGRAPHY_BODY.lineHeight();
        return new Layout((width - MAIN_WIDTH) / 2, top, top + title, actionTop, actionTop + BUTTON_HEIGHT + BUTTON_GAP,
            progressText - PROGRESS_GAP - PROGRESS_IMAGE, progressText);
    }

    // Drawing ---------------------------------------------------------------------------------------------------------

    /** The radial background, drawn instead of Java's death gradient. */
    public void drawBackground(final GuiGraphicsExtractor graphics) {
        final long now = Util.getMillis();
        this.updateStage(now);
        final float opacity = this.motion.wrapperOpacity(now);
        if (opacity <= 0) {
            return;
        }
        final NativeUiViewport viewport = NativeUiViewport.current();
        final var pose = new Matrix3x2f(graphics.pose()).scale(viewport.renderScale());
        ((GuiGraphicsExtractorAccess) (Object) graphics).bedrockGuiState().addGuiElement(new Gradient(
            pose, viewport.width(), viewport.height(), this.motion.backgroundScale(now), opacity));
    }

    public void draw(final GuiGraphicsExtractor graphics, final int javaMouseX, final int javaMouseY) {
        final NativeUiViewport viewport = NativeUiViewport.current();
        graphics.pose().pushMatrix();
        graphics.pose().scale(viewport.renderScale());
        try {
            this.draw(graphics, viewport, viewport.pointerX(javaMouseX), viewport.pointerY(javaMouseY));
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void draw(final GuiGraphicsExtractor graphics, final NativeUiViewport viewport, final double mouseX,
                      final double mouseY) {
        final long now = Util.getMillis();
        this.updateStage(now);
        final var access = (DeathScreenAccess) this.screen;
        final boolean hardcore = access.bedrockDeathHardcore();
        final float wrapper = this.motion.wrapperOpacity(now);
        final float width = viewport.width();
        final var reason = BedrockDeathScreenText.lines(BedrockDeathScreenText.spans(this.reasonSource()), MAIN_WIDTH,
            span -> this.text.width(Face.TYPOGRAPHY_BODY, span.text()));
        final Layout layout = layout(viewport, reason);
        this.layout = layout;
        if (wrapper <= 0) {
            return;
        }

        final float message = wrapper * this.motion.messageOpacity(now);
        if (message > 0) {
            final String title = this.text(hardcore ? "gameOverTitle" : "youDied");
            this.text.draw(graphics, Face.TYPOGRAPHY_HEADER3, title, (width - this.text.width(Face.TYPOGRAPHY_HEADER3, title)) / 2,
                layout.titleTop(), fade(TEXT, message), fade(TEXT_SHADOW, message));
            float top = layout.reasonTop();
            for (final var line : reason) {
                float pen = (width - line.width()) / 2;
                for (final var span : line.spans()) {
                    this.text.draw(graphics, Face.TYPOGRAPHY_BODY, span.text(), pen, top, fade(span.color() == 0 ? TEXT : span.color(), message),
                        fade(span.color() == 0 ? TEXT_SHADOW : span.shadow(), message));
                    pen += this.text.width(Face.TYPOGRAPHY_BODY, span.text()) + Face.TYPOGRAPHY_BODY.letterSpacing();
                }
                top += Face.TYPOGRAPHY_BODY.lineHeight();
            }
        }

        final Button primaryButton = this.primary();
        final Button secondaryButton = this.secondary();
        this.button(graphics, Role.PRIMARY, this.text(hardcore ? "exitWorldButton" : "respawn"), layout.mainX(), layout.primaryTop(),
            wrapper * this.motion.primaryOpacity(now), primaryButton, layout.inPrimary(mouseX, mouseY));
        this.button(graphics, Role.SECONDARY, this.text(hardcore ? "spectateWorldButton" : "gameMenu"), layout.mainX(),
            layout.secondaryTop(), wrapper * this.motion.secondaryOpacity(now), secondaryButton, layout.inSecondary(mouseX, mouseY));

        final float progress = wrapper * this.motion.progressOpacity(now);
        if (progress > 0) {
            final var frame = this.spinnerFrame(now);
            final float imageX = (width - PROGRESS_IMAGE) / 2;
            if (frame != null) {
                OreUiImages.image(graphics, frame, imageX, layout.progressImageTop(), imageX + PROGRESS_IMAGE,
                    layout.progressImageTop() + PROGRESS_IMAGE, fade(0xFFFFFFFF, progress));
            }
            final String label = this.text(hardcore ? "savingWorld" : "respawning");
            this.text.draw(graphics, Face.TYPOGRAPHY_BODY, label, (width - this.text.width(Face.TYPOGRAPHY_BODY, label)) / 2,
                layout.progressTextTop(), fade(TEXT, progress), 0);
        }
    }

    /** The native source when it belongs to this reason, otherwise the plain Java reason. */
    private String reasonSource() {
        final var access = (DeathScreenAccess) this.screen;
        final String projected = access.bedrockDeathReason() == null ? "" : access.bedrockDeathReason().getString();
        final var client = Minecraft.getInstance();
        final UUID lifetime = access.bedrockDeathPlayer() == null ? null : BedrockActorState.liveLifetime(access.bedrockDeathPlayer().getUUID());
        final String source = client.getConnection() == null ? null
            : BedrockNativeDeathText.source(client.getConnection().getConnection(), lifetime, projected);
        return source != null ? source : projected;
    }

    private String text(final String key) {
        return this.assets.text(Minecraft.getInstance().options.languageCode, KEYS + key);
    }

    /**
     * The elevated pressable: a 0.2rem border around a 4rem face with specular edges and a 0.4rem shadow strip. While
     * pressed it moves down 0.4rem and drops the strip. Rectangles do not overlap, so opacity applies to the group.
     */
    private void button(final GuiGraphicsExtractor graphics, final Role role, final String label, final float x, final float y,
                        final float opacity, final Button button, final boolean over) {
        if (opacity <= 0) {
            return;
        }
        final boolean enabled = button != null && button.active;
        final boolean down = enabled && this.pressed == button && over;
        final boolean hovered = enabled && over;
        final float top = y + (down ? STRIP : 0);
        final float right = x + MAIN_WIDTH;
        final float bottom = top + BUTTON_FACE + 2 * LINE + (down ? 0 : STRIP);
        final int border = fade(Role.BORDER, opacity);
        fill(graphics, x, top, right, top + LINE, border);
        fill(graphics, x, bottom - LINE, right, bottom, border);
        fill(graphics, x, top + LINE, x + LINE, bottom - LINE, border);
        fill(graphics, right - LINE, top + LINE, right, bottom - LINE, border);
        final float faceLeft = x + LINE;
        final float faceTop = top + LINE;
        final float faceRight = right - LINE;
        final float faceBottom = faceTop + BUTTON_FACE;
        if (!down) {
            fill(graphics, faceLeft, faceBottom, faceRight, bottom - LINE, fade(role.shadow, opacity));
        }
        final int face = down ? role.pressed : hovered ? role.hovered : role.face;
        final int specularTop = over(face, hovered ? role.hoveredTop : role.specularTop);
        final int specularBottom = over(face, hovered ? role.hoveredBottom : role.specularBottom);
        fill(graphics, faceLeft, faceTop, faceRight, faceTop + LINE, fade(specularTop, opacity));
        fill(graphics, faceLeft, faceTop + LINE, faceLeft + LINE, faceBottom, fade(specularTop, opacity));
        fill(graphics, faceLeft + LINE, faceBottom - LINE, faceRight, faceBottom, fade(specularBottom, opacity));
        fill(graphics, faceRight - LINE, faceTop + LINE, faceRight, faceBottom - LINE, fade(specularBottom, opacity));
        fill(graphics, faceLeft + LINE, faceTop + LINE, faceRight - LINE, faceBottom - LINE, fade(face, opacity));
        final float inner = MAIN_WIDTH - 2 * LINE - 2 * LABEL_PADDING;
        final String shown = this.text.ellipsize(role.type, label, inner);
        // The hero label has its shadow only while the button is enabled.
        final int shadow = role.labelShadow != 0 && enabled ? fade(role.labelShadow, opacity) : 0;
        this.text.draw(graphics, role.type, shown, x + (MAIN_WIDTH - this.text.width(role.type, shown)) / 2,
            faceTop + (BUTTON_FACE - role.type.lineHeight()) / 2, fade(role.label, opacity), shadow);
    }

    private OreUiImages.Texture spinnerFrame(final long now) {
        try {
            if (this.spinner == null) {
                final String path = this.assets.images().stream().filter(name -> name.endsWith(".gif")).findFirst()
                    .orElseThrow(() -> new IOException("The OreUI bundle has no progress animation"));
                this.spinner = OreUiAnimation.decode(this.assets.image(path));
                for (final var frame : this.spinner.frames()) {
                    final var pixels = new NativeImage(this.spinner.width(), this.spinner.height(), false);
                    final int[] argb = frame.argb();
                    for (int y = 0; y < this.spinner.height(); y++) {
                        for (int x = 0; x < this.spinner.width(); x++) {
                            pixels.setPixel(x, y, argb[y * this.spinner.width() + x]);
                        }
                    }
                    final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "oreui/death/" + UUID.randomUUID());
                    Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
                    this.frames.add(id);
                }
            }
            final var frame = this.spinner.frame(now - this.created);
            return new OreUiImages.Texture(this.frames.get(this.spinner.frames().indexOf(frame)), this.spinner.width(), this.spinner.height());
        } catch (final IOException | RuntimeException _) {
            return null;
        }
    }

    // Input -----------------------------------------------------------------------------------------------------------

    /** OreUI buttons act on click: press and release over the same enabled button. */
    public boolean mouseClicked(final MouseButtonEvent event) {
        if (this.layout == null) {
            return true;
        }
        final NativeUiViewport viewport = NativeUiViewport.current();
        final double x = viewport.pointerX(event.x());
        final double y = viewport.pointerY(event.y());
        final Button target = this.layout.inPrimary(x, y) ? this.primary() : this.layout.inSecondary(x, y) ? this.secondary() : null;
        this.pressed = target != null && target.active ? target : null;
        return true;
    }

    public boolean mouseReleased(final MouseButtonEvent event) {
        final Button target = this.pressed;
        this.pressed = null;
        if (target == null || this.layout == null || !target.active) {
            return true;
        }
        final NativeUiViewport viewport = NativeUiViewport.current();
        final double x = viewport.pointerX(event.x());
        final double y = viewport.pointerY(event.y());
        final boolean over = target == this.primary() ? this.layout.inPrimary(x, y) : this.layout.inSecondary(x, y);
        if (over) {
            target.playDownSound(Minecraft.getInstance().getSoundManager());
            target.onPress(event);
        }
        return true;
    }

    /** Native places Exit world first in hardcore; the Java list keeps Spectate world first. */
    private Button primary() {
        return this.button(((DeathScreenAccess) this.screen).bedrockDeathHardcore() ? 1 : 0);
    }

    private Button secondary() {
        return this.button(((DeathScreenAccess) this.screen).bedrockDeathHardcore() ? 0 : 1);
    }

    private Button button(final int index) {
        final var buttons = ((DeathScreenAccess) this.screen).bedrockDeathButtons();
        return index < buttons.size() ? buttons.get(index) : null;
    }

    /** Releases text and image resources. Drawing again recreates them. */
    @Override
    public void close() {
        this.text.close();
        for (final Identifier frame : this.frames) {
            Minecraft.getInstance().getTextureManager().release(frame);
        }
        this.frames.clear();
        this.spinner = null;
    }

    // Helpers -----------------------------------------------------------------------------------------------------------

    static int fade(final int argb, final float opacity) {
        final int alpha = Math.round((argb >>> 24) * Math.clamp(opacity, 0F, 1F));
        return alpha << 24 | argb & 0xFFFFFF;
    }

    /** An opaque color with a translucent color composited over it. */
    static int over(final int base, final int top) {
        final float alpha = (top >>> 24) / 255F;
        int out = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            final float channel = (base >> shift & 255) * (1 - alpha) + (top >> shift & 255) * alpha;
            out |= Math.round(channel) << shift;
        }
        return out;
    }

    private static void fill(final GuiGraphicsExtractor graphics, final float x0, final float y0, final float x1, final float y1, final int color) {
        if ((color >>> 24) == 0) {
            return;
        }
        final int left = Math.round(x0);
        final int top = Math.round(y0);
        final int right = Math.round(x1);
        final int bottom = Math.round(y1);
        if (left < right && top < bottom) {
            graphics.fill(left, top, right, bottom, color);
        }
    }

    // Layout ------------------------------------------------------------------------------------------------------------

    /** Boxes in GUI pixels. Button boxes include the 0.4rem shadow strip below the face. */
    record Layout(float mainX, float titleTop, float reasonTop, float primaryTop, float secondaryTop, float progressImageTop,
                  float progressTextTop) {
        boolean inPrimary(final double x, final double y) {
            return this.inButton(x, y, this.primaryTop);
        }

        boolean inSecondary(final double x, final double y) {
            return this.inButton(x, y, this.secondaryTop);
        }

        private boolean inButton(final double x, final double y, final float top) {
            return x >= this.mainX && x < this.mainX + MAIN_WIDTH && y >= top && y < top + BUTTON_HEIGHT;
        }
    }

    /** The vanilla OreUI roles of the hero and secondary buttons. */
    enum Role {
        PRIMARY(0xFF3C8527, 0xFF2A641C, 0xFF1D4D13, 0xFF1D4D13, 0x33FFFFFF, 0x1AFFFFFF, 0x66FFFFFF, 0x4DFFFFFF, 0xFFFFFFFF,
            TEXT_SHADOW, Face.TYPOGRAPHY_PRIMARY_BUTTON),
        SECONDARY(0xFFD0D1D4, 0xFFB1B2B5, 0xFFB1B2B5, 0xFF58585A, 0x99FFFFFF, 0x66FFFFFF, 0xCCFFFFFF, 0x99FFFFFF, 0xFF1E1E1F,
            0, Face.TYPOGRAPHY_BODY);

        static final int BORDER = 0xFF1E1E1F;
        final int face;
        final int hovered;
        final int pressed;
        final int shadow;
        final int specularTop;
        final int specularBottom;
        final int hoveredTop;
        final int hoveredBottom;
        final int label;
        final int labelShadow;
        final Face type;

        Role(final int face, final int hovered, final int pressed, final int shadow, final int specularTop, final int specularBottom,
             final int hoveredTop, final int hoveredBottom, final int label, final int labelShadow, final Face type) {
            this.face = face;
            this.hovered = hovered;
            this.pressed = pressed;
            this.shadow = shadow;
            this.specularTop = specularTop;
            this.specularBottom = specularBottom;
            this.hoveredTop = hoveredTop;
            this.hoveredBottom = hoveredBottom;
            this.label = label;
            this.labelShadow = labelShadow;
            this.type = type;
        }
    }

    /**
     * {@code radial-gradient(50% 50% at 50% 50%, rgba(0,0,0,0.4) 0%, rgba(45,4,4,0.8) 100%)} centered in a background
     * box of {@code scale} times the screen. Colors are sampled on a screen-space grid and interpolate per quad.
     */
    record Gradient(Matrix3x2fc pose, int width, int height, float scale, float opacity) implements GuiElementRenderState {
        private static final int COLUMNS = 48;
        private static final int ROWS = 32;

        @Override
        public void buildVertices(final VertexConsumer vertices) {
            for (int row = 0; row < ROWS; row++) {
                for (int column = 0; column < COLUMNS; column++) {
                    final float x0 = this.width * column / (float) COLUMNS;
                    final float x1 = this.width * (column + 1) / (float) COLUMNS;
                    final float y0 = this.height * row / (float) ROWS;
                    final float y1 = this.height * (row + 1) / (float) ROWS;
                    this.vertex(vertices, x0, y0);
                    this.vertex(vertices, x0, y1);
                    this.vertex(vertices, x1, y1);
                    this.vertex(vertices, x1, y0);
                }
            }
        }

        private void vertex(final VertexConsumer vertices, final float x, final float y) {
            vertices.addVertexWith2DPose(this.pose, x, y).setColor(color(x, y, this.width, this.height, this.scale, this.opacity));
        }

        /** The color at a screen point, interpolated in premultiplied alpha as CSS gradients are. */
        static int color(final float x, final float y, final float width, final float height, final float scale, final float opacity) {
            final float dx = (x - width / 2) / (width * scale / 2);
            final float dy = (y - height / 2) / (height * scale / 2);
            final float t = Math.min(1F, (float) Math.sqrt(dx * dx + dy * dy));
            final float alpha = .4F + .4F * t;
            final float red = 45 * .8F * t / alpha;
            final float other = 4 * .8F * t / alpha;
            return Math.round(alpha * opacity * 255) << 24 | Math.round(red) << 16 | Math.round(other) << 8 | Math.round(other);
        }

        @Override
        public GuiPipeline pipeline() {
            return GuiPipeline.DEFAULT;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public ScreenRectangle scissorArea() {
            return null;
        }

        @Override
        public ScreenRectangle bounds() {
            return new ScreenRectangle(0, 0, this.width, this.height).transformMaxBounds(this.pose);
        }
    }

}
