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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.pistonmaster.stackanvil.realms.BedrockRealmData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

final class RealmMembers {

    enum MemberFilter {
        ALL,
        ONLINE,
        IN_REALM,
        OFFLINE,
        ADMIN,
        PLAYER,
        OPERATOR,
        MEMBER,
        VISITOR,
        PENDING,
        BLOCKED
    }

    enum MemberSort {
        RECENT,
        ALPHABETICAL,
        REVERSE_ALPHABETICAL,
        OLDEST,
        PERMISSION
    }

    private final Map<String, Boolean> online;
    private final @Nullable JsonObject activity;
    private final Function<String, String> name;

    RealmMembers(final Map<String, Boolean> online, final @Nullable JsonObject activity, final Function<String, String> name) {
        this.online = online;
        this.activity = activity;
        this.name = name;
    }

    private static List<JsonObject> players(final JsonObject response, final boolean blocked) {
        final List<JsonObject> players = new ArrayList<>();
        for (final JsonElement value : BedrockRealmData.array(response, blocked ? "result" : "players")) {
            if (!blocked) {
                players.add(value.getAsJsonObject());
                continue;
            }
            final JsonObject player = value.isJsonObject() ? value.getAsJsonObject().deepCopy() : new JsonObject();
            if (value.isJsonPrimitive()) {
                player.addProperty("uuid", value.getAsString());
            }
            player.addProperty("blocked", true);
            players.add(player);
        }
        return players;
    }

    static @Nullable JsonObject find(final @Nullable JsonObject world, final @Nullable JsonObject blocked, final String id) {
        if (blocked != null) {
            for (final JsonObject member : players(blocked, true)) {
                if (id.equals(BedrockRealmData.text(member, "uuid"))) {
                    return member;
                }
            }
        }
        if (world != null) {
            for (final JsonObject member : players(world, false)) {
                if (id.equals(BedrockRealmData.text(member, "uuid"))) {
                    return member;
                }
            }
        }
        return null;
    }

    List<JsonObject> matching(final JsonObject response, final MemberFilter filter, final MemberSort sort, final String query) {
        final List<JsonObject> players = players(response, filter == MemberFilter.BLOCKED);
        final String search = query.toLowerCase(Locale.ROOT);
        players.removeIf(player -> !this.matches(player, filter)
                || !this.name.apply(BedrockRealmData.text(player, "uuid")).toLowerCase(Locale.ROOT).contains(search));
        final Comparator<JsonObject> alphabetical = Comparator.comparing(
                player -> this.name.apply(BedrockRealmData.text(player, "uuid")), String.CASE_INSENSITIVE_ORDER);
        players.sort(switch (sort) {
            case ALPHABETICAL -> alphabetical;
            case REVERSE_ALPHABETICAL -> alphabetical.reversed();
            case PERMISSION -> Comparator.comparing((JsonObject player) -> BedrockRealmData.text(player, "permission"))
                    .thenComparing(alphabetical);
            case RECENT -> Comparator.comparingLong(this::lastSeen).reversed().thenComparing(alphabetical);
            case OLDEST -> Comparator.comparingLong(this::lastSeen).thenComparing(alphabetical.reversed());
        });
        return players;
    }

    private boolean matches(final JsonObject player, final MemberFilter filter) {
        final String id = BedrockRealmData.text(player, "uuid");
        return switch (filter) {
            case ALL -> true;
            case ONLINE -> this.online.getOrDefault(id, BedrockRealmData.bool(player, "online"));
            case IN_REALM -> BedrockRealmData.bool(player, "online");
            case OFFLINE -> !this.online.getOrDefault(id, BedrockRealmData.bool(player, "online"));
            case BLOCKED -> BedrockRealmData.bool(player, "blocked");
            case ADMIN -> "Admin".equalsIgnoreCase(BedrockRealmData.text(player, "role"));
            case PLAYER -> "Player".equalsIgnoreCase(BedrockRealmData.text(player, "role"));
            case PENDING -> !BedrockRealmData.bool(player, "accepted");
            case OPERATOR, MEMBER, VISITOR -> filter.name().equalsIgnoreCase(BedrockRealmData.text(player, "permission"));
        };
    }

    private long lastSeen(final JsonObject player) {
        if (BedrockRealmData.bool(player, "online")) {
            return Long.MAX_VALUE;
        }
        if (this.activity == null) {
            return 0;
        }
        final JsonObject sessions = BedrockRealmData.object(BedrockRealmData.object(this.activity, "result"), "activity");
        long time = 0;
        for (final JsonElement session : BedrockRealmData.array(sessions, BedrockRealmData.text(player, "uuid"))) {
            if (session.isJsonObject()) {
                time = Math.max(time, BedrockRealmData.number(session.getAsJsonObject(), "e"));
            }
        }
        return time;
    }

}
