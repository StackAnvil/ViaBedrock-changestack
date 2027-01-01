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
package com.viaversion.viafabricplus.bedrock.screen.form;

import net.pistonmaster.stackanvil.text.StyledText;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.pistonmaster.stackanvil.oreui.OreUiAssets;
import net.pistonmaster.stackanvil.oreui.OreUiGlyphs;
import net.pistonmaster.stackanvil.oreui.OreUiText;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Form text in the OreUI faces, in native UI units. Body text (Minecraft Seven Pixel Perfect), headers (Minecraft Ten
 * v2) and control text (Minecraft Seven v2) draw from the OreUI bundle through the OreUI glyph pipeline at physical
 * resolution. Without the shaping library they fall back to the Java font, scaled to their size.
 * Other OreUI routes reuse this renderer for their typography types.
 */
public final class BedrockDataDrivenText implements AutoCloseable {

    private final Font font;
    private final Map<String, OreUiAssets.Face> faces = new HashMap<>();
    // Layout measures every frame; shaping the same strings again would be wasted work.
    private final LinkedHashMap<Key, Float> widths = new LinkedHashMap<>(256, .75F, true);
    private final LinkedHashMap<Key, OreUiText.Prepared> prepared = new LinkedHashMap<>(256, .75F, true);
    private OreUiText oreUi;
    private OreUiGlyphs glyphs;
    private boolean unavailable;

    /** Text drawn in native UI units, rasterized at the native UI scale. */
    public BedrockDataDrivenText(final Font font) {
        this.font = font;
    }

    /**
     * Applies the HBUI {@code §} palette used by OreUI text (qI): colors per code, {@code §l} and {@code §o} removed,
     * {@code §r} resets. This differs from the Java palette.
     */
    static Formatted format(final String raw) {
        final var result = StyledText.format(raw);
        return new Formatted(result.text(), result.colors());
    }

    /** Letter-spaced text is measured and drawn one character at a time. */
    private static boolean spaced(final Face face, final String text) {
        return face.letterSpacing() != 0 && text.codePointCount(0, text.length()) > 1;
    }

    public float width(final Face face, final String text) {
        if (text.isEmpty()) {
            return 0;
        }
        final Key key = new Key(face, text, this.guiScale());
        final Float cached = this.widths.get(key);
        if (cached != null) {
            return cached;
        }
        final float width = this.measure(face, text);
        this.widths.put(key, width);
        if (this.widths.size() > 4096) {
            this.widths.pollFirstEntry();
        }
        return width;
    }

    private float measure(final Face face, final String text) {
        if (spaced(face, text)) {
            // Letter spacing follows every character but the last, as in OreUI line construction.
            float width = 0;
            int characters = 0;
            for (int index = 0; index < text.length(); index = text.offsetByCodePoints(index, 1), characters++) {
                width += this.width(face, text.substring(index, text.offsetByCodePoints(index, 1)));
            }
            return width + face.letterSpacing() * (characters - 1);
        }
        final var prepared = this.prepare(face, text);
        if (prepared != null) {
            final float scale = this.guiScale();
            return prepared.run().advanceX() / 64F * (face.size() * scale / prepared.shapingPixels()) / scale;
        }
        return this.font.width(text) * face.size() / this.font.lineHeight;
    }

    /**
     * Wraps at spaces, then breaks words that are wider than a line. The space at a break is dropped unless it starts a
     * color span. Every paragraph keeps at least one line.
     */
    List<Formatted> wrap(final Face face, final Formatted text, final float width) {
        return StyledText.wrap(value -> this.width(face, value), new StyledText.Formatted(text.text(), text.colors()), width)
                .stream().map(line -> new Formatted(line.text(), line.colors())).toList();
    }

    /** Single-line text cut with an ellipsis, as {@code text-overflow: ellipsis}. */
    public String ellipsize(final Face face, final String text, final float width) {
        return StyledText.ellipsize(value -> this.width(face, value), text, width);
    }

    /** Draws one line whose line box starts at {@code top}. {@code shadow} is an ARGB color or 0 for none. */
    void draw(final GuiGraphicsExtractor graphics, final Face face, final Formatted line, final float x, final float top,
              final int color, final int shadow) {
        float pen = x;
        int index = 0;
        final String text = line.text();
        while (index < text.length()) {
            final int runColor = line.colors()[index];
            int end = index + 1;
            while (end < text.length() && line.colors()[end] == runColor) {
                end++;
            }
            final String run = text.substring(index, end);
            this.drawRun(graphics, face, run, pen, top, runColor == 0 ? color : runColor | color & 0xFF000000, shadow);
            pen += this.width(face, run) + (end < text.length() ? face.letterSpacing() : 0);
            index = end;
        }
    }

    public void draw(final GuiGraphicsExtractor graphics, final Face face, final String text, final float x, final float top,
                     final int color, final int shadow) {
        this.drawRun(graphics, face, text, x, top, color, shadow);
    }

    private void drawRun(final GuiGraphicsExtractor graphics, final Face face, final String text, final float x, final float top,
                         final int color, final int shadow) {
        if (text.isEmpty()) {
            return;
        }
        if (spaced(face, text)) {
            float pen = x;
            for (int index = 0; index < text.length(); index = text.offsetByCodePoints(index, 1)) {
                final String character = text.substring(index, text.offsetByCodePoints(index, 1));
                this.drawRun(graphics, face, character, pen, top, color, shadow);
                pen += this.width(face, character) + face.letterSpacing();
            }
            return;
        }
        final var prepared = this.prepare(face, text);
        if (prepared != null) {
            final float scale = this.guiScale();
            graphics.pose().pushMatrix();
            try {
                graphics.pose().scale(1F / scale, 1F / scale);
                final var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
                // The OreUI text shadow is a 0.2rem offset copy.
                if (shadow != 0) {
                    this.glyphs.drawLine(graphics, prepared, (x + 1) * scale, (top + 1) * scale, face.size() * scale,
                        face.lineHeight() * scale, tint(shadow), sampler, false);
                }
                this.glyphs.drawLine(graphics, prepared, x * scale, top * scale, face.size() * scale, face.lineHeight() * scale,
                    tint(color), sampler, false);
                return;
            } catch (final IOException | RuntimeException failure) {
                this.disable(failure);
            } finally {
                graphics.pose().popMatrix();
            }
        }
        final float factor = face.size() / this.font.lineHeight;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, top + (face.lineHeight() - face.size()) / 2);
            graphics.pose().scale(factor, factor);
            if (shadow != 0) {
                graphics.text(this.font, text, 1, 1, shadow, false);
            }
            graphics.text(this.font, text, 0, 0, color, false);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private OreUiText.Prepared prepare(final Face face, final String text) {
        if (this.unavailable || text.isEmpty()) {
            return null;
        }
        final Key key = new Key(face, text, this.guiScale());
        final OreUiText.Prepared cached = this.prepared.get(key);
        if (cached != null) {
            return cached;
        }
        final OreUiText.Prepared result = this.shape(face, text);
        if (result != null) {
            this.prepared.put(key, result);
            if (this.prepared.size() > 512) {
                this.prepared.pollFirstEntry();
            }
        }
        return result;
    }

    private OreUiText.Prepared shape(final Face face, final String text) {
        try {
            if (this.oreUi == null) {
                this.oreUi = OreUiText.bundled();
                this.glyphs = new OreUiGlyphs();
            }
            final OreUiAssets.Face resolved = this.faces.computeIfAbsent(face.family, family -> this.oreUi.assets().faces().stream()
                .filter(candidate -> candidate.family().equals(family) && candidate.weight() == 400 && candidate.style().equals("normal"))
                .findFirst().orElse(null));
            if (resolved == null) {
                throw new IOException("Missing the OreUI face " + face.family);
            }
            return this.oreUi.prepareDefault(resolved, Math.max(1, Math.round(face.size() * this.guiScale())), text, "en");
        } catch (final IOException | RuntimeException | LinkageError failure) {
            this.disable(failure);
            return null;
        }
    }

    private void disable(final Throwable failure) {
        if (this.unavailable) {
            return;
        }
        this.unavailable = true;
        this.widths.clear();
        this.prepared.clear();
        ViaFabricPlusBedrock.impl().logger().warn("OreUI form text is unavailable; using the Java font", failure);
        this.close();
    }

    private float guiScale() {
        return NativeUiViewport.current().scale();
    }

    private static OreUiGlyphs.Tint tint(final int argb) {
        return new OreUiGlyphs.Tint((argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, (argb >>> 24) / 255F);
    }

    @Override
    public void close() {
        try {
            if (this.oreUi != null) {
                this.oreUi.close();
            }
        } catch (final IOException _) {
        }
        if (this.glyphs != null) {
            this.glyphs.close();
        }
        this.oreUi = null;
        this.glyphs = null;
    }

    /** CSS face, font size, line height and letter spacing in GUI pixels (rem × 5). */
    public enum Face {
        HEADER("Minecraft Ten v2", 12F, 12F, 0F),
        BODY("Minecraft Seven Pixel Perfect", 9F, 9F, 0F),
        LABEL("Minecraft Seven v2", 8F, 10F, 0F),
        DESCRIPTION("Minecraft Seven v2", 7F, 10F, 0F),
        INPUT("Minecraft Seven v2", 8F, 14F, 0F),
        /** Typography {@code header3}: 3.2rem on a 4rem line with 0.04rem letter spacing. */
        TYPOGRAPHY_HEADER3("Minecraft Ten v2", 16F, 20F, .2F),
        /** Typography {@code body}, also used by {@code secondaryButton}: 1.6rem on a 2rem line. */
        TYPOGRAPHY_BODY("Minecraft Seven v2", 8F, 10F, .2F),
        /** Typography {@code primaryButton}: 2rem on a 2.4rem line. */
        TYPOGRAPHY_PRIMARY_BUTTON("Minecraft Ten v2", 10F, 12F, .2F);

        final String family;
        private final float size;
        private final float lineHeight;
        private final float letterSpacing;

        public float lineHeight() {
            return this.lineHeight;
        }

        public float letterSpacing() {
            return this.letterSpacing;
        }

        public float size() {
            return this.size;
        }

        Face(final String family, final float size, final float lineHeight, final float letterSpacing) {
            this.family = family;
            this.size = size;
            this.lineHeight = lineHeight;
            this.letterSpacing = letterSpacing;
        }
    }

    /** Text with one color per character; 0 keeps the element color. */
    record Formatted(String text, int[] colors) {
        static Formatted plain(final String text) {
            return new Formatted(text, new int[text.length()]);
        }

        Formatted sub(final int start, final int end) {
            final int[] slice = new int[end - start];
            System.arraycopy(this.colors, start, slice, 0, slice.length);
            return new Formatted(this.text.substring(start, end), slice);
        }
    }

    private record Key(Face face, String text, float scale) {
    }

}
