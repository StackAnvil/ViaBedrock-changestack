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
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;

/** Retains native bitmap metrics and sampling on a provider-owned atlas. */
public final class BedrockBitmapFont implements GlyphProvider {

    private static final AtomicLong NEXT_TEXTURE = new AtomicLong();
    private static final int SMOOTH_TABLE_BYTES = 4 + 256 * 4;
    static final float SMOOTH_CELL_UNITS = 32F / 3;
    /** Label units from the unsnapped label origin to a smooth cell's top. */
    static final float SMOOTH_CELL_TOP = -.38F;

    private final NativeImage image;
    private final BedrockBitmapGlyph.Sampling sampling;
    private final Identifier textureId;
    private final Int2ObjectMap<UnbakedGlyph> glyphs = new Int2ObjectOpenHashMap<>();
    private final IntSet supportedGlyphs = IntSets.unmodifiable(this.glyphs.keySet());
    private BedrockDynamicTexture texture;
    private TextureManager textureManager;
    private GlyphRenderTypes renderTypes;
    private boolean closed;

    private BedrockBitmapFont(final NativeImage image, final BedrockBitmapGlyph.Sampling sampling) {
        this.sampling = sampling;
        this.image = image;
        this.textureId = Identifier.fromNamespaceAndPath("viabedrock", "font/native_bitmap/" + NEXT_TEXTURE.getAndIncrement());
    }

    public static boolean ownsUnicode(final Identifier file) {
        return file.getNamespace().equals("viabedrock") && file.getPath().matches("font/glyph_[0-9a-f]{2}\\.png");
    }

    public static GlyphProvider loadUnicode(final ResourceManager resources, final Identifier file, final int[][] grid,
                                     final int height, final int ascent) throws IOException {
        final NativeImage image;
        try (var input = resources.open(file.withPrefix("textures/"))) {
            image = NativeImage.read(input);
        }
        try {
            if (grid.length == 0 || grid[0].length == 0 || image.getWidth() % grid[0].length != 0
                    || image.getHeight() % grid.length != 0) {
                throw new IOException("Invalid native Unicode atlas grid");
            }
            final int cellWidth = image.getWidth() / grid[0].length;
            final int cellHeight = image.getHeight() / grid.length;
            if (cellWidth == 0 || cellHeight == 0) {
                throw new IOException("Empty native Unicode atlas cells");
            }
            final BedrockBitmapFont font = new BedrockBitmapFont(image, BedrockBitmapGlyph.Sampling.UNICODE);
            for (int row = 0; row < grid.length; row++) {
                if (grid[row].length != grid[0].length) {
                    throw new IOException("Unequal native Unicode atlas rows");
                }
                for (int column = 0; column < grid[row].length; column++) {
                    final int codepoint = grid[row][column];
                    if (codepoint == 0) {
                        continue;
                    }
                    final int x = column * cellWidth;
                    final int y = row * cellHeight;
                    final Metrics metrics = measure(codepoint, cellWidth, cellHeight, height,
                            (px, py) -> image.getLuminanceOrAlpha(x + px, y + py) & 255);
                    final Cell cell = new Cell(x, y, cellWidth, cellHeight, image.getWidth(), image.getHeight(),
                            (float) height / cellHeight, metrics.bearing(), 7 - ascent, .01F);
                    font.glyphs.put(codepoint, new Glyph(GlyphInfo.simple(metrics.advance()), cell, font));
                }
            }
            return font;
        } catch (final IOException | RuntimeException error) {
            image.close();
            throw error;
        }
    }

    /** Coverage pages that ViaBedrock rasterized from the native OldSmoothFont MSDF atlases. */
    public static boolean ownsSmooth(final Identifier file) {
        return file.getNamespace().equals("viabedrock") && file.getPath().matches("server_ui/[0-9a-f]{32}/[0-9a-f]{2}\\.png");
    }

    /**
     * Draws a smooth-font page with the native advance table that sits beside it in the same pack. Paired BDS 1.26.60.5
     * title captures at 8 pixels per label unit fit a native cell at 32/3 units, with each glyph advancing by its table
     * value times that size: eight H glyphs step 46.43 pixels and eight i glyphs 16.29 pixels. Native draws MSDF labels
     * from their unsnapped origin, one unit below the label top; with that origin the ink of H, i, A, B and AgB
     * titles matches native rows within 0.1 unit at {@link #SMOOTH_CELL_TOP}. Native samples
     * the distance field, so the coverage page uses linear sampling.
     */
    public static GlyphProvider loadSmooth(final ResourceManager resources, final Identifier file, final int[][] grid)
            throws IOException {
        final var resource = resources.getResourceOrThrow(file.withPrefix("textures/"));
        final var advances = resource.source().getResource(PackType.CLIENT_RESOURCES,
                file.withPrefix("textures/").withPath(path -> path.replaceFirst("\\.png$", ".fontdata")));
        if (advances == null) {
            throw new IOException("Native smooth font page has no advance table");
        }
        final byte[] table;
        try (var input = advances.get()) {
            table = input.readNBytes(SMOOTH_TABLE_BYTES + 1);
        }
        if (table.length != SMOOTH_TABLE_BYTES) {
            throw new IOException("Invalid native smooth advance table");
        }
        final NativeImage image;
        try (var input = resource.open()) {
            image = NativeImage.read(input);
        }
        try {
            if (grid.length != 16 || image.getWidth() != image.getHeight() || image.getWidth() % 16 != 0) {
                throw new IOException("Invalid native smooth font page");
            }
            final int cellSize = image.getWidth() / 16;
            final float scale = SMOOTH_CELL_UNITS / cellSize;
            final ByteBuffer floats = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN);
            final BedrockBitmapFont font = new BedrockBitmapFont(image, BedrockBitmapGlyph.Sampling.COVERAGE);
            for (int row = 0; row < 16; row++) {
                if (grid[row].length != 16) {
                    throw new IOException("Invalid native smooth font row");
                }
                for (int column = 0; column < 16; column++) {
                    final int codepoint = grid[row][column];
                    final float advance = floats.getFloat(4 + (row * 16 + column) * 4);
                    if (codepoint == 0 || !Float.isFinite(advance) || advance < 0 || advance > 4) {
                        continue;
                    }
                    final Cell cell = new Cell(column * cellSize, row * cellSize, cellSize, cellSize, image.getWidth(),
                            image.getHeight(), scale, 0, SMOOTH_CELL_TOP, .01F);
                    font.glyphs.put(codepoint, new Glyph(GlyphInfo.simple(advance * SMOOTH_CELL_UNITS), cell, font));
                }
            }
            return font;
        } catch (final IOException | RuntimeException error) {
            image.close();
            throw error;
        }
    }

    public static boolean ownsBitmap(final Identifier file) {
        return file.getNamespace().equals("viabedrock")
                && file.getPath().matches("font/bedrock_bitmap/(default8|ascii_sga)_[0-9]+\\.png");
    }

    /** Resolve the descriptor and retained page from the converted texture's own pack. */
    public static GlyphProvider loadBitmap(final GlyphProvider source, final ResourceManager resources,
                                           final Identifier file, final int[][] grid) throws IOException {
        NativeImage image = null;
        try {
            final var resource = resources.getResourceOrThrow(file.withPrefix("textures/"));
            final var pack = resource.source();
            final var metadata = pack.getResource(PackType.CLIENT_RESOURCES, file.withPrefix("textures/").withSuffix(".mcmeta"));
            if (metadata == null) {
                return source;
            }
            final NativeLayout layout;
            try (var input = metadata.get()) {
                final var section = ResourceMetadata.fromJsonStream(input).getSection(NativeLayout.TYPE);
                if (section.isEmpty()) {
                    return source;
                }
                layout = section.get();
            }
            final var pixels = pack.getResource(PackType.CLIENT_RESOURCES, layout.texture().withPrefix("textures/"));
            if (pixels == null) {
                throw new IOException("Native font atlas is absent from its descriptor's pack");
            }
            try (var input = pixels.get()) {
                image = NativeImage.read(input);
            }
            if (image.getWidth() < 128 || image.getWidth() > 4096 || image.getWidth() % 128 != 0
                    || image.getHeight() > 4096 || grid.length == 0) {
                throw new IOException("Invalid native bitmap atlas");
            }
            final int cellWidth = image.getWidth() / 16;
            final int cellHeight = layout.height() * (image.getWidth() / 128);
            if ((long) cellHeight * grid.length > image.getHeight()) {
                throw new IOException("Native bitmap cells exceed their atlas");
            }
            final BedrockBitmapFont font = new BedrockBitmapFont(image, BedrockBitmapGlyph.Sampling.POINT);
            for (int row = 0; row < grid.length; row++) {
                if (grid[row].length != 16) {
                    throw new IOException("Invalid native bitmap atlas row");
                }
                for (int column = 0; column < 16; column++) {
                    final int codepoint = grid[row][column];
                    if (codepoint == 0) {
                        continue;
                    }
                    final UnbakedGlyph original = source.getGlyph(codepoint);
                    if (original == null) {
                        continue;
                    }
                    final Cell cell = Cell.bitmap(column, row, cellWidth, cellHeight,
                            image.getWidth(), image.getHeight(), layout.yOffset());
                    font.glyphs.put(codepoint, new Glyph(original.info(), cell, font));
                }
            }
            source.close();
            return font;
        } catch (final IOException | RuntimeException error) {
            if (image != null) {
                image.close();
            }
            source.close();
            throw error;
        }
    }

    static Metrics measure(final int codepoint, final int width, final int height, final int renderHeight,
                           final IntBinaryOperator alpha) {
        int left = width;
        int right = 0;
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (alpha.applyAsInt(x, y) != 0) {
                    left = Math.min(left, x);
                    right = x + 1;
                    break;
                }
            }
        }
        if (left == width && codepoint != 0x3000) {
            return new Metrics(4, 0);
        }
        if (codepoint >= 0xAC00 && codepoint < 0xD7B0) {
            return new Metrics(8, 0);
        }
        if (fullWidth(codepoint)) {
            return new Metrics(9, 0);
        }
        final float scale = (float) renderHeight / height;
        return new Metrics((right - left) * scale + 1, (1 - left) * scale);
    }

    private static boolean fullWidth(final int codepoint) {
        return codepoint >= 0x1100 && codepoint <= 0x11FF
                || codepoint >= 0x3000 && codepoint <= 0x30FF
                || codepoint >= 0x3130 && codepoint <= 0x318F
                || codepoint >= 0x3200 && codepoint <= 0x9FFF
                || codepoint >= 0xA960 && codepoint <= 0xA97F
                || codepoint >= 0xD7B0 && codepoint <= 0xD7FF
                || codepoint >= 0xF900 && codepoint <= 0xFAFF
                || codepoint >= 0xFF01 && codepoint <= 0xFF5E;
    }

    @Override
    public UnbakedGlyph getGlyph(final int codepoint) {
        return this.glyphs.get(codepoint);
    }

    /**
     * Joins each run of adjacent native pages that share a filter into one provider. Native fonts arrive as one bitmap
     * provider per page, up to 256 Unicode pages per font, and Java's FontSet asks every provider in order for every
     * codepoint until one has it. With the native pages ahead of Java's Unicode fallback that is millions of misses per
     * font set, which held the render thread for over a second during each resource reload of a server join. Java's font
     * preparation runs the same search on reload workers first. The joined provider returns the first page's glyph for
     * each codepoint, the same glyph the ordered search selects, and the pages keep their own textures and stay owned by
     * the font manager.
     */
    public static List<GlyphProvider.Conditional> joinPages(final List<GlyphProvider.Conditional> providers) {
        List<GlyphProvider.Conditional> joined = null;
        for (int start = 0; start < providers.size(); ) {
            final GlyphProvider.Conditional first = providers.get(start);
            int end = start;
            while (end < providers.size() && providers.get(end).provider() instanceof BedrockBitmapFont
                    && sameFilter(first.filter(), providers.get(end).filter())) {
                end++;
            }
            if (end - start > 1) {
                if (joined == null) {
                    joined = new ArrayList<>(providers.subList(0, start));
                }
                joined.add(new GlyphProvider.Conditional(new Pages(providers.subList(start, end)), first.filter()));
                start = end;
            } else {
                if (joined != null) {
                    joined.add(first);
                }
                start++;
            }
        }
        return joined == null ? providers : joined;
    }

    /** Filters have no equality, so compare their result for every option combination. */
    private static boolean sameFilter(final FontOption.Filter first, final FontOption.Filter second) {
        if (first == second) {
            return true;
        }
        final FontOption[] options = FontOption.values();
        for (int mask = 0; mask < 1 << options.length; mask++) {
            final Set<FontOption> enabled = EnumSet.noneOf(FontOption.class);
            for (int i = 0; i < options.length; i++) {
                if ((mask & 1 << i) != 0) {
                    enabled.add(options[i]);
                }
            }
            if (first.apply(enabled) != second.apply(enabled)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public IntSet getSupportedGlyphs() {
        return this.supportedGlyphs;
    }

    private synchronized BakedGlyph bake(final GlyphInfo info, final Cell cell) {
        if (this.closed) {
            throw new IllegalStateException("Native bitmap font is closed");
        }
        RenderSystem.assertOnRenderThread();
        if (this.texture == null) {
            final TextureManager manager = Minecraft.getInstance().getTextureManager();
            final BedrockDynamicTexture texture = new BedrockDynamicTexture(this.textureId::toString, this.image);
            boolean registered = false;
            try {
                manager.registerProvider(this.textureId, texture);
                registered = true;
                this.renderTypes = GlyphRenderTypes.createForColorTexture(this.textureId);
            } catch (final RuntimeException error) {
                if (registered) {
                    manager.release(this.textureId);
                } else {
                    texture.close();
                }
                this.closed = true;
                throw error;
            }
            this.textureManager = manager;
            this.texture = texture;
        }
        return new BedrockBitmapGlyph(new BakedSheetGlyph(info, this.renderTypes, this.texture.textureView(),
                cell.u0(), cell.u1(), cell.v0(), cell.v1(), cell.left(), cell.right(), cell.top(), cell.bottom()), cell, this.sampling);
    }

    @Override
    public synchronized void close() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        if (this.texture == null) {
            this.image.close();
        } else if (RenderSystem.isOnRenderThread()) {
            this.textureManager.release(this.textureId);
        } else {
            Minecraft.getInstance().execute(() -> this.textureManager.release(this.textureId));
        }
    }

    /** One lookup for several pages. The font manager closes the pages themselves. */
    private static final class Pages implements GlyphProvider {
        private final Int2ObjectMap<UnbakedGlyph> glyphs = new Int2ObjectOpenHashMap<>();
        private final IntSet supported = IntSets.unmodifiable(this.glyphs.keySet());

        private Pages(final List<GlyphProvider.Conditional> pages) {
            for (final GlyphProvider.Conditional page : pages) {
                final GlyphProvider provider = page.provider();
                provider.getSupportedGlyphs().forEach(codepoint -> {
                    if (!this.glyphs.containsKey(codepoint)) {
                        final UnbakedGlyph glyph = provider.getGlyph(codepoint);
                        if (glyph != null) {
                            this.glyphs.put(codepoint, glyph);
                        }
                    }
                });
            }
        }

        @Override
        public UnbakedGlyph getGlyph(final int codepoint) {
            return this.glyphs.get(codepoint);
        }

        @Override
        public IntSet getSupportedGlyphs() {
            return this.supported;
        }
    }

    record Metrics(float advance, float bearing) {
    }

    /** Source coordinates stay in their original page, including empty space around the glyph. */
    record Cell(int x, int y, int width, int height, int atlasWidth, int atlasHeight,
                float scale, float left, float top, float inset) {
        static Cell bitmap(final int column, final int row, final int width, final int height,
                           final int atlasWidth, final int atlasHeight, final float top) {
            // The native glyph writer expresses its edge inset on the 128-unit bitmap atlas.
            return new Cell(column * width, row * height, width, height, atlasWidth, atlasHeight,
                    8F / width, 0, top, .001F * width / 8);
        }

        // Native normalizes each extent before adding it to the origin. Preserve that float rounding.
        float u0() {
            return (float) this.x / this.atlasWidth;
        }

        float u1() {
            return this.u0() + (this.width - this.inset) / this.atlasWidth;
        }

        float v0() {
            return (float) this.y / this.atlasHeight;
        }

        float v1() {
            return this.v0() + (this.height - this.inset) / this.atlasHeight;
        }

        float right() {
            return this.left + this.width * this.scale;
        }

        float bottom() {
            return this.top + this.height * this.scale;
        }
    }

    private record NativeLayout(Identifier texture, int height, int yOffset) {
        private static final Codec<NativeLayout> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("texture").forGetter(NativeLayout::texture),
                Codec.intRange(1, 128).fieldOf("height").forGetter(NativeLayout::height),
                Codec.intRange(-128, 128).fieldOf("y_offset").forGetter(NativeLayout::yOffset)
        ).apply(instance, NativeLayout::new));
        private static final MetadataSectionType<NativeLayout> TYPE = new MetadataSectionType<>("viabedrock:font_atlas", CODEC);
    }

    private record Glyph(GlyphInfo info, Cell cell, BedrockBitmapFont font) implements UnbakedGlyph {
        @Override
        public BakedGlyph bake(final Stitcher stitcher) {
            return this.font.bake(this.info, this.cell);
        }
    }

}
