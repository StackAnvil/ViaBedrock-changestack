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
package net.raphimc.viabedrock.api.resourcepack.content;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.util.GsonUtil;
import net.pistonmaster.cubeconverter.image.PackImage;
import net.pistonmaster.cubeconverter.resource.LanguageFile;
import net.pistonmaster.cubeconverter.resource.PackFiles;
import net.pistonmaster.cubeconverter.resource.PackJson;
import net.pistonmaster.cubeconverter.resource.PackResources;
import net.pistonmaster.cubeconverter.resource.TextureSet;
import net.raphimc.viabedrock.api.util.JsonUtil;
import org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Content implements PackFiles<byte[]> {

    private final Set<String> storedZipEntries = new HashSet<>();

    private final Map<String, Map<String, String>> langCache = new ConcurrentHashMap<>();

    private final PackFiles<byte[]> files;

    public Content(final PackFiles<byte[]> files) {
        this.files = files;
    }

    public static Content of(final PackFiles<byte[]> files) {
        return files instanceof Content content ? content : new Content(files);
    }

    @Override
    public Content source() {
        final PackFiles<byte[]> source = this.files.source();
        return source == this.files ? this : of(source);
    }

    @Override
    public String selectedSubpack() {
        return this.files.selectedSubpack();
    }

    @Override
    public List<String> files() {
        return this.files.files();
    }

    @Override
    public boolean contains(final String path) {
        return this.files.contains(path);
    }

    @Override
    public byte[] get(final String path) {
        return this.files.get(path);
    }

    @Override
    public final boolean put(final String path, final byte[] data) {
        final boolean replaced = this.putBytes(path, data);
        this.storedZipEntries.remove(path);
        return replaced;
    }

    /** Stores an already compressed payload without another deflation pass when exporting the ZIP. */
    public final boolean putStored(final String path, final byte[] data) {
        final boolean replaced = this.putBytes(path, data);
        this.storedZipEntries.add(path);
        return replaced;
    }

    public final boolean isStored(final String path) {
        return this.storedZipEntries.contains(path);
    }

    protected boolean putBytes(final String path, final byte[] data) {
        this.langCache.remove(path);
        return this.files.put(path, data);
    }

    public String getString(final String path) {
        final byte[] bytes = this.get(path);
        if (bytes == null) {
            return null;
        }

        return new String(bytes, StandardCharsets.UTF_8);
    }

    public boolean putString(final String path, final String string) {
        return this.put(path, string.getBytes(StandardCharsets.UTF_8));
    }

    public Map<String, String> getLang(final String path) {
        return this.langCache.computeIfAbsent(path, key -> {
            final byte[] input = this.get(key);
            return input == null ? Map.of() : LanguageFile.parse(input).translations();
        });
    }

    public JsonObject getJson(final String path) {
        final byte[] bytes = this.get(path);
        return bytes == null ? null : PackJson.object(bytes);
    }

    public static JsonElement parseJson(final byte[] bytes) {
        return PackJson.parse(bytes);
    }

    public JsonObject getSortedJson(final String path) {
        return JsonUtil.sort(this.getJson(path), Comparator.naturalOrder());
    }

    public boolean putJson(final String path, final JsonObject json) {
        return this.putString(path, GsonUtil.getGson().toJson(json));
    }

    /** The classic pipeline uses only the color channel of the winning texture set. */
    public static LazyImage textureSetColor(final PackResources resources, final String path) {
        final TextureSet.Resolved set = resources.textureSet(path);
        if (set == null) {
            return null;
        }
        try {
            final BufferedImage color = PackImage.materialColor(set, Runtime.getRuntime().maxMemory() / Integer.BYTES);
            return new LazyImage(PackImage.png(color), "png");
        } catch (final IOException | IllegalArgumentException invalidMaterial) {
            return null;
        }
    }

    public LazyImage readableImage(final String path) {
        try {
            final LazyImage image = this.getImage(path);
            // PNG export preserves the original bytes, so it cannot validate the image for us.
            return image != null && image.getImage() != null ? image : null;
        } catch (final IllegalArgumentException | UncheckedIOException invalidImage) {
            return null;
        }
    }

    public LazyImage getShortnameImage(final String path) {
        final String fullPath = this.resolveTexture(path);
        return fullPath == null ? null : this.getImage(fullPath);
    }

    public LazyImage getImage(final String path) {
        final byte[] bytes = this.get(path);
        if (bytes == null) {
            return null;
        }

        final String format = PackImage.format(path, bytes);
        return format == null ? null : new LazyImage(bytes, format);
    }

    public boolean putPngImage(final String path, final LazyImage image) {
        return this.put(path, image.getPngBytes());
    }

    public boolean putPngImage(final String path, final BufferedImage image) {
        try {
            return this.put(path, PackImage.png(image));
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void putAll(final Content content) {
        for (String path : content.files()) {
            this.copyFrom(content, path, path);
        }
    }

    public void copyFrom(final Content content, final String sourcePath, final String targetPath) {
        if (content.isStored(sourcePath)) {
            this.putStored(targetPath, content.get(sourcePath));
        } else {
            this.put(targetPath, content.get(sourcePath));
        }
    }

    public byte[] toZip() throws IOException {
        final var output = UnsynchronizedByteArrayOutputStream.builder().setBufferSize(4 * 1024 * 1024).get();
        this.writeZip(output);
        return output.toByteArray();
    }

    /** Writes the deterministic archive and closes the supplied output. */
    public void writeZip(final OutputStream output) throws IOException {
        ResourcePackZipWriter.write(this, output);
    }

    public static class LazyImage {

        private final byte[] bytes;
        private final String format;
        private PackImage image;
        private boolean undecodable;

        public LazyImage(final byte[] bytes, final String format) {
            this.bytes = bytes;
            this.format = format;
        }

        /** Returns null when no reader supports the format or the image data cannot be decoded. */
        public BufferedImage getImage() {
            return this.read(false);
        }

        /** Return the sampled colors for a rendered texture, including single-channel opacity. */
        public BufferedImage getTexture() {
            return this.read(true);
        }

        private BufferedImage read(final boolean texture) {
            if (this.undecodable) {
                return null;
            }
            try {
                return this.decode(this.bytes, texture);
            } catch (final IOException e) {
                // Bedrock's libpng and Java's stb_image ignore a bad zlib checksum after the last row. ImageIO does not.
                final byte[] repaired = PngZlibChecksum.repair(this.bytes);
                if (repaired != null) {
                    try {
                        return this.decode(repaired, texture);
                    } catch (final IOException unreadable) {
                        // A corrupt or incomplete image still fails after checksum repair.
                    }
                }
                this.undecodable = true;
                return null;
            }
        }

        private BufferedImage decode(final byte[] bytes, final boolean texture) throws IOException {
            final PackImage source = this.image != null ? this.image : new PackImage(bytes, this.format,
                    ImageDecodingLimit.maxPixels(Runtime.getRuntime().maxMemory()));
            final BufferedImage result = texture ? source.texture() : source.image();
            this.image = source;
            return result;
        }

        public byte[] getPngBytes() {
            return this.getPngBytes(false);
        }

        public byte[] getPngBytes(final boolean forceWrite) {
            if (this.format.equals("png") && !forceWrite) {
                return this.bytes;
            } else {
                try {
                    return PackImage.png(this.getImage());
                } catch (final IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }

    }

}
