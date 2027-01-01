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

import java.net.InetSocketAddress;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.raphimc.viabedrock.netty.nethernet.BedrockHttpSignaling;

/** Checks for the HTTP NetherNet capability endpoint that native clients query before they join a server. */
public final class NetherNetHttpProbe {

    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private NetherNetHttpProbe() {
    }

    /**
     * Blocks until the server accepts or rejects the capability request, for at most a few seconds.
     * The request tries HTTPS before plaintext like a join, because public servers answer only over TLS.
     */
    public static boolean accepts(final String host, final int port) {
        final CompletableFuture<HttpResponse<String>> request =
            BedrockHttpSignaling.requestJoinInfo(InetSocketAddress.createUnresolved(host, port));
        try {
            return request.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS).statusCode() / 100 == 2;
        } catch (final ExecutionException | TimeoutException _) {
            request.cancel(true);
            return false;
        } catch (final InterruptedException _) {
            request.cancel(true);
            Thread.currentThread().interrupt();
            return false;
        }
    }

}
