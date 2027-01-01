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
package com.viaversion.viafabricplus.bedrock.servers;

import net.pistonmaster.stackanvil.servers.ServerCatalog;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.extra.realms.model.RealmsJoinInformation;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.jetbrains.annotations.Nullable;

/** The catalog behind Bedrock's Featured and Creator experiences on the Servers tab. */
public final class BedrockServerCatalog {

    private static final URI DISCOVERY = URI.create("https://client.discovery.minecraft-services.net/api/v1.0/discovery/MinecraftPE/builds/"
        + ProtocolConstants.BEDROCK_VERSION_NAME);
    private static final String SEARCH_PATH = "/api/v2.0/discovery/blob/client";
    private static final String SCID = "4fc10100-5f7a-4470-899b-280835760c07";
    private static final String FILTER = "(contentType eq '3PP_V2.0') and platforms/any(tp: tp eq 'xboxone.store' and tp eq 'title.bedrockvanilla')";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    @Nullable
    private static volatile URI serviceUri;

    private BedrockServerCatalog() {
    }

    public static CompletableFuture<List<Server>> load(final BedrockAuthManager account) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final JsonObject query = new JsonObject();
                query.addProperty("count", true);
                query.addProperty("filter", FILTER);
                query.addProperty("orderBy", "startDate desc");
                query.addProperty("scid", SCID);
                query.addProperty("select", "images");
                query.addProperty("top", 75);
                final HttpRequest listing = authorized(service().resolve(SEARCH_PATH), account)
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("Accept-Language", Locale.getDefault().toLanguageTag())
                    .POST(HttpRequest.BodyPublishers.ofString(query.toString())).build();
                return parse(request(listing));
            } catch (final Exception exception) {
                throw new IllegalStateException("Could not load Bedrock servers", exception);
            }
        });
    }

    public static CompletableFuture<Map<String, Integer>> playerCounts(final BedrockAuthManager account) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final JsonObject response = request(authorized(service().resolve("/api/v2.0/dataquery/playercounts"), account)
                    .timeout(Duration.ofSeconds(15)).GET().build());
                return parsePlayerCounts(response);
            } catch (final Exception exception) {
                throw new IllegalStateException("Could not load Bedrock player counts", exception);
            }
        });
    }

    static Map<String, Integer> parsePlayerCounts(final JsonObject response) throws IOException {
        return ServerCatalog.parsePlayerCounts(response);
    }

    public static CompletableFuture<JoinAddress> join(final BedrockAuthManager account, final Server server) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final JsonObject body = new JsonObject();
                body.addProperty("experienceId", server.experienceId());
                final JsonObject response = request(authorized(service().resolve("/api/v2.0/join/experience"), account)
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build());
                return parseJoin(response);
            } catch (final Exception exception) {
                throw new IllegalStateException("Could not join Bedrock experience", exception);
            }
        });
    }

    static JoinAddress parseJoin(final JsonObject response) throws IOException {
        final var address = ServerCatalog.parseJoin(response, RealmsJoinInformation.PROTOCOL_NETHERNET_JSONRPC,
                RealmsJoinInformation.PROTOCOL_NETHERNET, RealmsJoinInformation.PROTOCOL_DEFAULT);
        return new JoinAddress(address.address(), address.networkProtocol());
    }

    private static URI service() throws IOException, InterruptedException {
        URI uri = serviceUri;
        if (uri == null) {
            final JsonObject discovery = request(HttpRequest.newBuilder(DISCOVERY).timeout(Duration.ofSeconds(15)).GET().build());
            final JsonObject gatherings = object(object(object(discovery, "result"), "serviceEnvironments"), "gatherings");
            uri = URI.create(string(object(gatherings, "prod"), "serviceUri"));
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null
                || !uri.getHost().endsWith(".minecraft-services.net")) {
                throw new IOException("Discovery returned an unexpected Bedrock gatherings service");
            }
            serviceUri = uri;
        }
        return uri;
    }

    private static HttpRequest.Builder authorized(final URI uri, final BedrockAuthManager account) throws Exception {
        return HttpRequest.newBuilder(uri)
            .header("Authorization", account.getMinecraftSession().getUpToDate().getAuthorizationHeader())
            .header("Client-Version", ProtocolConstants.BEDROCK_VERSION_NAME)
            .header("User-Agent", "libhttpclient/1.0.0.0");
    }

    private static JsonObject request(final HttpRequest request) throws IOException, InterruptedException {
        final HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Bedrock catalog returned HTTP " + response.statusCode());
        }
        final JsonElement json = JsonParser.parseString(response.body());
        if (!json.isJsonObject()) {
            throw new IOException("Bedrock catalog returned invalid JSON");
        }
        return json.getAsJsonObject();
    }

    static List<Server> parse(final JsonObject response) throws IOException {
        return ServerCatalog.parse(response, ProtocolConstants.BEDROCK_DEFAULT_PORT).stream().map(server -> {
            final var promo = server.promotion();
            return new Server(server.id(), server.experienceId(), server.name(), server.description(), server.creator(),
                    server.host(), server.port(), server.newsTitle(), server.news(), server.icon(), server.banner(),
                    server.activities().stream().map(a -> new Activity(a.title(), a.subtitle(), a.description(), a.image())).toList(),
                    promo == null ? null : new Promotion(promo.badge(), promo.caption(), promo.buttonText(), promo.rank()));
        }).toList();
    }

    @Nullable
    private static JsonObject object(final @Nullable JsonObject source, final String key) {
        final JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    private static String string(final @Nullable JsonObject source, final String key) {
        final JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    public static List<Server> promotions(final List<Server> servers) {
        return servers.stream().filter(server -> server.promotion() != null)
            .sorted(Comparator.comparingInt(server -> server.promotion().rank())).toList();
    }

    public record Promotion(String badge, String caption, String buttonText, int rank) {
    }

    public record Server(String id, String experienceId, String name, String description, String creator, String host, int port,
                         String newsTitle, String news, String icon, String banner,
                         List<Activity> activities, @Nullable Promotion promotion) {

        public boolean hasAddress() {
            return !this.host.isBlank() && this.port > 0 && this.port <= 65535;
        }

        public String address() {
            return this.host + ':' + this.port;
        }
    }

    public record Activity(String title, String subtitle, String description, String image) {
    }

    public record JoinAddress(String address, String networkProtocol) {
    }

}
