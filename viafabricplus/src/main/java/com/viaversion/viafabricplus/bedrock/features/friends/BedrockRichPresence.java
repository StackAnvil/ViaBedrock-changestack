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
package com.viaversion.viafabricplus.bedrock.features.friends;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.party.BedrockPartyTravel;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.jetbrains.annotations.Nullable;

/** Serialize Xbox title updates so a slow server override cannot arrive after a clear. */
public final class BedrockRichPresence {

    // A superseded worker made no request. Zero means the submission is complete.
    static final long SUPERSEDED = -1L;
    private static final long RETRY_MILLIS = 60_000;

    private final Function<Target, CompletableFuture<Long>> publish;
    private volatile Target desired;
    private Target submitted;
    private CompletableFuture<Long> pending;
    private long nextUpdate = Long.MIN_VALUE;

    public BedrockRichPresence() {
        this.publish = this::send;
    }

    BedrockRichPresence(final Function<Target, CompletableFuture<Long>> publish) {
        this.publish = publish;
    }

    public void tick(final Minecraft client) {
        final var implementation = ViaFabricPlusBedrock.impl();
        final boolean enabled = implementation.settings().shareServerPresence().isActive();
        if (!enabled && this.desired == null && this.pending == null) {
            return;
        }
        final var account = implementation.account().get();
        this.update(account, enabled, enabled && account != null ? current(client, account) : null,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
    }

    @Nullable
    private static String current(final Minecraft client, final BedrockAuthManager account) {
        final var listener = client.getConnection();
        if (client.level == null || client.gameMode == null || listener == null
                || !(listener.getConnection() instanceof IConnection connection)) {
            return null;
        }
        final var user = connection.viaFabricPlus$getUserConnection();
        if (user == null || !user.getChannel().isActive()) {
            return null;
        }
        final var session = user.get(GameSessionStorage.class);
        final var identity = user.get(AuthData.class);
        return activity(account, identity, session, client.gameMode.getPlayerMode(), BedrockPartyTravel.inRealm());
    }

    @Nullable
    static String activity(final BedrockAuthManager account, final @Nullable AuthData identity,
                                     final @Nullable GameSessionStorage session, final GameType mode, final boolean realm) {
        if (session == null || identity == null
                || !account.getSessionKeyPair().getPublic().equals(identity.getSessionKeyPair().getPublic())) {
            return null;
        }
        final String override = session.getRichPresenceId();
        if (override != null && !override.isEmpty()) {
            return override;
        }
        return (realm ? "Realm_" : "") + switch (mode) {
            case CREATIVE -> "Creative";
            case ADVENTURE -> "Adventure";
            default -> "Survival";
        };
    }

    void update(final @Nullable BedrockAuthManager account, final boolean enabled,
                final @Nullable String activity, final long now) {
        if (account == null || this.desired != null && this.desired.account != account) {
            this.desired = null;
            this.submitted = null;
        }
        if (account != null && enabled && activity != null) {
            this.desired = new Target(account, activity);
        } else if (this.desired != null) {
            this.desired = new Target(account, enabled ? "Menus" : null);
        }

        if (this.pending != null) {
            if (!this.pending.isDone()) {
                return;
            }
            final long retry = this.pending.join();
            this.pending = null;
            if (retry == SUPERSEDED) {
                this.submitted = null;
            } else if (retry > 0 && this.submitted != null && this.submitted.id != null) {
                this.nextUpdate = now + retry;
                this.submitted = null;
            } else if (this.submitted != null && this.submitted.id == null && this.submitted.equals(this.desired)) {
                this.desired = null;
                this.submitted = null;
            }
        }
        if (this.desired == null || this.desired.equals(this.submitted) || now < this.nextUpdate) {
            return;
        }
        this.submitted = this.desired;
        this.nextUpdate = now + 5000;
        this.pending = this.publish.apply(this.submitted).exceptionally(_ -> RETRY_MILLIS);
    }

    private CompletableFuture<Long> send(final Target target) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (!target.equals(this.desired)) {
                    return SUPERSEDED;
                }
                final String xuid = target.account.getXboxUserProfile().getUpToDate().getId();
                final String authorization = target.account.getXboxLiveXstsToken().getUpToDate().getAuthorizationHeader();
                if (!target.equals(this.desired)) {
                    return SUPERSEDED;
                }
                final var response = BedrockFriendsService.HTTP.send(request(xuid, authorization, target.id), HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() == 200 || response.statusCode() == 201) {
                    return 0L;
                }
                if (response.statusCode() == 429 || response.statusCode() >= 500) {
                    final long seconds = response.headers().firstValueAsLong("Retry-After").orElse(60);
                    return TimeUnit.SECONDS.toMillis(Math.clamp(seconds, 60, 86400));
                }
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
            } catch (final Exception _) {
                return RETRY_MILLIS;
            }
            return 0L;
        });
    }

    static HttpRequest request(final String xuid, final String authorization, final @Nullable String id) {
        if (!xuid.matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Invalid Xbox account ID");
        }
        final var body = new JsonObject();
        body.addProperty("state", id == null ? "inactive" : "active");
        if (id != null) {
            final var rich = new JsonObject();
            rich.addProperty("id", id);
            rich.addProperty("scid", BedrockFriendsService.SCID);
            final var activity = new JsonObject();
            activity.add("richPresence", rich);
            body.add("activity", activity);
        }
        return HttpRequest.newBuilder(URI.create("https://userpresence.xboxlive.com/users/xuid(" + xuid + ")/devices/current/titles/current"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", authorization)
                .header("x-xbl-contract-version", "3")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
    }

    record Target(BedrockAuthManager account, @Nullable String id) {
    }

}
