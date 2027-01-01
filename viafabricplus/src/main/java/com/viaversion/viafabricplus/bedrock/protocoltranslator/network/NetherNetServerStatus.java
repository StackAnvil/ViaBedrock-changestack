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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.raphimc.viabedrock.netty.nethernet.BedrockHttpSignaling;

/** The server status that an HTTP NetherNet server reports from its capability endpoint. */
public record NetherNetServerStatus(String name, String version, int protocol, int players, int maxPlayers) {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    /**
     * Blocks for at most a few seconds. Throws when the server does not answer with a valid status.
     * The request tries HTTPS before plaintext like a join, because public servers answer only over TLS.
     */
    public static NetherNetServerStatus query(final String host, final int port) throws IOException, InterruptedException {
        final CompletableFuture<HttpResponse<String>> request =
            BedrockHttpSignaling.requestJoinInfo(InetSocketAddress.createUnresolved(host, port));
        final HttpResponse<String> response;
        try {
            response = request.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final ExecutionException exception) {
            throw new IOException("NetherNet status request failed", exception.getCause());
        } catch (final TimeoutException exception) {
            request.cancel(true);
            throw new IOException("NetherNet status request timed out", exception);
        } catch (final InterruptedException exception) {
            request.cancel(true);
            throw exception;
        }
        if (response.statusCode() / 100 != 2) {
            throw new IOException("NetherNet status request failed with HTTP " + response.statusCode());
        }
        try {
            final JsonObject info = JsonParser.parseString(response.body()).getAsJsonObject();
            return new NetherNetServerStatus(info.get("name").getAsString(), info.get("version").getAsString(),
                info.get("protocol").getAsInt(), info.get("players").getAsInt(), info.get("maxPlayers").getAsInt());
        } catch (final RuntimeException exception) {
            throw new IOException("Invalid NetherNet status response", exception);
        }
    }

}
