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
package net.raphimc.viabedrock.api.resourcepack.http;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BedrockPackDownloaderTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "identity", "aws-chunked"})
    void acceptsPlainZipBytesFromOneGetEvenWithCubeCraftEncoding(final String encoding) throws Exception {
        final byte[] archive = new byte[50000];
        archive[0] = 'P';
        archive[1] = 'K';
        final AtomicInteger requests = new AtomicInteger();
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/pack.zip", exchange -> {
            requests.incrementAndGet();
            try (exchange) {
                final String accepted = exchange.getRequestHeaders().getFirst("Accept-Encoding");
                if (!exchange.getRequestMethod().equals("GET") || !"identity".equals(accepted)) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                if (!encoding.isEmpty()) {
                    exchange.getResponseHeaders().set("Content-Encoding", encoding);
                }
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(archive);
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

}
