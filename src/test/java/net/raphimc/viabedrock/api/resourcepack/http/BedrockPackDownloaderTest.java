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
package net.raphimc.viabedrock.api.resourcepack.http;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class BedrockPackDownloaderTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "identity", "GZip", "deflate"})
    void chargesDecodedBytesFromOneGetEvenWithoutContentLength(final String encoding) throws Exception {
        final byte[] archive = new byte[50000];
        archive[0] = 'P';
        archive[1] = 'K';
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        try (var output = switch (encoding) {
                case "GZip" -> new GZIPOutputStream(body);
                case "deflate" -> new DeflaterOutputStream(body);
                default -> body;
            }) {
            output.write(archive);
        }
        final AtomicInteger requests = new AtomicInteger();
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/pack.zip", exchange -> {
            requests.incrementAndGet();
            try (exchange) {
                final String accepted = exchange.getRequestHeaders().getFirst("Accept-Encoding");
                if (!exchange.getRequestMethod().equals("GET") || accepted == null || !accepted.contains("gzip") || !accepted.contains("deflate")) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                if (!encoding.isEmpty()) {
                    exchange.getResponseHeaders().set("Content-Encoding", encoding);
                }
                exchange.sendResponseHeaders(200, encoding.equals("GZip") ? body.size() : 0);
                body.writeTo(exchange.getResponseBody());
            }
        });
        server.start();
        try {
            final var downloader = new BedrockPackDownloader(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/pack.zip").toURL());
            final AtomicInteger charged = new AtomicInteger();
            assertArrayEquals(archive, downloader.download(charged::addAndGet));
            assertEquals(archive.length, charged.get());
            assertEquals(1, requests.get());
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"br", "gzip", "deflate"})
    void rejectsUnsupportedOrMalformedResponsesBeforeParsingThePack(final String encoding) throws Exception {
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/pack.zip", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Encoding", encoding);
                exchange.sendResponseHeaders(200, 3);
                exchange.getResponseBody().write(new byte[]{1, 2, 3});
            }
        });
        server.start();
        try {
            final var downloader = new BedrockPackDownloader(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/pack.zip").toURL());
            assertThrows(IOException.class, () -> downloader.download(bytes -> fail("Invalid body was retained")));
        } finally {
            server.stop(0);
        }
    }

}
