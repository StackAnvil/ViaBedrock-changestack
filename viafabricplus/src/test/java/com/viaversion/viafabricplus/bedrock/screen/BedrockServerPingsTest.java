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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viafabricplus.bedrock.servers.BedrockServerCatalog.Server;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerStatus.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockServerPingsTest {

    @Test
    void failedPingsRetireOnlyTheCurrentCatalogsMeasurements() {
        final List<CompletableFuture<Status>> started = new ArrayList<>();
        final var pings = new BedrockServerPings(_ -> {
            final var reply = new CompletableFuture<Status>();
            started.add(reply);
            return reply;
        }, Runnable::run);
        final var catalog = List.of(new Server("server", "world", "Test", "", "", "example.test", 19132,
            "", "", "", "", List.of(), null));
        final var current = new Status(2, 10, 25, "current", "1.26.70");
        pings.ping(catalog);
        pings.clear();
        pings.ping(catalog);
        started.get(1).complete(current);
        started.getFirst().complete(null);
        assertEquals(current, pings.status("server"));

        pings.ping(catalog);
        assertEquals(current, pings.status("server"));
        started.get(2).complete(null);
        assertNull(pings.status("server"));

        pings.ping(catalog);
        started.get(3).complete(current);
        assertEquals(current, pings.status("server"));
        pings.ping(catalog);
        started.get(4).completeExceptionally(new IllegalStateException());
        assertNull(pings.status("server"));
    }

    @Test
    void serversPingedDuringTheFailedCatalogRefreshArePingedAgain() {
        final List<CompletableFuture<Status>> started = new ArrayList<>();
        final var pings = new BedrockServerPings(_ -> {
            final var reply = new CompletableFuture<Status>();
            started.add(reply);
            return reply;
        }, Runnable::run);
        final var catalog = List.of(new Server("hive", "hive", "The Hive", "", "", "geo.hivebedrock.network", 19132,
            "", "", "", "", List.of(), null));

        pings.ping(catalog);
        pings.ping(catalog);
        assertEquals(1, started.size(), "one ping in flight per server");

        // A refresh starts while the ping is in flight, then fails and keeps the old catalog.
        pings.restart();
        started.getFirst().complete(new Status(1, 10, 20, "stale", "1.26.60"));
        assertNull(pings.status("hive"));

        pings.ping(catalog);
        assertEquals(2, started.size());
        final var status = new Status(2, 10, 25, "current", "1.26.60");
        started.get(1).complete(status);
        assertEquals(status, pings.status("hive"));
    }

}
