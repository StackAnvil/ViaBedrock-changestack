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
package com.viaversion.viafabricplus.bedrock.render.font;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.viaversion.viafabricplus.bedrock.render.font.BedrockBitmapFont.Cell;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4fc;

/** Carries native cell geometry through GUI text and preserves Java's world-text path. */
final class BedrockBitmapGlyph implements BakedGlyph {

    private final BakedSheetGlyph glyph;
    private final Cell cell;
    private final Sampling sampling;

    BedrockBitmapGlyph(final BakedSheetGlyph glyph, final Cell cell, final Sampling sampling) {
        this.sampling = sampling;
        this.glyph = glyph;
        this.cell = cell;
    }

    @Override
    public GlyphInfo info() {
        return this.glyph.info();
    }

    @Override
    public TextRenderable.Styled createGlyph(final float x, final float y, final int color, final int shadowColor,
                                             final Style style, final float boldOffset, final float shadowOffset) {
        final var source = this.glyph.createGlyph(x, y, color, shadowColor, style, boldOffset, shadowOffset);
        final var gui = style.isItalic()
                ? this.glyph.createGlyph(x, y, color, shadowColor, style.withItalic(false), boldOffset, shadowOffset) : source;
        final GuiPipeline pipeline = switch (this.sampling) {
            case POINT -> BedrockBitmapPipeline.GUI;
            // Native smooths Unicode pages only at UI scale 1.
            case UNICODE -> NativeUiViewport.current().scale() == 1 ? BedrockBitmapPipeline.GUI_SMOOTH : BedrockBitmapPipeline.GUI;
            case COVERAGE -> BedrockBitmapPipeline.GUI_COVERAGE;
        };
        return new Instance(source, gui, this.cell, style.isItalic(), pipeline);
    }

    /** D3D11 sets up interpolation on positions snapped to the nearest even n.8 raster coordinate. */
    static float rasterSnap(final float value, final int guiScale) {
        final float rasterScale = 256 * guiScale;
        return (float) Math.rint(value * rasterScale) / rasterScale;
    }

    /** Point-sampled bitmap pages, native-smoothed Unicode pages, and linearly sampled smooth-font coverage pages. */
    enum Sampling {

        POINT, UNICODE, COVERAGE

    }

    private record Instance(TextRenderable.Styled source, TextRenderable.Styled gui, Cell cell, boolean italic,
                            GuiPipeline pipeline) implements TextRenderable.Styled {
        @Override
        public void render(final Matrix4fc pose, final VertexConsumer vertices, final int light, final boolean inverseDepth) {
            if (inverseDepth) {
                this.gui.render(pose, new CellVertices(vertices, this.cell, Minecraft.getInstance().getWindow().getGuiScale(), this.italic), light, true);
            } else {
                this.source.render(pose, vertices, light, false);
            }
        }

        @Override
        public RenderType renderType(final Font.DisplayMode mode) {
            return this.source.renderType(mode);
        }

        @Override
        public GpuTextureView textureView() {
            return this.source.textureView();
        }

        @Override
        public GuiPipeline guiPipeline() {
            return this.pipeline;
        }

        @Override
        public Style style() {
            return this.source.style();
        }

        @Override
        public float left() {
            return this.italic ? Math.min(this.source.left(), this.gui.left() - 1) : this.source.left();
        }

        @Override
        public float top() {
            return this.source.top();
        }

        @Override
        public float right() {
            return this.italic ? Math.max(this.source.right(), this.gui.right() + 1) : this.source.right();
        }

        @Override
        public float bottom() {
            return this.source.bottom();
        }

        @Override
        public float activeLeft() {
            return this.italic ? Math.min(this.source.activeLeft(), this.gui.activeLeft() - 1) : this.source.activeLeft();
        }

        @Override
        public float activeTop() {
            return this.source.activeTop();
        }

        @Override
        public float activeRight() {
            return this.italic ? Math.max(this.source.activeRight(), this.gui.activeRight() + 1) : this.source.activeRight();
        }

        @Override
        public float activeBottom() {
            return this.source.activeBottom();
        }
    }

    /**
     * Carries native vertex precision and top-edge coverage into Java's offscreen GUI target.
     * One native 8-bit raster step selects the top half-pixel edge; the shader cancels its UV displacement.
     */
    private static final class CellVertices implements VertexConsumer {
        private final VertexConsumer target;
        private final Cell cell;
        private final int guiScale;
        private final boolean italic;
        private int vertex;

        private CellVertices(final VertexConsumer target, final Cell cell, final int guiScale, final boolean italic) {
            this.target = target;
            this.cell = cell;
            this.guiScale = guiScale;
            this.italic = italic;
        }

        @Override
        public VertexConsumer addVertex(final float x, final float y, final float z) {
            this.target.addVertex(rasterSnap(x, this.guiScale),
                rasterSnap(y, this.guiScale) - 1F / (256 * this.guiScale), z);
            return this;
        }

        @Override
        public VertexConsumer addVertex(final Matrix4fc pose, final float x, final float y, final float z) {
            final int corner = this.vertex++ & 3;
            final float shear = this.italic ? (corner == 0 || corner == 3 ? 1 : -1) : 0;
            return VertexConsumer.super.addVertex(pose, half(x + shear), half(y), half(z));
        }

        private static float half(final float value) {
            return Float.float16ToFloat(Float.floatToFloat16(value));
        }

        @Override
        public VertexConsumer setColor(final int r, final int g, final int b, final int a) {
            this.target.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setColor(final int color) {
            this.target.setColor(color);
            return this;
        }

        @Override
        public VertexConsumer setUv(final float u, final float v) {
            this.target.setUv(u, v).setUv1(this.cell.x(), this.cell.y()).setUv3(this.cell.width(), this.cell.height());
            return this;
        }

        @Override
        public VertexConsumer setUv1(final int u, final int v) {
            this.target.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(final int u, final int v) {
            this.target.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv3(final float u, final float v) {
            this.target.setUv3(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(final float x, final float y, final float z) {
            this.target.setNormal(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(final float width) {
            this.target.setLineWidth(width);
            return this;
        }
    }

}
