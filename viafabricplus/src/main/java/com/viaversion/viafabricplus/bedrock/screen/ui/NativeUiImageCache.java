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

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.Flow;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import javax.imageio.ImageIO;

/** Bounded asynchronous public images, cached by target version and complete URL without account credentials. */
public final class NativeUiImageCache {

    public static final int MAX_BYTES = 4 * 1024 * 1024;
    public static final int MAX_PIXELS = 4 * 1024 * 1024;
    private static final int MAX_SIZE = 2048;
    private static final int MAX_SOURCE_SIZE = 16384;
    private static final int MAX_ENTRIES = 128;
    private static final long MAX_CACHE_BYTES = 64L * 1024 * 1024;
    private static final Duration AGE = Duration.ofDays(7);
    private final Path directory;
    private final HttpClient http;
    private final Executor executor;
    private final Predicate<URI> allowed;
    private final Map<URI, CompletableFuture<Data>> pending = new LinkedHashMap<>(16, .75F, true);

    public NativeUiImageCache(final Path directory, final String version, final HttpClient http, final Executor executor) {
        this(directory, version, http, executor, NativeUiImageCache::https);
    }

    // Tests use a separately owned loopback server; production always uses the HTTPS policy above.
    public NativeUiImageCache(final Path directory, final String version, final HttpClient http,
                         final Executor executor, final Predicate<URI> allowed) {
        if (!version.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException("Invalid image cache version");
        }
        this.directory = directory.resolve(version);
        this.http = http;
        this.executor = executor;
        this.allowed = allowed;
    }

    synchronized CompletableFuture<Data> load(final String url) {
        final URI uri;
        try {
            uri = URI.create(url);
            if (url.length() > 4096 || !this.allowed.test(uri)) {
                throw new IllegalArgumentException("Unsupported image URL");
            }
        } catch (final RuntimeException error) {
            return CompletableFuture.failedFuture(error);
        }
        final var existing = this.pending.get(uri);
        if (existing != null && !existing.isCompletedExceptionally()) {
            return existing;
        }
        if (existing != null) {
            this.pending.remove(uri, existing);
        }
        this.pruneMemory();
        if (this.pending.size() >= MAX_ENTRIES) {
            return CompletableFuture.failedFuture(new IOException("Too many menu images"));
        }
        final CompletableFuture<Data> result;
        try {
            result = CompletableFuture.supplyAsync(() -> {
                try {
                    final Path file = this.directory.resolve(hash(uri.toString()) + ".png");
                    if (Files.isRegularFile(file)) {
                        try {
                            if (Files.size(file) <= MAX_BYTES && Files.getLastModifiedTime(file).toInstant().plus(AGE).isAfter(Instant.now())) {
                                try (var input = Files.newInputStream(file)) {
                                    return decode(input.readNBytes(MAX_BYTES + 1));
                                }
                            }
                        } catch (final IOException | RuntimeException _) {
                            // Replace an incomplete or corrupt entry with a fresh bounded download.
                        }
                    }
                    final Data data = decode(this.download(uri, 0, System.nanoTime() + TimeUnit.SECONDS.toNanos(20)));
                    this.store(file, data.bytes);
                    return data;
                } catch (final Exception error) {
                    throw new CompletionException(error);
                }
            }, this.executor);
        } catch (final RejectedExecutionException busy) {
            return CompletableFuture.failedFuture(new IOException("Menu image queue is full", busy));
        }
        this.pending.put(uri, result);
        result.whenComplete((_, failure) -> {
            synchronized (this) {
                if (failure != null) {
                    this.pending.remove(uri, result);
                }
                this.pruneMemory();
            }
        });
        return result;
    }

    private byte[] download(final URI uri, final int redirects, final long deadline) throws Exception {
        if (!this.allowed.test(uri)) {
            throw new IOException("Unsupported image redirect");
        }
        final long remaining = deadline - System.nanoTime();
        if (remaining <= 0) {
            throw new TimeoutException("Menu image request timed out");
        }
        final var request = HttpRequest.newBuilder(uri).timeout(Duration.ofNanos(Math.min(remaining, TimeUnit.SECONDS.toNanos(15))))
            .header("Accept", "image/png,image/jpeg").GET().build();
        final var responseFuture = this.http.sendAsync(request, _ -> new LimitedBody());
        final HttpResponse<byte[]> response;
        try {
            response = responseFuture.get(remaining, TimeUnit.NANOSECONDS);
        } finally {
            if (!responseFuture.isDone()) {
                responseFuture.cancel(true);
            }
        }
        if (response.statusCode() >= 300 && response.statusCode() <= 399) {
            if (redirects >= 3) {
                throw new IOException("Too many image redirects");
            }
            final String location = response.headers().firstValue("Location").orElseThrow(() -> new IOException("Missing image redirect"));
            return this.download(uri.resolve(location), redirects + 1, deadline);
        }
        if (response.statusCode() != 200) {
            throw new IOException("Menu image request failed");
        }
        return response.body();
    }

    public static boolean https(final URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
            && uri.getUserInfo() == null && uri.getFragment() == null;
    }

    public static Data decode(final byte[] bytes) throws IOException {
        if (bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw new IOException("Menu image exceeds byte limits");
        }
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            final var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Unsupported menu image format");
            }
            final var reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase("png") && !reader.getFormatName().equalsIgnoreCase("jpeg")) {
                    throw new IOException("Unsupported menu image format");
                }
                reader.setInput(input, true, true);
                final int sourceWidth = reader.getWidth(0);
                final int sourceHeight = reader.getHeight(0);
                if (sourceWidth <= 0 || sourceHeight <= 0 || sourceWidth > MAX_SOURCE_SIZE || sourceHeight > MAX_SOURCE_SIZE) {
                    throw new IOException("Menu image exceeds pixel limits");
                }
                // Native shows larger server images, such as 2560 x 1440 map previews. Subsampling while
                // decoding keeps the stored texture within the per-image bound without a full-size buffer.
                final int step = Math.ceilDiv(Math.max(sourceWidth, sourceHeight), MAX_SIZE);
                final var parameters = reader.getDefaultReadParam();
                if (step > 1) {
                    parameters.setSourceSubsampling(step, step, 0, 0);
                }
                final BufferedImage pixels = reader.read(0, parameters);
                final int width = pixels.getWidth();
                final int height = pixels.getHeight();
                if (width > MAX_SIZE || height > MAX_SIZE || (long) width * height > MAX_PIXELS) {
                    throw new IOException("Menu image exceeds pixel limits");
                }
                final var output = new ByteArrayOutputStream();
                if (!ImageIO.write(pixels, "png", output) || output.size() > MAX_BYTES) {
                    throw new IOException("Decoded menu image exceeds byte limits");
                }
                return new Data(output.toByteArray(), width, height);
            } finally {
                reader.dispose();
            }
        }
    }

    private void store(final Path file, final byte[] bytes) {
        Path temporary = null;
        try {
            Files.createDirectories(this.directory);
            temporary = Files.createTempFile(this.directory, "image-", ".tmp");
            Files.write(temporary, bytes);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            try (var paths = Files.list(this.directory)) {
                final var entries = paths.filter(path -> path.getFileName().toString().matches("[0-9a-f]{64}\\.png"))
                    .sorted(Comparator.comparingLong(NativeUiImageCache::modified).reversed()).toList();
                long total = 0;
                for (int i = 0; i < entries.size(); i++) {
                    total += Files.size(entries.get(i));
                    if (i >= MAX_ENTRIES || total > MAX_CACHE_BYTES) {
                        Files.deleteIfExists(entries.get(i));
                    }
                }
            }
        } catch (final IOException _) {
            // Read-only or unavailable cache storage must not stop the current menu.
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (final IOException _) {
                }
            }
        }
    }

    private synchronized void pruneMemory() {
        long total = 0;
        for (final var future : this.pending.values()) {
            if (future.isDone() && !future.isCompletedExceptionally()) {
                final Data data = future.getNow(null);
                if (data != null) {
                    total += data.bytes.length;
                }
            }
        }
        final var values = this.pending.entrySet().iterator();
        while (values.hasNext() && (total > MAX_CACHE_BYTES || this.pending.size() >= MAX_ENTRIES)) {
            final var future = values.next().getValue();
            if (!future.isDone()) {
                continue;
            }
            final Data data = future.isCompletedExceptionally() ? null : future.getNow(null);
            if (data != null) {
                total -= data.bytes.length;
            }
            values.remove();
        }
    }

    private static long modified(final Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (final IOException _) {
            return 0;
        }
    }

    private static String hash(final String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (final NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public record Data(byte[] bytes, int width, int height) {
    }

    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;

        @Override
        public CompletionStage<byte[]> getBody() {
            return this.result;
        }

        @Override
        public void onSubscribe(final Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }

        @Override
        public void onNext(final List<ByteBuffer> buffers) {
            for (final var buffer : buffers) {
                if ((long) this.bytes.size() + buffer.remaining() > MAX_BYTES) {
                    this.subscription.cancel();
                    this.result.completeExceptionally(new IOException("Menu image exceeds byte limits"));
                    return;
                }
                final byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                this.bytes.writeBytes(chunk);
            }
            this.subscription.request(1);
        }

        @Override
        public void onError(final Throwable error) {
            this.result.completeExceptionally(error);
        }

        @Override
        public void onComplete() {
            this.result.complete(this.bytes.toByteArray());
        }
    }

}
