/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

/** Acquired native fonts retain case-sensitive families and pack-local bitmap metadata. */
final class UiFonts {

    // The native TrueTypeFont display transform scales both glyph axes after cache normalization.
    static final double TTF_DISPLAY_SCALE = 1.5D;
    private static final int MAX_FONTS = 256;
    private static final int MAX_FONT_BYTES = 16 << 20;
    /**
     * The bundle rasterizes each native 64-pixel MSDF cell into a 32-pixel coverage cell. Paired 1.26.60.5 title
     * captures put a native cell at 32/3 label units (a 4/3 em over the 8-unit bitmap font) with the glyph baseline at the
     * bitmap font's baseline. Vanilla Java bitmap providers need whole units, so they round the cell to 11 units with an
     * ascent of 8; the add-on reads the native advance table beside each page for exact metrics.
     */
    static final String SMOOTH_PAGE = ".coverage.png";
    private static final int SMOOTH_CELL_HEIGHT = 11;
    private static final int SMOOTH_ASCENT = 8;
    private static final int ADVANCE_TABLE_BYTES = 4 + 256 * 4;
    private static final int MAX_SMOOTH_PAGE_BYTES = 1 << 20;
    private static final int MAX_SMOOTH_FILES = 1024;
    /**
     * Paired 1.26.60.5 captures space stacked smooth labels 27 pixels apart at UI scale 2 and alternately 53 and 54
     * pixels at font_scale_factor 2: the bitmap font's 10-unit line times the smooth face's 4/3 cell ratio.
     */
    private static final double SMOOTH_LINE_HEIGHT = 40D / 3D;
    private static final int MAX_MSDF_PAGE_BYTES = 8 << 20;
    /** Native MSDF pages are 16x16 grids of 64-pixel cells; coverage pages halve each cell. */
    private static final int MSDF_GRID = 16;
    private static final int MSDF_CELL = 64;
    private static final int COVERAGE_CELL = 32;
    private static final int COVERAGE_SAMPLES = 4;
    /** A paired 1.26.60.5 title fit places the native smooth glyph edge at a median distance of 74/255. */
    private static final int MSDF_NATIVE_EDGE = 74;
    private static final String RUNE_FONT_DEFINITION = "assets/minecraft/font/alt.json";
    /**
     * 1.26.60.5 stores the alias with this name in the font manager's smooth slot while it builds aliases
     * ({@code 0x140ec7f37-0x140ec7f85}), and JSON UI {@code font_type} {@code smooth} draws from that slot.
     */
    private static final String SMOOTH_FONT_ALIAS = "SmoothFontWithHangulFallback";
    private final UiBitmapFonts bitmaps = new UiBitmapFonts();
    private final Map<String, byte[]> files = new LinkedHashMap<>();
    private final Map<String, String> families = new LinkedHashMap<>();
    private final Map<String, String> aliases = new LinkedHashMap<>();
    private final Map<String, Integer> renderHeights = new LinkedHashMap<>();
    private final Map<String, UiFontGlyphs> fileGlyphs = new LinkedHashMap<>();
    /** MSDF families by their page path prefix, for example {@code font/smooth/smooth_}. */
    private final Map<String, String> smoothFamilies = new LinkedHashMap<>();
    /** Bundled coverage pages rasterized from native MSDF atlases, and the native per-page advance tables. */
    private final Map<String, byte[]> smoothPages = new LinkedHashMap<>();

    void load(final Map<String, byte[]> layer) {
        this.load(layer, true);
    }

    /** Downloaded packs retain file precedence without replacing native font registrations. */
    void load(final Map<String, byte[]> layer, final boolean registerDefinitions) {
        this.load(layer, registerDefinitions, false);
    }

    void load(final Map<String, byte[]> layer, final boolean registerDefinitions, final boolean keepJavaFont) {
        this.bitmaps.load(layer, keepJavaFont);
        layer.forEach((path, bytes) -> {
            if (path.startsWith("font/") && JsonUiProgram.safePath(path)
                    && path.endsWith(".ttf") && bytes.length <= MAX_FONT_BYTES && (this.files.containsKey(path) || this.files.size() < MAX_FONTS)) {
                this.files.put(path, bytes);
                this.fileGlyphs.remove(path);
            } else if (path.startsWith("font/") && JsonUiProgram.safePath(path)
                    && (path.endsWith(SMOOTH_PAGE) && bytes.length <= MAX_SMOOTH_PAGE_BYTES || path.endsWith(".fontdata") && bytes.length == ADVANCE_TABLE_BYTES)
                    && (this.smoothPages.containsKey(path) || this.smoothPages.size() < MAX_SMOOTH_FILES)) {
                this.smoothPages.put(path, bytes);
            } else if (path.startsWith("font/") && JsonUiProgram.safePath(path) && path.endsWith(".png")
                    && bytes.length <= MAX_MSDF_PAGE_BYTES && this.msdfPage(path)) {
                // Native draws a pack's replacement MSDF page, so it replaces the bundled coverage page.
                final String coverage = path.substring(0, path.length() - ".png".length()) + SMOOTH_PAGE;
                if (this.smoothPages.containsKey(coverage) || this.smoothPages.size() < MAX_SMOOTH_FILES) {
                    final byte[] page = rasterizeMsdfPage(bytes);
                    if (page != null) {
                        this.smoothPages.put(coverage, page);
                    }
                }
            }
        });
        final byte[] metadata = layer.get("font/font_metadata.json");
        if (!registerDefinitions || metadata == null || metadata.length > JsonUiProgram.MAX_PAYLOAD_BYTES) {
            return;
        }
        try {
            final JsonObject root = JsonParser.parseString(new String(metadata, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!root.has("version") || root.get("version").getAsInt() != 1 || !root.has("fonts")) {
                return;
            }
            for (final JsonElement entry : root.getAsJsonArray("fonts")) {
                if (!entry.isJsonObject()) {
                    continue;
                }
                final JsonObject font = entry.getAsJsonObject();
                if (!font.has("font_name") || !font.has("font_format") || !font.has("font_file")) {
                    continue;
                }
                final String name = font.get("font_name").getAsString();
                if (name.isEmpty() || name.length() > 256 || !this.families.containsKey(name) && this.families.size() >= MAX_FONTS) {
                    continue;
                }
                // A newer declaration also overrides a previously supported family with an unsupported format.
                this.families.remove(name);
                this.renderHeights.remove(name);
                this.smoothFamilies.remove(name);
                if ("msdf".equals(font.get("font_format").getAsString())) {
                    final String prefix = font.get("font_file").getAsString();
                    if (prefix.startsWith("font/") && JsonUiProgram.safePath(prefix + "00" + SMOOTH_PAGE)) {
                        this.smoothFamilies.put(name, prefix);
                    }
                    continue;
                }
                if (!"ttf".equals(font.get("font_format").getAsString())) {
                    continue;
                }
                final String source = font.get("font_file").getAsString();
                final String path = source.endsWith(".ttf") ? source : source + ".ttf";
                if (path.startsWith("font/") && JsonUiProgram.safePath(path)) {
                    final int height = font.has("target_font_render_size") ? font.get("target_font_render_size").getAsInt() : 64;
                    if (height > 0 && height < 256) {
                        this.families.put(name, path);
                        this.renderHeights.put(name, height);
                    }
                }
            }
            if (root.has("font_aliases") && root.get("font_aliases").isJsonArray()) {
                for (final JsonElement entry : root.getAsJsonArray("font_aliases")) {
                    if (!entry.isJsonObject()) {
                        continue;
                    }
                    final JsonObject alias = entry.getAsJsonObject();
                    final String name = JsonUiProgram.string(alias, "alias");
                    if (name.isEmpty() || name.length() > 256 || !this.aliases.containsKey(name)
                            && this.aliases.size() + this.families.size() >= MAX_FONTS) {
                        continue;
                    }
                    this.aliases.remove(name);
                    // Vanilla SmoothSmall overrides the scale factor with 1, and paired captures draw it exactly like
                    // smooth at label factors 1 and 2. No other override value is observable, so those aliases fall back.
                    if (alias.has("font_scale_factor_override") && alias.get("font_scale_factor_override").getAsDouble() != 1
                            || !alias.has("fonts") || !alias.get("fonts").isJsonArray() || alias.getAsJsonArray("fonts").isEmpty()) {
                        continue;
                    }
                    // A whole-string face is available only for an unrestricted, unscaled primary.
                    final JsonElement first = alias.getAsJsonArray("fonts").get(0);
                    if (!first.isJsonObject()) {
                        continue;
                    }
                    final JsonObject reference = first.getAsJsonObject();
                    if (reference.has("font_ranges") || reference.has("font_scale") && reference.get("font_scale").getAsDouble() != 1) {
                        continue;
                    }
                    final String family = JsonUiProgram.string(reference, "font_reference");
                    if (!family.isEmpty() && family.length() <= 256) {
                        this.aliases.put(name, family);
                    }
                }
            }
        } catch (final RuntimeException ignored) {
            // An unusable optional font does not disable the server's entire UI program.
        }
    }

    String id(final String name) {
        final String family = this.family(name);
        if (family == null) {
            return null;
        }
        final String prefix = this.smoothFamilies.get(family);
        if (prefix != null) {
            return this.smoothPages(prefix).isEmpty() ? null : identifier(family);
        }
        final String path = this.families.get(family);
        return path != null && metrics(this.files.get(path), this.renderHeights.getOrDefault(family, 64)) != null ? identifier(family) : null;
    }

    String id(final String name, final String text) {
        final String declared = this.id(name);
        final String smooth = this.smoothPrefix(name);
        if (declared != null && smooth != null) {
            final List<Integer> pages = this.smoothPages(smooth);
            if (text.codePoints().allMatch(character -> Character.isWhitespace(character) || pages.contains(character >> 8))) {
                return declared;
            }
        } else if (declared != null) {
            final UiFontGlyphs glyphs = this.glyphs(name);
            // Older transported programs have identifiers without coverage metadata.
            if (glyphs == null || glyphs.supports(text)) {
                return declared;
            }
        }
        if (name.equals("unicode")) {
            return "viabedrock:unicode";
        }
        if (name.equals("rune") && this.bitmaps.resources().containsKey(RUNE_FONT_DEFINITION)) {
            // Native draws rune labels with the ascii_sga atlas, which converts to Java's alt font.
            return "minecraft:alt";
        }
        final String characters = this.bitmapCharacters();
        if (characters.isEmpty()) {
            return null;
        }
        // Native bitmap labels switch the whole string when any visible character needs Unicode.
        int offset = 0;
        while (offset < text.length()) {
            final int character = text.codePointAt(offset);
            offset += Character.charCount(character);
            if (character == '§' && offset < text.length()) {
                offset += Character.charCount(text.codePointAt(offset));
            } else if (!Character.isWhitespace(character) && characters.indexOf(character) < 0 && !privateUse(character)) {
                return "viabedrock:unicode";
            }
        }
        return null;
    }

    /**
     * Private-use glyphs (U+E000-U+F8FF, the emoticon range vanilla's MinecraftTenEmoticon alias names) draw from their
     * glyph sheets without switching a bitmap label to Unicode. A paired BDS 1.26.60 title control drew "Ag" and "B" in
     * the bitmap font around a pack glyph, while a Han character switches the whole label.
     */
    private static boolean privateUse(final int character) {
        return character >= 0xE000 && character <= 0xF8FF;
    }

    double originScale(final String name) {
        return TTF_DISPLAY_SCALE;
    }

    /**
     * Native 1.26.60.5 truncates a label origin to its font's pixel grid only when the font asks for it
     * ({@code 0x146c0b7b7}): bitmap and TrueType labels snap, while an MSDF title draws from its fractional origin.
     */
    boolean snapsOrigin(final String name) {
        return this.smoothPrefix(name) == null;
    }

    private String smoothPrefix(final String name) {
        final String family = this.family(name);
        return family == null ? null : this.smoothFamilies.get(family);
    }

    /** Pages with both a coverage image and its native advance table, by the high byte of their code points. */
    private List<Integer> smoothPages(final String prefix) {
        final List<Integer> pages = new ArrayList<>();
        for (int page = 0; page < 256; page++) {
            final String name = prefix + pageName(page);
            if (this.smoothPages.containsKey(name + SMOOTH_PAGE) && this.smoothPages.containsKey(name + ".fontdata")) {
                pages.add(page);
            }
        }
        return pages;
    }

    private boolean msdfPage(final String path) {
        for (final String prefix : this.smoothFamilies.values()) {
            if (path.length() == prefix.length() + 2 + ".png".length() && path.startsWith(prefix)
                    && path.substring(prefix.length(), prefix.length() + 2).chars().allMatch(c -> Character.digit(c, 16) >= 0)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Converts a native MSDF page into a white coverage page with half-size cells, as the UI bundle does for the
     * vanilla pages. A sample is inside a glyph where the median of its three bilinear distance channels reaches the
     * native edge, and each output pixel averages a 4x4 grid of samples. Returns null for an unreadable page.
     */
    static byte[] rasterizeMsdfPage(final byte[] png) {
        final BufferedImage source;
        try {
            source = ImageIO.read(new ByteArrayInputStream(png));
        } catch (final IOException | RuntimeException e) {
            return null;
        }
        if (source == null || source.getWidth() != MSDF_GRID * MSDF_CELL || source.getHeight() != MSDF_GRID * MSDF_CELL) {
            return null;
        }
        final int width = source.getWidth();
        final int[] argb = source.getRGB(0, 0, width, source.getHeight(), null, 0, width);
        final int size = MSDF_GRID * COVERAGE_CELL;
        final double scale = (double) width / size;
        final BufferedImage output = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int inside = 0;
                for (int sy = 0; sy < COVERAGE_SAMPLES; sy++) {
                    for (int sx = 0; sx < COVERAGE_SAMPLES; sx++) {
                        final double u = (x + (sx + .5) / COVERAGE_SAMPLES) * scale - .5;
                        final double v = (y + (sy + .5) / COVERAGE_SAMPLES) * scale - .5;
                        final double r = bilinear(argb, width, u, v, 16);
                        final double g = bilinear(argb, width, u, v, 8);
                        final double b = bilinear(argb, width, u, v, 0);
                        if (Math.max(Math.min(r, g), Math.min(Math.max(r, g), b)) >= MSDF_NATIVE_EDGE) {
                            inside++;
                        }
                    }
                }
                output.setRGB(x, y, (int) Math.round(inside * 255D / (COVERAGE_SAMPLES * COVERAGE_SAMPLES)) << 24 | 0xFFFFFF);
            }
        }
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            ImageIO.write(output, "png", bytes);
        } catch (final IOException e) {
            return null;
        }
        return bytes.toByteArray();
    }

    private static double bilinear(final int[] argb, final int width, final double u, final double v, final int shift) {
        final int height = argb.length / width;
        final int x0 = Math.min(Math.max((int) Math.floor(u), 0), width - 1);
        final int y0 = Math.min(Math.max((int) Math.floor(v), 0), height - 1);
        final int x1 = Math.min(x0 + 1, width - 1);
        final int y1 = Math.min(y0 + 1, height - 1);
        final double fx = Math.min(Math.max(u - x0, 0), 1);
        final double fy = Math.min(Math.max(v - y0, 0), 1);
        final double top = (argb[y0 * width + x0] >> shift & 0xFF) * (1 - fx) + (argb[y0 * width + x1] >> shift & 0xFF) * fx;
        final double bottom = (argb[y1 * width + x0] >> shift & 0xFF) * (1 - fx) + (argb[y1 * width + x1] >> shift & 0xFF) * fx;
        return top * (1 - fy) + bottom * fy;
    }

    private static String pageName(final int page) {
        return String.format(Locale.ROOT, "%02X", page);
    }

    private String family(final String name) {
        String family = name.equals("smooth") ? SMOOTH_FONT_ALIAS : name;
        for (int depth = 0; depth < MAX_FONTS; depth++) {
            final String parent = this.aliases.get(family);
            if (parent == null) {
                return family;
            }
            family = parent;
        }
        return null;
    }

    private UiFontGlyphs glyphs(final String name) {
        final String family = this.family(name);
        final String path = family == null ? null : this.families.get(family);
        return path == null || metrics(this.files.get(path), this.renderHeights.getOrDefault(family, 64)) == null
                ? null
                : this.fileGlyphs.computeIfAbsent(path, value -> UiFontGlyphs.read(this.files.get(value)));
    }

    String bitmapCharacters() {
        final String characters = this.bitmaps.characters();
        return characters;
    }

    Map<String, String> ids() {
        final Map<String, String> result = new LinkedHashMap<>();
        for (final String name : this.families.keySet()) {
            final String id = this.id(name);
            if (id != null) {
                result.put(name, id);
            }
        }
        for (final String name : this.smoothFamilies.keySet()) {
            final String id = this.id(name);
            if (id != null) {
                result.put(name, id);
            }
        }
        for (final String name : this.aliases.keySet()) {
            final String id = this.id(name);
            if (id != null) {
                result.put(name, id);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    Double lineHeight(final String name) {
        if (this.smoothPrefix(name) != null) {
            return SMOOTH_LINE_HEIGHT;
        }
        final String family = this.family(name);
        final String path = family == null ? null : this.families.get(family);
        final Metrics metrics = path != null ? metrics(this.files.get(path), this.renderHeights.getOrDefault(family, 64)) : null;
        if (metrics != null) {
            return metrics.lineHeight();
        }
        return null;
    }

    int bitmapAdvance(final int codePoint) {
        return this.bitmaps.advance(codePoint);
    }

    Map<String, byte[]> bitmapResources() {
        return this.bitmaps.resources();
    }

    Map<String, byte[]> resources() {
        final Map<String, byte[]> result = new LinkedHashMap<>();
        this.families.forEach((name, path) -> {
            final byte[] bytes = this.files.get(path);
            final Metrics metrics = metrics(bytes, this.renderHeights.getOrDefault(name, 64));
            if (metrics == null) {
                return;
            }
            final String id = identifier(name);
            final String resource = id.substring("viabedrock:".length());
            final JsonObject face = new JsonObject();
            face.addProperty("type", "ttf");
            face.addProperty("file", id + ".ttf");
            face.addProperty("size", metrics.size());
            face.addProperty("oversample", 8);
            final JsonArray shift = new JsonArray();
            shift.add(0);
            // Java 26.3 GlyphBitmap uses a seven-unit baseline; native TTF normalizes hhea descent.
            shift.add(metrics.baseline() - 7);
            face.add("shift", shift);
            final JsonObject fallback = new JsonObject();
            fallback.addProperty("type", "reference");
            fallback.addProperty("id", "minecraft:default");
            final JsonArray providers = new JsonArray();
            providers.add(face);
            providers.add(fallback);
            final JsonObject definition = new JsonObject();
            definition.add("providers", providers);
            result.put("assets/viabedrock/font/" + resource + ".json", definition.toString().getBytes(StandardCharsets.UTF_8));
            result.put("assets/viabedrock/font/" + resource + ".ttf", bytes);
            final JsonObject nativeLayout = new JsonObject();
            nativeLayout.addProperty("render_height", this.renderHeights.getOrDefault(name, 64));
            final JsonObject nativeMetadata = new JsonObject();
            nativeMetadata.add("viabedrock:truetype", nativeLayout);
            result.put("assets/viabedrock/font/" + resource + ".ttf.mcmeta", nativeMetadata.toString().getBytes(StandardCharsets.UTF_8));
        });
        this.smoothFamilies.forEach((name, prefix) -> {
            final List<Integer> pages = this.smoothPages(prefix);
            if (pages.isEmpty()) {
                return;
            }
            final String id = identifier(name);
            final String resource = id.substring("viabedrock:".length());
            final JsonArray providers = new JsonArray();
            for (final int page : pages) {
                final String file = resource + "/" + pageName(page).toLowerCase(Locale.ROOT);
                final JsonObject provider = new JsonObject();
                provider.addProperty("type", "bitmap");
                provider.addProperty("file", "viabedrock:" + file + ".png");
                // Vanilla Java needs whole units; the add-on reads the native table beside the page for exact advances.
                provider.addProperty("height", SMOOTH_CELL_HEIGHT);
                provider.addProperty("ascent", SMOOTH_ASCENT);
                final JsonArray rows = new JsonArray();
                for (int row = 0; row < 16; row++) {
                    final StringBuilder characters = new StringBuilder();
                    for (int column = 0; column < 16; column++) {
                        final int character = page << 8 | row << 4 | column;
                        characters.append(Character.isISOControl(character) || Character.isSurrogate((char) character) ? '\0' : (char) character);
                    }
                    rows.add(characters.toString());
                }
                provider.add("chars", rows);
                providers.add(provider);
                result.put("assets/viabedrock/textures/" + file + ".png", this.smoothPages.get(prefix + pageName(page) + SMOOTH_PAGE));
                result.put("assets/viabedrock/textures/" + file + ".fontdata", this.smoothPages.get(prefix + pageName(page) + ".fontdata"));
            }
            final JsonObject fallback = new JsonObject();
            fallback.addProperty("type", "reference");
            fallback.addProperty("id", "minecraft:default");
            providers.add(fallback);
            final JsonObject definition = new JsonObject();
            definition.add("providers", providers);
            result.put("assets/viabedrock/font/" + resource + ".json", definition.toString().getBytes(StandardCharsets.UTF_8));
        });
        return Collections.unmodifiableMap(result);
    }

    /** Normalize the native hhea cache, then apply its TTF display transform to outline and baseline. */
    static Metrics metrics(final byte[] bytes) {
        return metrics(bytes, 64);
    }

    static Metrics metrics(final byte[] bytes, final int renderHeight) {
        if (renderHeight <= 0 || renderHeight >= 256 || bytes == null || bytes.length < 12) {
            return null;
        }
        try {
            final ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
            if (buffer.getInt(0) != 0x00010000) {
                return null;
            }
            final int count = Short.toUnsignedInt(buffer.getShort(4));
            if (count > 256 || 12L + count * 16L > bytes.length) {
                return null;
            }
            int units = 0;
            int ascent = 0;
            int descent = 0;
            int gap = 0;
            for (int index = 0; index < count; index++) {
                final int record = 12 + index * 16;
                final int tag = buffer.getInt(record);
                final long offset = Integer.toUnsignedLong(buffer.getInt(record + 8));
                final long length = Integer.toUnsignedLong(buffer.getInt(record + 12));
                if (offset + length > bytes.length) {
                    return null;
                }
                if (tag == 0x68656164 && length >= 20) {
                    units = Short.toUnsignedInt(buffer.getShort((int) offset + 18));
                } else if (tag == 0x68686561 && length >= 8) {
                    ascent = buffer.getShort((int) offset + 4);
                    descent = buffer.getShort((int) offset + 6);
                    if (length >= 10) {
                        gap = buffer.getShort((int) offset + 8);
                    }
                }
            }
            if (units < 16 || ascent <= descent || ascent - descent > 65535) {
                return null;
            }
            final float scale = (float) renderHeight / (ascent - descent);
            final double size = 8D * units / (ascent - descent);
            final double baseline = 8D + (int) (descent * scale) * 8D / renderHeight;
            final double lineHeight = ((int) (ascent * scale) - (int) (descent * scale) + (int) (gap * scale)) * 8D / renderHeight * TTF_DISPLAY_SCALE;
            return lineHeight > 0 && lineHeight <= 4096 ? new Metrics(size * TTF_DISPLAY_SCALE, baseline * TTF_DISPLAY_SCALE, lineHeight) : null;
        } catch (final IndexOutOfBoundsException ignored) {
            return null;
        }
    }

    private static String identifier(final String name) {
        try {
            return "viabedrock:server_ui/" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(name.getBytes(StandardCharsets.UTF_8)), 0, 16);
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    record Metrics(double size, double baseline, double lineHeight) { }

}
