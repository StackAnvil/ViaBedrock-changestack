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
package com.viaversion.viafabricplus.bedrock.protocoltranslator.network;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NetherNetServerStatusTest {

    @Test
    void readsTheStatusThatTheCapabilityEndpointReports() throws Exception {
        final HttpServer server = statusServer(200, """
                {"name":"Nythera Playground","version":"1.26.65","protocol":975,"players":3,"maxPlayers":20}""");
        try {
            assertEquals(new NetherNetServerStatus("Nythera Playground", "1.26.65", 975, 3, 20),
                NetherNetServerStatus.query("127.0.0.1", server.getAddress().getPort()));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void failsForTheServerThatRejectsTheRequestOrAnswersWithoutTheStatus() throws IOException {
        for (final HttpServer server : new HttpServer[]{statusServer(404, "{}"), statusServer(200, "<html></html>")}) {
            try {
                assertThrows(IOException.class, () -> NetherNetServerStatus.query("127.0.0.1", server.getAddress().getPort()));
            } finally {
                server.stop(0);
            }
        }
    }

    @Test
    void failsForAnAddressWithoutTheServer() throws IOException {
        final int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        assertThrows(IOException.class, () -> NetherNetServerStatus.query("127.0.0.1", port));
    }

    private static HttpServer statusServer(final int status, final String body) throws IOException {
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(exchange.getRequestURI().getPath().equals("/v1/join") ? status : 404, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return server;
    }

}
