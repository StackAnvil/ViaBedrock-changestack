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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

/** Keeps one status ping in flight per catalog server and ignores replies for a replaced catalog. */
final class BedrockServerPings {

    private final Function<Server, CompletableFuture<Status>> ping;
    private final Executor gameThread;
    private final Map<String, Status> statuses = new HashMap<>();
    private final Set<String> pending = new HashSet<>();
    private int catalog;

    BedrockServerPings(final Function<Server, CompletableFuture<Status>> ping, final Executor gameThread) {
        this.ping = ping;
        this.gameThread = gameThread;
    }

    /** Pings each server that has an address and no ping in flight. */
    void ping(final List<Server> servers) {
        final int current = this.catalog;
        for (final Server server : servers) {
            if (!server.hasAddress() || !this.pending.add(server.id())) {
                continue;
            }
            this.ping.apply(server).whenComplete((status, _) -> this.gameThread.execute(() -> {
                if (current != this.catalog) {
                    return;
                }
                this.pending.remove(server.id());
                if (status == null) {
                    this.statuses.remove(server.id());
                } else {
                    this.statuses.put(server.id(), status);
                }
            }));
        }
    }

    /**
     * Releases the pings in flight when a catalog load starts. Their replies are ignored, so a failed load would
     * otherwise keep the old catalog's servers marked as pending and never ping them again.
     */
    void restart() {
        this.catalog++;
        this.pending.clear();
    }

    /** Forgets every status, for a newly loaded catalog or a signed-out account. */
    void clear() {
        this.restart();
        this.statuses.clear();
    }

    @Nullable
    Status status(final String id) {
        return this.statuses.get(id);
    }

}
