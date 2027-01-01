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

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import org.lwjgl.util.freetype.FT_Matrix;
import java.util.Map;
import org.lwjgl.stb.STBTTBitmap;
import org.lwjgl.stb.STBTTVertex;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_CharMap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_Outline;
import org.lwjgl.util.freetype.FreeType;

/** FreeType owns file parsing; STB receives only checked outline vertices, never font bytes. */
public final class BedrockTrueTypeRaster implements AutoCloseable {

    public static final int MAX_FONT_BYTES = 16 * 1024 * 1024;
    private static final int MAX_SIDE = 2048;

    private final Tables tables;
    private final int height;
    private final float scale;
    private final Int2IntOpenHashMap glyphs = new Int2IntOpenHashMap();
    private final Map<Integer, Sampling[]> pages = new HashMap<>();
    /** Glyphs rasterized when the font loads; each is handed out once, to the first bake of its codepoint. */
    private final Map<Integer, Glyph> prepared = new HashMap<>();
    private ByteBuffer data;
    private long library;
    private FT_Face face;
    private boolean closed;

    public BedrockTrueTypeRaster(final byte[] bytes, final int height) throws IOException {
        if (height < 1 || height > 255) {
            throw new IOException("Invalid native font render height");
        }
        if (bytes.length < 12 || bytes.length > MAX_FONT_BYTES) {
            throw new IOException("Native font exceeds file bounds");
        }
        this.height = height;
        try (var stack = MemoryStack.stackPush()) {
            this.data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
            this.tables = new Tables(this.data.asReadOnlyBuffer());
            this.scale = (float) height / (this.tables.ascent - this.tables.descent);
            final var pointer = stack.mallocPointer(1);
            if (FreeType.FT_Init_FreeType(pointer) != 0) {
                throw new IOException("Cannot initialize native font reader");
            }
            this.library = pointer.get(0);
            if (FreeType.FT_New_Memory_Face(this.library, this.data, 0, pointer) != 0) {
                throw new IOException("Invalid native TrueType font");
            }
            this.face = FT_Face.create(pointer.get(0));
            if (this.face.num_glyphs() != this.tables.offsets.length - 1) {
                throw new IOException("Inconsistent native font glyph count");
            }
            FT_CharMap selected = null;
            for (int index = 0; index < this.face.num_charmaps(); index++) {
                final var map = FT_CharMap.create(this.face.charmaps().get(index));
                if (map.platform_id() == 0 || map.platform_id() == 3 && (map.encoding_id() == 1 || map.encoding_id() == 10)) {
                    selected = map;
                }
            }
            if (selected == null || FreeType.FT_Set_Charmap(this.face, selected) != 0) {
                throw new IOException("Native font has no Unicode map");
            }
            final var glyph = stack.mallocInt(1);
            long code = FreeType.FT_Get_First_Char(this.face, glyph);
            while (glyph.get(0) != 0) {
                if (code < 0 || code > 0x10FFFF || glyph.get(0) >= this.tables.offsets.length - 1) {
                    throw new IOException("Invalid native font character mapping");
                }
                this.glyphs.put((int) code, glyph.get(0));
                final long next = FreeType.FT_Get_Next_Char(this.face, code, glyph);
                if (glyph.get(0) != 0 && next <= code) {
                    throw new IOException("Unordered native font character mapping");
                }
                code = next;
            }
        } catch (final IOException | RuntimeException | Error failure) {
            this.close();
            throw failure;
        }
    }

    public IntSet supported() {
        return IntSets.unmodifiable(this.glyphs.keySet());
    }

    public synchronized float advance(final int codepoint) {
        this.requireOpen();
        return this.tables.advance(this.glyphs.get(codepoint)) * this.scale * (8F / this.height) * 1.5F;
    }

    /**
     * Rasterizes the font's first 256-codepoint page ahead of use. Native packs a whole page into its glyph cache at
     * once; doing the same while resources load keeps the first FreeType and STB calls, and the Latin glyphs a server
     * form or label draws first, off the client thread. A glyph that fails here fails again when it is baked.
     */
    public synchronized void preparePage() {
        this.requireOpen();
        for (int codepoint = 0; codepoint < 256; codepoint++) {
            if (!this.glyphs.containsKey(codepoint)) {
                continue;
            }
            try {
                this.prepared.put(codepoint, this.rasterize(codepoint));
            } catch (final IOException _) {
                /* bake reports it */
            }
        }
    }

    public synchronized Glyph raster(final int codepoint) throws IOException {
        this.requireOpen();
        final Glyph ready = this.prepared.remove(codepoint);
        return ready != null ? ready : this.rasterize(codepoint);
    }

    private Glyph rasterize(final int codepoint) throws IOException {
        final int glyph = this.glyphs.get(codepoint);
        if (glyph == 0) {
            throw new IOException("Native font does not contain this character");
        }
        final Box box = this.tables.box(glyph);
        final float rasterScale = this.scale * 2;
        final int x0 = (int) Math.floor(box.left * rasterScale);
        final int y0 = (int) Math.floor(-box.top * rasterScale);
        final int x1 = (int) Math.ceil(box.right * rasterScale);
        final int y1 = (int) Math.ceil(-box.bottom * rasterScale);
        final int width = x1 - x0 + 1;
        final int rows = y1 - y0 + 1;
        if (width < 1 || rows < 1 || width > MAX_SIDE || rows > MAX_SIDE) {
            throw new IOException("Native font glyph exceeds raster bounds");
        }
        final Sampling sampling = this.sampling(codepoint);
        final ByteBuffer pixels = MemoryUtil.memCalloc(width * rows);
        try (var bitmap = STBTTBitmap.malloc();
             var vertices = this.vertices(glyph, new IntOpenHashSet())) {
            for (final var vertex : vertices) {
                if (!box.contains(vertex.x(), vertex.y()) || vertex.type() == 3 && !box.contains(vertex.cx(), vertex.cy())) {
                    throw new IOException("Native font outline exceeds declared bounds");
                }
            }
            if (vertices.hasRemaining() && width > 1 && rows > 1) {
                bitmap.set(width - 1, rows - 1, width, pixels);
                STBTruetype.stbtt_Rasterize(bitmap, .35F, vertices, rasterScale, rasterScale, 0, 0, x0, y0, true);
            }
            // Native cache uses a 2-by-2 box prefilter with a zero sample before each row/column.
            for (int y = 0; y < rows; y++) {
                int previous = 0;
                for (int x = 0; x < width; x++) {
                    final int at = y * width + x;
                    final int value = pixels.get(at) & 255;
                    pixels.put(at, (byte) ((previous + value) >> 1));
                    previous = value;
                }
            }
            for (int x = 0; x < width; x++) {
                int previous = 0;
                for (int y = 0; y < rows; y++) {
                    final int at = y * width + x;
                    final int value = pixels.get(at) & 255;
                    pixels.put(at, (byte) ((previous + value) >> 1));
                    previous = value;
                }
            }
            final byte[] image = new byte[width * rows];
            pixels.get(image);
            final float normalization = 8F / this.height;
            final float baseline = (8 + (int) (this.tables.descent * this.scale) * normalization) * 1.5F;
            return new Glyph(width, rows, (x0 * .5F - .25F) * normalization * 1.5F,
                    baseline + (y0 * .5F - .25F) * normalization * 1.5F,
                    this.advance(codepoint), this.height / 6F, image, sampling);
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    /** Native packs each 256-codepoint page in codepoint order, including one missing-glyph cell. */
    private Sampling sampling(final int codepoint) throws IOException {
        final int page = codepoint >>> 8;
        final Sampling[] cached = this.pages.get(page);
        if (cached != null) {
            return cached[codepoint & 255];
        }
        final int[][] sizes = new int[256][2];
        boolean missing = false;
        final float rasterScale = this.scale * 2;
        for (int index = 0; index < 256; index++) {
            final int glyph = this.glyphs.get((page << 8) + index);
            if (glyph == 0 && missing) {
                continue;
            }
            missing |= glyph == 0;
            final Box box = this.tables.box(glyph);
            sizes[index][0] = (int) Math.ceil(box.right * rasterScale) - (int) Math.floor(box.left * rasterScale) + 2;
            sizes[index][1] = (int) Math.ceil(-box.bottom * rasterScale) - (int) Math.floor(-box.top * rasterScale) + 2;
        }
        // These are the target client's candidates, including its non-power-of-two final page.
        for (final int side : new int[]{256, 512, 1024, 2048, 4086}) {
            final Sampling[] cells = new Sampling[256];
            int x = 0;
            int y = 0;
            int bottom = 0;
            boolean complete = true;
            for (int index = 0; index < 256; index++) {
                final int width = sizes[index][0];
                final int height = sizes[index][1];
                if (width > side || height > side) {
                    complete = false;
                    break;
                }
                if (x + width >= side) {
                    x = 0;
                    y = bottom;
                }
                if (y + height >= side) {
                    complete = false;
                    break;
                }
                cells[index] = new Sampling(side, x + 1, y + 1, width - 1, height - 1);
                x += width;
                bottom = Math.max(bottom, y + height);
            }
            if (complete) {
                this.pages.put(page, cells);
                return cells[codepoint & 255];
            }
        }
        throw new IOException("Native font page exceeds atlas bounds");
    }

    private STBTTVertex.Buffer vertices(final int glyph, final IntSet parents) throws IOException {
        if (parents.size() >= 16 || !parents.add(glyph)) {
            throw new IOException("Cyclic or excessive native glyph composition");
        }
        try {
            final int flags = FreeType.FT_LOAD_NO_SCALE | FreeType.FT_LOAD_NO_HINTING | FreeType.FT_LOAD_NO_BITMAP
                    | FreeType.FT_LOAD_IGNORE_TRANSFORM | FreeType.FT_LOAD_NO_RECURSE;
            if (FreeType.FT_Load_Glyph(this.face, glyph, flags) != 0) {
                throw new IOException("Cannot read native font glyph");
            }
            final var slot = this.face.glyph();
            if (slot.format() == FreeType.FT_GLYPH_FORMAT_OUTLINE) {
                return outlineVertices(slot.outline());
            }
            if (slot.format() != FreeType.FT_GLYPH_FORMAT_COMPOSITE) {
                throw new IOException("Unsupported native glyph format");
            }
            final var components = new ArrayList<Component>();
            try (var stack = MemoryStack.stackPush()) {
                final var index = stack.mallocInt(1);
                final var options = stack.mallocInt(1);
                final var x = stack.mallocInt(1);
                final var y = stack.mallocInt(1);
                final var matrix = FT_Matrix.malloc(stack);
                for (int child = 0; ; child++) {
                    if (FreeType.FT_Get_SubGlyph_Info(slot, child, index, options, x, y, matrix) != 0) {
                        break;
                    }
                    if (child >= 1024 || (options.get(0) & 2) == 0 || index.get(0) < 0 || index.get(0) >= this.tables.offsets.length - 1) {
                        throw new IOException("Unsupported native glyph component");
                    }
                    components.add(new Component(index.get(0), x.get(0), y.get(0), matrix.xx() / 65536F,
                            matrix.yx() / 65536F, matrix.xy() / 65536F, matrix.yy() / 65536F));
                }
            }
            final var vertices = new ArrayList<Vertex>();
            for (final var component : components) {
                try (var child = this.vertices(component.glyph, parents)) {
                    if (vertices.size() + child.remaining() > 24576) {
                        throw new IOException("Native glyph composition exceeds vertex bounds");
                    }
                    // Native STB multiplies by these axis lengths in addition to the component matrix.
                    final float m = (float) Math.sqrt(component.a * component.a + component.b * component.b);
                    final float n = (float) Math.sqrt(component.c * component.c + component.d * component.d);
                    for (final var vertex : child) {
                        vertices.add(new Vertex(vertex.type(),
                                (short) (m * (component.a * vertex.x() + component.c * vertex.y() + component.x)),
                                (short) (n * (component.b * vertex.x() + component.d * vertex.y() + component.y)),
                                (short) (m * (component.a * vertex.cx() + component.c * vertex.cy() + component.x)),
                                (short) (n * (component.b * vertex.cx() + component.d * vertex.cy() + component.y))));
                    }
                }
            }
            final var result = STBTTVertex.calloc(Math.max(1, vertices.size()));
            for (final var vertex : vertices) {
                vertex(result, vertex.type, vertex.x, vertex.y, vertex.cx, vertex.cy);
            }
            return result.flip();
        } finally {
            parents.remove(glyph);
        }
    }

    // Match native STB's integer midpoints and contour closure after FreeType reads the points.
    private static STBTTVertex.Buffer outlineVertices(final FT_Outline outline) throws IOException {
        final int count = outline.n_points();
        final int contours = outline.n_contours();
        if (count < 0 || count > 8192 || contours < 0 || contours > 2048 || FreeType.FT_Outline_Check(outline) != 0) {
            throw new IOException("Invalid or oversized native font outline");
        }
        final var vertices = STBTTVertex.calloc(Math.max(1, count + contours * 2));
        try {
            for (int point = 0; point < count; point++) {
                final var value = outline.points().get(point);
                if (value.x() < Short.MIN_VALUE || value.x() > Short.MAX_VALUE || value.y() < Short.MIN_VALUE || value.y() > Short.MAX_VALUE
                        || (outline.tags().get(point) & 3) > 1) {
                    throw new IOException("Native font outline exceeds declared bounds");
                }
            }
            int begin = 0;
            for (int contour = 0; contour < contours; contour++) {
                final int end = Short.toUnsignedInt(outline.contours().get(contour));
                int point = begin;
                int sx = (int) outline.points().get(point).x();
                int sy = (int) outline.points().get(point).y();
                final boolean startOff = (outline.tags().get(point) & 1) == 0;
                final int scx = sx;
                final int scy = sy;
                if (startOff) {
                    if (point == end) {
                        throw new IOException("Native font contour has no curve endpoint");
                    }
                    final var next = outline.points().get(point + 1);
                    if ((outline.tags().get(point + 1) & 1) == 0) {
                        sx = (sx + (int) next.x()) >> 1;
                        sy = (sy + (int) next.y()) >> 1;
                    } else {
                        sx = (int) next.x();
                        sy = (int) next.y();
                        point++;
                    }
                }
                vertex(vertices, 1, sx, sy, 0, 0);
                boolean off = false;
                int cx = 0;
                int cy = 0;
                for (point++; point <= end; point++) {
                    final int x = (int) outline.points().get(point).x();
                    final int y = (int) outline.points().get(point).y();
                    if ((outline.tags().get(point) & 1) == 0) {
                        if (off) {
                            vertex(vertices, 3, (cx + x) >> 1, (cy + y) >> 1, cx, cy);
                        }
                        cx = x;
                        cy = y;
                        off = true;
                    } else {
                        vertex(vertices, off ? 3 : 2, x, y, off ? cx : 0, off ? cy : 0);
                        off = false;
                    }
                }
                if (startOff) {
                    if (off) {
                        vertex(vertices, 3, (cx + scx) >> 1, (cy + scy) >> 1, cx, cy);
                    }
                    vertex(vertices, 3, sx, sy, scx, scy);
                } else {
                    vertex(vertices, off ? 3 : 2, sx, sy, off ? cx : 0, off ? cy : 0);
                }
                begin = end + 1;
            }
            return vertices.flip();
        } catch (final IOException | RuntimeException | Error failure) {
            vertices.free();
            throw failure;
        }
    }

    private static void vertex(final STBTTVertex.Buffer vertices, final int type, final int x, final int y, final int cx, final int cy) {
        final long at = vertices.get().address();
        MemoryUtil.memPutShort(at + STBTTVertex.X, (short) x);
        MemoryUtil.memPutShort(at + STBTTVertex.Y, (short) y);
        MemoryUtil.memPutShort(at + STBTTVertex.CX, (short) cx);
        MemoryUtil.memPutShort(at + STBTTVertex.CY, (short) cy);
        MemoryUtil.memPutByte(at + STBTTVertex.TYPE, (byte) type);
    }

    private void requireOpen() {
        if (this.closed) {
            throw new IllegalStateException("Native TrueType font is closed");
        }
    }

    @Override
    public synchronized void close() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        if (this.face != null) {
            FreeType.FT_Done_Face(this.face);
        }
        if (this.library != 0) {
            FreeType.FT_Done_FreeType(this.library);
        }
        if (this.data != null) {
            MemoryUtil.memFree(this.data);
        }
        this.pages.clear();
        this.prepared.clear();
    }

    private record Component(int glyph, int x, int y, float a, float b, float c, float d) {
    }

    private record Vertex(int type, int x, int y, int cx, int cy) {
    }

    public record Glyph(int width, int height, float left, float top, float advance, float oversample, byte[] pixels, Sampling sampling) {
    }

    public record Sampling(int side, int x, int y, int width, int height) {
        /** Retain native UNORM16 rounding in texel space when Java relocates the bitmap. */
        float correction(final boolean horizontal, final boolean end) {
            final int texel = horizontal ? this.x + (end ? this.width : 0) : this.y + (end ? this.height : 0);
            final float uv = texel * (1F / this.side);
            final int packed = Math.min(65535, (int) (uv * 65536F));
            return (packed / 65535F) * this.side - texel;
        }
    }

    private record Box(int left, int bottom, int right, int top) {
        boolean contains(final int x, final int y) {
            return x >= this.left && x <= this.right && y >= this.bottom && y <= this.top;
        }
    }

    private static final class Tables {
        final int ascent;
        final int descent;
        final int horizontalMetrics;
        final int[] offsets;
        final ByteBuffer glyf;
        final ByteBuffer hmtx;

        Tables(final ByteBuffer bytes) throws IOException {
            try {
                final var data = bytes.order(ByteOrder.BIG_ENDIAN);
                final int count = Short.toUnsignedInt(data.getShort(4));
                if (data.getInt(0) != 0x10000 || count < 1 || count > 256 || 12L + count * 16L > bytes.capacity()) {
                    throw new IOException("Invalid native TrueType directory");
                }
                final Map<Integer, ByteBuffer> tables = new HashMap<>();
                for (int index = 0; index < count; index++) {
                    final int at = 12 + index * 16;
                    final long start = Integer.toUnsignedLong(data.getInt(at + 8));
                    final long length = Integer.toUnsignedLong(data.getInt(at + 12));
                    if (start + length > bytes.capacity() || tables.put(data.getInt(at), data.slice((int) start, (int) length).order(ByteOrder.BIG_ENDIAN)) != null) {
                        throw new IOException("Invalid native font table span");
                    }
                }
                final var head = table(tables, 0x68656164, 54);
                final var hhea = table(tables, 0x68686561, 36);
                final var maxp = table(tables, 0x6D617870, 6);
                final int glyphs = Short.toUnsignedInt(maxp.getShort(4));
                this.ascent = hhea.getShort(4);
                this.descent = hhea.getShort(6);
                this.horizontalMetrics = Short.toUnsignedInt(hhea.getShort(34));
                if (glyphs == 0 || this.ascent <= this.descent || this.horizontalMetrics < 1 || this.horizontalMetrics > glyphs) {
                    throw new IOException("Invalid native font metrics");
                }
                this.hmtx = table(tables, 0x686D7478, this.horizontalMetrics * 4 + (glyphs - this.horizontalMetrics) * 2);
                this.glyf = table(tables, 0x676C7966, 0);
                final int format = head.getShort(50);
                if (format != 0 && format != 1) {
                    throw new IOException("Invalid native glyph offset format");
                }
                final var loca = table(tables, 0x6C6F6361, (glyphs + 1) * (format == 0 ? 2 : 4));
                this.offsets = new int[glyphs + 1];
                long previous = 0;
                for (int glyph = 0; glyph <= glyphs; glyph++) {
                    final long value = format == 0 ? Short.toUnsignedInt(loca.getShort(glyph * 2)) * 2L : Integer.toUnsignedLong(loca.getInt(glyph * 4));
                    if (value < previous || value > this.glyf.capacity()) {
                        throw new IOException("Invalid native glyph span");
                    }
                    this.offsets[glyph] = (int) value;
                    previous = value;
                }
            } catch (final IndexOutOfBoundsException malformed) {
                throw new IOException("Truncated native font tables", malformed);
            }
        }

        private static ByteBuffer table(final Map<Integer, ByteBuffer> tables, final int tag, final int minimum) throws IOException {
            final var table = tables.get(tag);
            if (table == null || table.capacity() < minimum) {
                throw new IOException("Missing or truncated native font table");
            }
            return table;
        }

        int advance(final int glyph) {
            return Short.toUnsignedInt(this.hmtx.getShort(Math.min(glyph, this.horizontalMetrics - 1) * 4));
        }

        Box box(final int glyph) throws IOException {
            final int at = this.offsets[glyph];
            if (at == this.offsets[glyph + 1]) {
                return new Box(0, 0, 0, 0);
            }
            if (this.offsets[glyph + 1] - at < 10) {
                throw new IOException("Truncated native glyph header");
            }
            final var box = new Box(this.glyf.getShort(at + 2), this.glyf.getShort(at + 4), this.glyf.getShort(at + 6), this.glyf.getShort(at + 8));
            if (box.left > box.right || box.bottom > box.top) {
                throw new IOException("Invalid native glyph bounds");
            }
            return box;
        }
    }

}
