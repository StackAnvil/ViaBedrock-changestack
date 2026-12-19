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
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Each selected atlas retains the layout supplied by its own resource pack. */
final class UiBitmapFonts {

    private static final int COLUMNS = 16;
    private static final int MAX_BYTES = 16 << 20;
    // Bedrock 1.26.60.5 mapping tables, selected by the native bitmap font's legacy flag.
    private static final String LEGACY = "ÀÁÂÈÊËÍÓÔÕÚßãõğİıŒœŞşŴŵžȇ§©™®–‘’ !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~“ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿”¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αβΓπΣσμτΦΘΩδ∞∅∈∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■—";
    private static final String EXTENDED = "ÀÁÂÈÊËÍÓÔÕÚßãõğİıŒœŞşŴŵžȇ§©™®–‘’ !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~“ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿”¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀\0\0\0\0\0\0\0\0\0\0\0\0∞∅∈∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■—ĄąĆćĘęŁłŃńŚśŹźŻżÃÏÝýČčĎďĚěĞĹĺĽľŇňŐőŔŕŘřŠšŤťŮůŰűŽАБВГҐДЕЄЁЖЗИІЙЇКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгґдеєёжзиійїклмнопрстуфхцчшщъыьэюя…ΆΈΉΊΌΎΏΑΒΓΔΕΖΗΘΙΚΛΜΝΞΟΠΡΣΤΥΦΧΨΩΪΫάέήίόύώαβγδεζηθικλμνξοπρςστυφχψωϊϋΐΰ„";
    private final Map<String, Atlas> atlases = new LinkedHashMap<>();
    private final Map<String, UnicodePage> unicode = new LinkedHashMap<>();
    private Converted converted;

    int advance(final int codePoint) {
        return Character.isBmpCodePoint(codePoint) ? this.converted().advances()[codePoint] : 0;
    }

    void load(final Map<String, byte[]> layer) {
        this.load(layer, false);
    }

    void load(final Map<String, byte[]> layer, final boolean keepJavaFont) {
        this.converted = null;
        layer.forEach((path, bytes) -> {
            if (path.matches("font/glyph_[0-9A-F]{2}\\.png") && bytes.length <= MAX_BYTES) {
                this.unicode.put(path, new UnicodePage(bytes, keepJavaFont));
            }
        });
        if (keepJavaFont) {
            return;
        }
        for (final String family : new String[] {"default8", "ascii_sga"}) {
            final Layout layout = layout(layer.get("font/" + family + ".json"));
            // The extended map contains 449 glyphs. At least one complete cell must fit.
            final int capacity = COLUMNS * (128 / layout.height());
            for (int page = 0; page * capacity < layout.mapping().length(); page++) {
                final String path = "font/" + family + (page == 0 ? "" : "_" + page) + ".png";
                final byte[] bytes = layer.get(path);
                if (bytes != null && bytes.length <= MAX_BYTES) {
                    this.atlases.put(path, new Atlas(family, page, layout, bytes));
                }
            }
        }
    }

    Map<String, byte[]> resources() {
        return this.converted().resources();
    }

    String characters() {
        return this.converted().characters();
    }

    private Converted converted() {
        if (this.converted == null) {
            this.converted = this.convert();
        }
        return this.converted;
    }

    private Converted convert() {
        final StringBuilder available = new StringBuilder();
        final short[] advances = new short[65536];
        advances[' '] = 4;
        final Map<String, byte[]> result = new LinkedHashMap<>();
        for (final String family : new String[] {"default8", "ascii_sga"}) {
            final JsonArray providers = new JsonArray();
            final JsonArray controlProviders = new JsonArray();
            final Atlas firstAtlas = this.atlases.get("font/" + family + ".png");
            final int pages = firstAtlas == null ? 0 : firstAtlas.layout().pages();
            this.atlases.forEach((path, atlas) -> {
                if (!family.equals(atlas.family()) || atlas.page() >= pages) {
                    return;
                }
                try {
                    final BufferedImage source = image(atlas.bytes());
                    if (source == null || source.getWidth() < 128 || source.getWidth() > 4096
                            || source.getWidth() % 128 != 0 || source.getHeight() > 4096) {
                        return;
                    }
                    final int scale = source.getWidth() / 128;
                    final int cellHeight = atlas.layout().height() * scale;
                    final int rows = Math.min(128 / atlas.layout().height(), source.getHeight() / cellHeight);
                    if (rows == 0) {
                        return;
                    }
                    // Java divides the entire image by its character grid. Remove native atlas padding.
                    final int renderHeight = Math.max(atlas.layout().height(), 7 - atlas.layout().offset());
                    final int outputHeight = rows * renderHeight * scale;
                    if (outputHeight > 4096) {
                        return;
                    }
                    final BufferedImage image = new BufferedImage(source.getWidth(), outputHeight, BufferedImage.TYPE_INT_ARGB);
                    for (int row = 0; row < rows; row++) {
                        final int[] pixels = source.getRGB(0, row * cellHeight, source.getWidth(), cellHeight, null, 0, source.getWidth());
                        image.setRGB(0, row * renderHeight * scale, source.getWidth(), cellHeight, pixels, 0, source.getWidth());
                    }
                    final ByteArrayOutputStream png = new ByteArrayOutputStream();
                    ImageIO.write(image, "png", png);
                    final String resource = "bedrock_bitmap/" + family + "_" + atlas.page() + ".png";
                    result.put("assets/viabedrock/textures/font/" + resource, png.toByteArray());
                    // Native renderers retain the original page, including atlas and cell padding.
                    final String nativeResource = "bedrock_bitmap/" + family + "_" + atlas.page() + "_native.png";
                    result.put("assets/viabedrock/textures/font/" + nativeResource, atlas.bytes());
                    final JsonObject nativeLayout = new JsonObject();
                    nativeLayout.addProperty("texture", "viabedrock:font/" + nativeResource);
                    nativeLayout.addProperty("height", atlas.layout().height());
                    nativeLayout.addProperty("y_offset", atlas.layout().offset());
                    final JsonObject textureMetadata = new JsonObject();
                    textureMetadata.add("viabedrock:font_atlas", nativeLayout);
                    result.put("assets/viabedrock/textures/font/" + resource + ".mcmeta",
                            textureMetadata.toString().getBytes(StandardCharsets.UTF_8));
                    final JsonObject provider = new JsonObject();
                    provider.addProperty("type", "bitmap");
                    provider.addProperty("file", "viabedrock:font/" + resource);
                    provider.addProperty("height", renderHeight);
                    provider.addProperty("ascent", 7 - atlas.layout().offset());
                    final JsonArray chars = new JsonArray();
                    final String mapping = atlas.layout().mapping();
                    final int first = atlas.page() * COLUMNS * (128 / atlas.layout().height());
                    for (int row = 0; row < rows; row++) {
                        final StringBuilder characters = new StringBuilder(COLUMNS);
                        for (int column = 0; column < COLUMNS; column++) {
                            final int index = first + row * COLUMNS + column;
                            // Java's empty bitmap cell advances one unit. Retain its existing space provider.
                            final char character = index < mapping.length() ? mapping.charAt(index) : '\0';
                            characters.append(character == ' ' ? '\0' : character);
                        }
                        chars.add(characters.toString());
                    }
                    provider.add("chars", chars);
                    providers.add(provider);
                    if (atlas.page() == 0) {
                        // Native bitmap lookup retains raw C0 cells alongside their printable aliases.
                        final JsonObject controls = provider.deepCopy();
                        final JsonArray controlCharacters = new JsonArray();
                        for (int row = 0; row < rows; row++) {
                            final StringBuilder characters = new StringBuilder(COLUMNS);
                            for (int column = 0; column < COLUMNS; column++) {
                                final int character = row * COLUMNS + column;
                                final char mapped = character > 0 && character < 32 ? (char) character : 0;
                                characters.append(mapped);
                                if (mapped != 0 && family.equals("default8")) {
                                    available.append(mapped);
                                }
                            }
                            controlCharacters.add(characters.toString());
                        }
                        controls.add("chars", controlCharacters);
                        controlProviders.add(controls);
                    }
                    if (family.equals("default8")) {
                        measure(advances, image, chars, renderHeight);
                        for (final var row : chars) {
                            row.getAsString().chars().filter(character -> character != 0).forEach(character -> available.append((char) character));
                        }
                    }
                } catch (final IOException | RuntimeException ignored) {
                    // An unusable optional atlas must not disable the accepted pack's other resources.
                }
            });
            controlProviders.forEach(providers::add);
            if (family.equals("default8")) {
                final JsonArray unicodeProviders = new JsonArray();
                final JsonObject space = new JsonObject();
                space.addProperty("type", "space");
                final JsonObject spaceAdvances = new JsonObject();
                spaceAdvances.addProperty(" ", 4);
                space.add("advances", spaceAdvances);
                unicodeProviders.add(space);
                this.unicode.forEach((path, source) -> {
                    final byte[] bytes = source.bytes();
                    try {
                        final BufferedImage image = image(bytes);
                        if (image == null || image.getHeight() < 16 || image.getHeight() > 4096 || image.getWidth() < 16 || image.getWidth() > 4096
                                || image.getWidth() % COLUMNS != 0 || image.getHeight() % COLUMNS != 0) {
                            return;
                        }
                        final int page = Integer.parseInt(path.substring("font/glyph_".length(), path.length() - 4), 16);
                        final String resource = path.toLowerCase(Locale.ROOT);
                        // Private-use pages retain source-pixel size; ordinary Unicode cells cover eight UI units.
                        final int height = page >= 0xE0 && page <= 0xF8 ? image.getHeight() / COLUMNS : 8;
                        final int ascent = height / 2 + 3;
                        final int renderHeight = Math.max(height, ascent);
                        if (renderHeight > height) {
                            final BufferedImage padded = new BufferedImage(image.getWidth(), renderHeight * COLUMNS, BufferedImage.TYPE_INT_ARGB);
                            for (int row = 0; row < COLUMNS; row++) {
                                final int[] pixels = image.getRGB(0, row * height, image.getWidth(), height, null, 0, image.getWidth());
                                padded.setRGB(0, row * renderHeight, image.getWidth(), height, pixels, 0, image.getWidth());
                            }
                            final ByteArrayOutputStream png = new ByteArrayOutputStream();
                            ImageIO.write(padded, "png", png);
                            result.put("assets/viabedrock/textures/" + resource, png.toByteArray());
                        } else {
                            result.put("assets/viabedrock/textures/" + resource, bytes);
                        }
                        final JsonObject provider = new JsonObject();
                        provider.addProperty("type", "bitmap");
                        provider.addProperty("file", "viabedrock:" + resource);
                        provider.addProperty("height", renderHeight);
                        provider.addProperty("ascent", ascent);
                        final JsonArray chars = new JsonArray();
                        for (int row = 0; row < COLUMNS; row++) {
                            final StringBuilder characters = new StringBuilder(COLUMNS);
                            for (int column = 0; column < COLUMNS; column++) {
                                final int character = page * 256 + row * COLUMNS + column;
                                characters.append(character == ' ' ? '\0' : (char) character);
                            }
                            chars.add(characters.toString());
                        }
                        provider.add("chars", chars);
                        // Keep named Unicode labels and private-use icons available in Java mode.
                        if (!source.keepJavaFont() || page >= 0xE0 && page <= 0xF8) {
                            providers.add(provider);
                            measure(advances, image, chars, height);
                        }
                        unicodeProviders.add(provider);
                    } catch (final IOException | RuntimeException ignored) {
                        // Retain the remaining bitmap and Unicode fallbacks when one page is unusable.
                    }
                });
                if (unicodeProviders.size() > 1) {
                    final JsonObject definition = new JsonObject();
                    definition.add("providers", unicodeProviders);
                    result.put("assets/viabedrock/font/unicode.json", definition.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
            if (!providers.isEmpty()) {
                final JsonObject definition = new JsonObject();
                definition.add("providers", providers);
                result.put("assets/minecraft/font/" + (family.equals("default8") ? "default" : "alt") + ".json",
                        definition.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        return new Converted(Collections.unmodifiableMap(result), available.toString(), advances);
    }

    // Stock Java measures the rightmost occupied column, including the left bearing.
    private static void measure(final short[] advances, final BufferedImage image, final JsonArray chars, final int height) {
        final int cellWidth = image.getWidth() / COLUMNS;
        final int cellHeight = image.getHeight() / chars.size();
        for (int row = 0; row < chars.size(); row++) {
            final String glyphs = chars.get(row).getAsString();
            for (int column = 0; column < COLUMNS; column++) {
                final char glyph = glyphs.charAt(column);
                if (glyph == 0 || advances[glyph] != 0) {
                    continue;
                }
                int width = cellWidth;
                search:
                for (; width > 0; width--) {
                    for (int y = 0; y < cellHeight; y++) {
                        if (image.getRGB(column * cellWidth + width - 1, row * cellHeight + y) >>> 24 != 0) {
                            break search;
                        }
                    }
                }
                advances[glyph] = (short) (Math.round((float) width * height / cellHeight) + 1);
            }
        }
    }

    private static BufferedImage image(final byte[] bytes) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            final var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            final var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                // Bound dimensions before allocation, including highly compressed optional atlases.
                final int width = reader.getWidth(0);
                final int height = reader.getHeight(0);
                return width > 0 && width <= 4096 && height > 0 && height <= 4096 ? reader.read(0) : null;
            } finally {
                reader.dispose();
            }
        }
    }

    private static Layout layout(final byte[] metadata) {
        if (metadata != null && metadata.length <= JsonUiProgram.MAX_PAYLOAD_BYTES) {
            try {
                final JsonObject json = JsonParser.parseString(new String(metadata, StandardCharsets.UTF_8)).getAsJsonObject();
                final boolean extended = json.has("ascii_extended") && json.get("ascii_extended").getAsBoolean();
                final int height = integer(json, "ascii_character_height", extended ? 12 : 8);
                final int offset = integer(json, "ascii_character_y_offset", extended ? -3 : 0);
                if (height > 0 && height <= 128 && offset >= -128 && offset <= 128) {
                    return new Layout(height, offset, extended);
                }
            } catch (final RuntimeException ignored) {
                // Missing or malformed optional metadata retains the legacy layout.
            }
        }
        return new Layout(8, 0, false);
    }

    private static int integer(final JsonObject object, final String name, final int fallback) {
        if (!object.has(name)) {
            return fallback;
        }
        if (!object.get(name).isJsonPrimitive() || !object.getAsJsonPrimitive(name).isNumber()) {
            throw new IllegalArgumentException("Invalid bitmap font layout");
        }
        final double number = object.get(name).getAsDouble();
        if (!Double.isFinite(number) || number != Math.rint(number) || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid bitmap font layout");
        }
        return (int) number;
    }

    private record Converted(Map<String, byte[]> resources, String characters, short[] advances) { }

    private record UnicodePage(byte[] bytes, boolean keepJavaFont) { }

    private record Atlas(String family, int page, Layout layout, byte[] bytes) { }

    private record Layout(int height, int offset, boolean extended) {
        String mapping() {
            return this.extended ? EXTENDED : LEGACY;
        }

        int pages() {
            return Math.ceilDiv(this.mapping().length(), COLUMNS * (128 / this.height));
        }
    }

}
