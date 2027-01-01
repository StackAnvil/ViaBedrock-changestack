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

import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiImageCacheTest {

    @TempDir
    Path cache;

    @Test
    void downloadDeduplicatesWithoutBlockingAndLoadsDiskCacheOffline() throws Exception {
        final byte[] png = png(12, 7);
        final AtomicInteger requests = new AtomicInteger();
        final CountDownLatch received = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/image", exchange -> {
            requests.incrementAndGet();
            received.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, png.length);
            try (var output = exchange.getResponseBody()) {
                output.write(png);
            }
        });
        server.start();
        try (var executor = Executors.newFixedThreadPool(2)) {
            final String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/image";
            final var images = this.fixture(executor);
            final var first = images.load(url);
            assertSame(first, images.load(url));
            assertTrue(received.await(5, TimeUnit.SECONDS));
            assertFalse(first.isDone());
            release.countDown();
            final var data = first.get(5, TimeUnit.SECONDS);
            assertEquals(12, data.width());
            assertEquals(7, data.height());
            assertEquals(1, requests.get());
            server.stop(0);
            final var cached = this.fixture(executor).load(url).get(5, TimeUnit.SECONDS);
            assertArrayEquals(data.bytes(), cached.bytes());
            assertEquals(1, requests.get());
            // A different target version cannot silently reuse the old version's entry.
            final var other = new NativeUiImageCache(this.cache, "other", http(), executor, uri -> uri.getHost().equals("127.0.0.1"));
            assertThrows(Exception.class, () -> other.load(url).get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    @Test
    void enforcesDownloadBoundsRedirectPolicyAndRecoversCorruptCache() throws Exception {
        final byte[] png = png(3, 2);
        final AtomicInteger requests = new AtomicInteger();
        final AtomicInteger retries = new AtomicInteger();
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/good", exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(200, png.length);
            try (var output = exchange.getResponseBody()) {
                output.write(png);
            }
        });
        server.createContext("/retry", exchange -> {
            if (retries.incrementAndGet() == 1) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
            } else {
                exchange.sendResponseHeaders(200, png.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(png);
                }
            }
        });
        server.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "/good");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/badredirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "file:///unavailable");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/large", exchange -> {
            exchange.sendResponseHeaders(200, NativeUiImageCache.MAX_BYTES + 1L);
            try (var output = exchange.getResponseBody()) {
                output.write(new byte[NativeUiImageCache.MAX_BYTES + 1]);
            } catch (final IOException _) {
                /* The bounded subscriber cancels the oversized stream. */
            }
        });
        server.start();
        try (var executor = Executors.newFixedThreadPool(2)) {
            final String url = "http://127.0.0.1:" + server.getAddress().getPort();
            assertEquals(3, this.fixture(executor).load(url + "/redirect").get(5, TimeUnit.SECONDS).width());
            assertThrows(Exception.class, () -> this.fixture(executor).load(url + "/badredirect").get(5, TimeUnit.SECONDS));
            assertThrows(Exception.class, () -> this.fixture(executor).load(url + "/large").get(5, TimeUnit.SECONDS));
            this.fixture(executor).load(url + "/good").get(5, TimeUnit.SECONDS);
            try (var files = Files.list(this.cache.resolve("test"))) {
                for (final Path file : files.toList()) {
                    Files.write(file, new byte[] {0});
                }
            }
            assertEquals(2, this.fixture(executor).load(url + "/good").get(5, TimeUnit.SECONDS).height());
            assertEquals(3, requests.get());
            final var retrying = this.fixture(executor);
            assertThrows(Exception.class, () -> retrying.load(url + "/retry").get(5, TimeUnit.SECONDS));
            assertEquals(3, retrying.load(url + "/retry").get(5, TimeUnit.SECONDS).width());
            assertEquals(2, retries.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsUnsafeProductionUrlsAndOversizedDecodedImages() throws Exception {
        assertTrue(NativeUiImageCache.https(URI.create("https://example.invalid/picture?q=1")));
        for (final String url : new String[] {"http://example.invalid/picture", "file:///picture", "https://user:pass@example.invalid/picture", "https://example.invalid/picture#fragment", "https:/picture"}) {
            assertFalse(NativeUiImageCache.https(URI.create(url)));
        }
        final var busy = new NativeUiImageCache(this.cache, "test", http(),
            _ -> {
                throw new RejectedExecutionException();
            });
        assertTrue(busy.load("https://example.invalid/image").isCompletedExceptionally());
        assertThrows(IOException.class, () -> NativeUiImageCache.decode(new byte[] {0}));
        assertThrows(IOException.class, () -> NativeUiImageCache.decode(png(16385, 1)));
        try (var executor = Executors.newSingleThreadExecutor()) {
            final var production = new NativeUiImageCache(this.cache, "test", http(), executor);
            assertTrue(production.load("http://127.0.0.1/image").isCompletedExceptionally());
        }
    }

    @Test
    void aMapPreviewLargerThanTheTextureBoundIsScaledDown() throws Exception {
        // Mystrick sends 2560 x 1440 Bedwars map previews, which native Bedrock 1.26.60.5 shows in Map Voting.
        final var preview = NativeUiImageCache.decode(png(2560, 1440));
        assertEquals(1280, preview.width());
        assertEquals(720, preview.height());
        assertEquals(1280, ImageIO.read(new ByteArrayInputStream(preview.bytes())).getWidth());
    }

    private NativeUiImageCache fixture(final Executor executor) {
        return new NativeUiImageCache(this.cache, "test", http(), executor,
            uri -> "http".equals(uri.getScheme()) && "127.0.0.1".equals(uri.getHost()) && uri.getUserInfo() == null);
    }

    private static HttpClient http() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private static byte[] png(final int width, final int height) throws Exception {
        final var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", bytes);
        return bytes.toByteArray();
    }

}
