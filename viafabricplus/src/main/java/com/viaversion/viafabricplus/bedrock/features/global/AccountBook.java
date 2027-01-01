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
package com.viaversion.viafabricplus.bedrock.features.global;

import com.google.common.net.HostAndPort;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

/** Keeps server preferences stable across gamertag changes and renewed sign-ins. */
final class AccountBook<T> {

    private final Map<String, T> accounts = new LinkedHashMap<>();
    private final Map<String, String> servers = new LinkedHashMap<>();
    private final Function<T, String> xuid;
    private String active;

    AccountBook(final Function<T, String> xuid) {
        this.xuid = xuid;
    }

    synchronized void read(final JsonObject root, final Function<JsonObject, T> decode) {
        if (!root.has("accounts")) {
            this.add(decode.apply(root));
            return;
        }
        for (final var entry : root.getAsJsonArray("accounts")) {
            this.add(decode.apply(entry.getAsJsonObject()));
        }
        this.active = root.has("active") ? root.get("active").getAsString() : null;
        root.getAsJsonObject("servers").entrySet().forEach(entry -> {
            final String id = entry.getValue().getAsString();
            if (this.accounts.containsKey(id)) {
                this.servers.put(entry.getKey(), id);
            }
        });
    }

    synchronized JsonObject write(final Function<T, JsonObject> encode) {
        final JsonObject root = new JsonObject();
        final JsonArray entries = new JsonArray();
        this.accounts.values().forEach(account -> entries.add(encode.apply(account)));
        root.add("accounts", entries);
        if (this.active != null) {
            root.addProperty("active", this.active);
        }
        final JsonObject bindings = new JsonObject();
        this.servers.forEach(bindings::addProperty);
        root.add("servers", bindings);
        return root;
    }

    synchronized List<T> all() {
        return List.copyOf(this.accounts.values());
    }

    @Nullable
    synchronized T get() {
        return this.accounts.get(this.active);
    }

    synchronized void add(final T account) {
        final String id = this.xuid.apply(account);
        if (id == null || !id.matches("[0-9]+")) {
            throw new IllegalArgumentException("Missing Xbox user ID");
        }
        this.accounts.put(id, account);
        this.active = id;
    }

    synchronized void remove(final T account) {
        final String id = this.xuid.apply(account);
        if (!this.accounts.remove(id, account)) {
            return;
        }
        this.servers.values().removeIf(id::equals);
        if (id.equals(this.active)) {
            this.active = null;
        }
    }

    synchronized void select(final T account) {
        final String id = this.xuid.apply(account);
        if (this.accounts.get(id) == account) {
            this.active = id;
        }
    }

    @Nullable
    synchronized T forServer(final String server) {
        return this.accounts.get(this.servers.get(server));
    }

    synchronized void bind(final String server, final @Nullable T account) {
        if (account == null) {
            this.servers.remove(server);
        } else if (this.accounts.containsValue(account)) {
            this.servers.put(server, this.xuid.apply(account));
        }
    }

    synchronized List<String> servers() {
        return List.copyOf(this.servers.keySet());
    }

    @Nullable
    static String serverKey(final String input, final int defaultPort) {
        try {
            final var address = HostAndPort.fromString(input.strip().toLowerCase(Locale.ROOT)).withDefaultPort(defaultPort);
            if (address.getHost().isBlank() || address.getPort() == 0 || address.getHost().matches(".*[/?#@\\s].*")) {
                return null;
            }
            return address.toString();
        } catch (final IllegalArgumentException _) {
            return null;
        }
    }

}
