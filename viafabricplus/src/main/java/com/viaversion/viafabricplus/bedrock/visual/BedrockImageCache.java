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
package com.viaversion.viafabricplus.bedrock.visual;

import net.minecraft.client.gui.GuiPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/** Loads Xbox and Realm imagery without blocking the game thread. */
public final class BedrockImageCache {

    private static final int MAX_IMAGES = 128;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final Map<String, Image> IMAGES = new LinkedHashMap<>(16, 0.75F, true);
    private static final Set<String> LOADING = new HashSet<>();
    private static final int MAX_FAILURES = 256;
    /**
     * Keys that failed to load and are not requested again. Remote and encoded images can supply any number of
     * distinct keys, so only the latest failures are kept.
     */
    static final Set<String> FAILED = Collections.newSetFromMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<String, Boolean> eldest) {
            return this.size() > MAX_FAILURES;
        }
    });

    private BedrockImageCache() {
    }

    public static boolean drawRemote(
            final GuiGraphicsExtractor graphics,
            final String url,
            final int x,
            final int y,
            final int width,
            final int height) {
        return drawRemote(graphics, url, x, y, width, height, false);
    }

    public static boolean drawRemote(
            final GuiGraphicsExtractor graphics,
            final String url,
            final int x,
            final int y,
            final int width,
            final int height,
            final boolean contain) {
        if (url.isBlank()) {
            return false;
        }
        final URI uri;
        try {
            final URI parsed = URI.create(url);
            uri = URI.create(parsed.toString().replaceFirst("^http:", "https:"));
        } catch (final Exception _) {
            return false;
        }
        final String host = uri.getHost();
        if (!"https".equals(uri.getScheme())
                || uri.getUserInfo() != null
                || uri.getPort() != -1
                || host == null
                || !trustedImageHost(host)) {
            return false;
        }
        return draw(
                graphics,
                uri.toString(),
                () -> {
                    final HttpRequest request =
                            HttpRequest.newBuilder(uri)
                                    .timeout(Duration.ofSeconds(15))
                                    .GET()
                                    .build();
                    final HttpResponse<byte[]> response =
                            HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
                    if (response.statusCode() != 200) {
                        throw new IOException("Image returned HTTP " + response.statusCode());
                    }
                    return response.body();
                },
                2048,
                x,
                y,
                width,
                height,
                contain);
    }

    public static boolean drawEncoded(final GuiGraphicsExtractor graphics, final String key, final String encoded,
                                      final int x, final int y, final int width, final int height) {
        if (encoded.isBlank() || encoded.length() > MAX_BYTES * 4 / 3 + 128) {
            return false;
        }
        final int separator = encoded.indexOf(',');
        final String data = encoded.startsWith("data:image/") && separator > 0
            ? encoded.substring(separator + 1) : encoded;
        return draw(graphics, "encoded:" + key + ':' + encoded.length() + ':' + encoded.hashCode(),
            () -> Base64.getDecoder().decode(data), 2048, x, y, width, height);
    }

    private static boolean trustedImageHost(final String host) {
        return host.equals("xboxlive.com") || host.endsWith(".xboxlive.com")
            || host.equals("xbox.com") || host.endsWith(".xbox.com")
            || host.equals("minecraft.net") || host.endsWith(".minecraft.net")
            || host.equals("minecraft-services.net") || host.endsWith(".minecraft-services.net")
            || host.matches("content\\d+\\.prod\\.catalog\\.playfab\\.com");
    }

    public static boolean drawBundled(final GuiGraphicsExtractor graphics, final String resource,
                                      final int x, final int y, final int width, final int height) {
        return draw(graphics, resource, () -> {
            try (InputStream stream = BedrockImageCache.class.getResourceAsStream(resource)) {
                if (stream == null) {
                    throw new IOException("Bundled Bedrock image is missing");
                }
                return stream.readAllBytes();
            }
        }, 4096, x, y, width, height);
    }

    public static boolean drawScreenshot(
            final GuiGraphicsExtractor graphics,
            final Path path,
            final int x,
            final int y,
            final int width,
            final int height) {
        return drawScreenshot(graphics, path, x, y, width, height, false);
    }

    public static boolean drawScreenshot(
            final GuiGraphicsExtractor graphics,
            final Path path,
            final int x,
            final int y,
            final int width,
            final int height,
            final boolean contain) {
        return draw(
                graphics,
                "screenshot:" + path.toUri(),
                () -> {
                    if (Files.size(path) > 32L * 1024 * 1024) {
                        throw new IOException("Screenshot is too large");
                    }
                    final BufferedImage original = ImageIO.read(path.toFile());
                    if (original == null
                            || original.getWidth() > 8192
                            || original.getHeight() > 8192) {
                        throw new IOException("Invalid screenshot dimensions");
                    }
                    final int longest = Math.max(original.getWidth(), original.getHeight());
                    final double scale = Math.min(1D, 512D / longest);
                    final int scaledWidth = Math.max(1, (int) (original.getWidth() * scale));
                    final int scaledHeight = Math.max(1, (int) (original.getHeight() * scale));
                    final BufferedImage thumbnail =
                            new BufferedImage(
                                    scaledWidth, scaledHeight, BufferedImage.TYPE_INT_ARGB);
                    final Graphics2D painter = thumbnail.createGraphics();
                    try {
                        painter.setRenderingHint(
                                RenderingHints.KEY_INTERPOLATION,
                                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        painter.drawImage(original, 0, 0, scaledWidth, scaledHeight, null);
                    } finally {
                        painter.dispose();
                    }
                    final ByteArrayOutputStream encoded = new ByteArrayOutputStream();
                    ImageIO.write(thumbnail, "png", encoded);
                    return encoded.toByteArray();
                },
                2048,
                x,
                y,
                width,
                height,
                contain);
    }

    private static boolean draw(
            final GuiGraphicsExtractor graphics,
            final String key,
            final ImageSource source,
            final int sourceLimit,
            final int x,
            final int y,
            final int width,
            final int height) {
        return draw(graphics, key, source, sourceLimit, x, y, width, height, false);
    }

    private static boolean draw(
            final GuiGraphicsExtractor graphics,
            final String key,
            final ImageSource source,
            final int sourceLimit,
            final int x,
            final int y,
            final int width,
            final int height,
            final boolean contain) {
        final Image image = IMAGES.get(key);
        if (image != null) {
            final Placement placement = place(image.width(), image.frameHeight(), width, height, contain);
            if (placement != null) {
                graphics.blit(GuiPipeline.TEXTURED, image.id(), x + placement.x(), y + placement.y(),
                    placement.u(), placement.v() + image.frameOffset(), placement.width(), placement.height(),
                    placement.sourceWidth(), placement.sourceHeight(), image.width(), image.height());
            }
            return true;
        }
        if (!FAILED.contains(key) && LOADING.add(key)) {
            CompletableFuture.supplyAsync(() -> {
                try {
                    final byte[] bytes = source.read();
                    if (bytes.length > MAX_BYTES) {
                        throw new IOException("Image is too large");
                    }
                    if (bytes.length >= 6 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') {
                        final Animation animation = animation(bytes);
                        if (animation != null) {
                            final ByteArrayOutputStream output = new ByteArrayOutputStream();
                            ImageIO.write(animation.strip(), "png", output);
                            return new Decoded(NativeImage.read(output.toByteArray()), animation.ends());
                        }
                    }
                    final NativeImage pixels = NativeImage.read(isPng(bytes)
                        ? bytes : convertImage(bytes, sourceLimit));
                    if (pixels.getWidth() > sourceLimit || pixels.getHeight() > sourceLimit) {
                        pixels.close();
                        throw new IOException("Image dimensions are too large");
                    }
                    if (pixels.getWidth() > 2048 || pixels.getHeight() > 2048) {
                        final int longest = Math.max(pixels.getWidth(), pixels.getHeight());
                        final int scaledWidth = Math.max(1, pixels.getWidth() * 2048 / longest);
                        final int scaledHeight = Math.max(1, pixels.getHeight() * 2048 / longest);
                        final NativeImage scaled = new NativeImage(pixels.format(), scaledWidth, scaledHeight, false);
                        try {
                            pixels.resizeSubRectTo(0, 0, pixels.getWidth(), pixels.getHeight(), scaled);
                            return new Decoded(scaled, null);
                        } catch (final Exception exception) {
                            scaled.close();
                            throw exception;
                        } finally {
                            pixels.close();
                        }
                    }
                    return new Decoded(pixels, null);
                } catch (final Exception exception) {
                    throw new IllegalStateException("Could not load image", exception);
                }
            }).whenComplete((decoded, error) -> Minecraft.getInstance().execute(() -> {
                LOADING.remove(key);
                if (error != null) {
                    FAILED.add(key);
                    ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock image", error);
                    return;
                }
                final NativeImage pixels = decoded.pixels();
                final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock",
                    "image/" + UUID.randomUUID());
                Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(() -> key, pixels));
                IMAGES.put(key, new Image(id, pixels.getWidth(), pixels.getHeight(), decoded.ends()));
                if (IMAGES.size() > MAX_IMAGES) {
                    final Iterator<Image> oldest = IMAGES.values().iterator();
                    Minecraft.getInstance().getTextureManager().release(oldest.next().id());
                    oldest.remove();
                }
            }));
        }
        return false;
    }

    /**
     * Places an image in a target box: scaled to fit inside it when contained, otherwise cropped from the center to
     * cover it. Returns null for an empty box, such as a thumbnail in a window too small for it.
     */
    @Nullable
    static Placement place(final int imageWidth, final int imageHeight, final int width, final int height,
                                     final boolean contain) {
        if (width <= 0 || height <= 0) {
            return null;
        }
        if (contain) {
            final double scale = Math.min((double) width / imageWidth, (double) height / imageHeight);
            final int fittedWidth = Math.max(1, (int) (imageWidth * scale));
            final int fittedHeight = Math.max(1, (int) (imageHeight * scale));
            return new Placement((width - fittedWidth) / 2, (height - fittedHeight) / 2, fittedWidth, fittedHeight,
                0, 0, imageWidth, imageHeight);
        }
        int sourceWidth = imageWidth;
        int sourceHeight = imageHeight;
        if ((long) sourceWidth * height > (long) sourceHeight * width) {
            sourceWidth = Math.max(1, sourceHeight * width / height);
        } else {
            sourceHeight = Math.max(1, sourceWidth * height / width);
        }
        return new Placement(0, 0, width, height, (imageWidth - sourceWidth) / 2F, (imageHeight - sourceHeight) / 2F,
            sourceWidth, sourceHeight);
    }

    private static boolean isPng(final byte[] bytes) {
        return bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P'
            && bytes[2] == 'N' && bytes[3] == 'G';
    }

    private static byte[] convertImage(final byte[] bytes, final int limit) throws IOException {
        final BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null || image.getWidth() > limit || image.getHeight() > limit) {
            throw new IOException("Invalid Bedrock image");
        }
        final int longest = Math.max(image.getWidth(), image.getHeight());
        final double scale = Math.min(1D, 2048D / longest);
        final int width = Math.max(1, (int) (image.getWidth() * scale));
        final int height = Math.max(1, (int) (image.getHeight() * scale));
        final BufferedImage converted = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D painter = converted.createGraphics();
        try {
            painter.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            painter.drawImage(image, 0, 0, width, height, null);
        } finally {
            painter.dispose();
        }
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(converted, "png", output)) {
            throw new IOException("Could not encode Bedrock image");
        }
        return output.toByteArray();
    }

    // Gatherings badges use complete GIF frames. Pack them into one bounded texture so
    // animation needs neither network requests nor texture uploads on the render thread.
    @Nullable
    static Animation animation(final byte[] bytes) throws IOException {
        final ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(input);
            final int width = reader.getWidth(0);
            final int height = reader.getHeight(0);
            if (width <= 0 || height <= 0 || width > 2048 || height > 1024) {
                return null;
            }
            final int count = reader.getNumImages(true);
            if (count < 2 || count > Math.min(128, 2048 / height)) {
                return null;
            }
            final int[] ends = new int[count];
            final BufferedImage strip = new BufferedImage(width, height * count, BufferedImage.TYPE_INT_ARGB);
            final Graphics2D painter = strip.createGraphics();
            try {
                int elapsed = 0;
                for (int i = 0; i < count; i++) {
                    if (reader.getWidth(i) != width || reader.getHeight(i) != height) {
                        return null;
                    }
                    final var metadata = reader.getImageMetadata(i);
                    final var root = (IIOMetadataNode) metadata.getAsTree(metadata.getNativeMetadataFormatName());
                    final var control = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
                    final int delay = control == null ? 0 : Integer.parseInt(control.getAttribute("delayTime"));
                    elapsed += delay > 0 ? delay * 10 : 100;
                    ends[i] = elapsed;
                    painter.drawImage(reader.read(i), 0, i * height, null);
                }
            } finally {
                painter.dispose();
            }
            return new Animation(strip, ends);
        } finally {
            reader.dispose();
        }
    }

    @FunctionalInterface
    private interface ImageSource {
        byte[] read() throws Exception;
    }

    record Animation(BufferedImage strip, int[] ends) {
    }

    private record Decoded(NativeImage pixels, int @Nullable [] ends) {
    }

    private record Image(Identifier id, int width, int height, int @Nullable [] ends) {
        int frameHeight() {
            return this.ends == null ? this.height : this.height / this.ends.length;
        }

        int frameOffset() {
            if (this.ends == null) {
                return 0;
            }
            final int time = Math.floorMod(System.nanoTime() / 1_000_000L, this.ends[this.ends.length - 1]);
            int frame = 0;
            while (time >= this.ends[frame]) {
                frame++;
            }
            return frame * this.frameHeight();
        }
    }

    /** A blit offset from the target box's top-left corner. */
    record Placement(int x, int y, int width, int height, float u, float v, int sourceWidth, int sourceHeight) {
    }

}
