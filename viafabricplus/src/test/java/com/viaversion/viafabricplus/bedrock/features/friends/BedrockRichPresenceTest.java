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

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.GameType;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockRichPresenceTest {

    @Test
    void skippedWithdrawalIsRetriedWhenSharingIsDisabledAgain() {
        final var account = mock(BedrockAuthManager.class);
        final var sent = new ArrayList<String>();
        final var withdrawal = new CompletableFuture<Long>();
        final var presence = new BedrockRichPresence(target -> {
            sent.add(target.id());
            return sent.size() == 2 ? withdrawal : CompletableFuture.completedFuture(0L);
        });
        presence.update(account, true, "Map", 0);
        presence.update(account, false, null, 5000);
        presence.update(account, true, "Menu", 5100);
        // The worker skipped the stale withdrawal before sending anything.
        withdrawal.complete(BedrockRichPresence.SUPERSEDED);
        presence.update(account, false, null, 5200);
        assertEquals(Arrays.asList("Map", null), sent);
        presence.update(account, false, null, 10000);
        presence.update(account, false, null, 15000);
        assertEquals(Arrays.asList("Map", null, null), sent);
    }

    @Test
    void serverOverrideReturnsToRealmModeThenMenusAndStopsOnOptOut() {
        final var account = mock(BedrockAuthManager.class);
        final var sent = new ArrayList<String>();
        final var presence = new BedrockRichPresence(target -> {
            sent.add(target.id());
            return CompletableFuture.completedFuture(0L);
        });
        final var identity = mock(AuthData.class);
        final var session = mock(GameSessionStorage.class);
        final var owner = new KeyPair(mock(PublicKey.class), null);
        when(account.getSessionKeyPair()).thenReturn(owner);
        when(identity.getSessionKeyPair()).thenReturn(new KeyPair(mock(PublicKey.class), null));
        when(session.getRichPresenceId()).thenReturn("Map", (String) null);
        assertNull(BedrockRichPresence.activity(account, identity, session, GameType.CREATIVE, true));
        when(identity.getSessionKeyPair()).thenReturn(owner);
        final String override = BedrockRichPresence.activity(account, identity, session, GameType.CREATIVE, true);
        presence.update(account, false, override, 0);
        presence.update(account, true, null, 1);
        assertTrue(sent.isEmpty());
        presence.update(account, true, override, 2);
        presence.update(account, true, override, 5000);
        presence.update(account, true, BedrockRichPresence.activity(account, identity, session, GameType.CREATIVE, true), 10000);
        presence.update(account, true, null, 15000);
        presence.update(account, true, null, 20000);
        presence.update(account, false, null, 25000);
        presence.update(account, false, null, 30000);
        assertEquals(Arrays.asList("Map", "Realm_Creative", "Menus", null), sent);
    }

    @Test
    void pendingRequestsCoalesceAndRespectServiceBackoff() {
        final var account = mock(BedrockAuthManager.class);
        final var sent = new ArrayList<String>();
        final var pending = new CompletableFuture<Long>();
        final var presence = new BedrockRichPresence(target -> {
            sent.add(target.id());
            return pending;
        });
        presence.update(account, true, "Map", 0);
        presence.update(account, true, "Old", 5000);
        pending.complete(60000L);
        presence.update(account, true, "New", 6000);
        presence.update(account, true, "New", 65999);
        assertEquals(List.of("Map"), sent);
        presence.update(account, true, "New", 66000);
        assertEquals(List.of("Map", "New"), sent);
    }

    @Test
    void failedWithdrawalDoesNotKeepUsingCredentialsAfterOptOut() {
        final var account = mock(BedrockAuthManager.class);
        final var sent = new ArrayList<String>();
        final var presence = new BedrockRichPresence(target -> {
            sent.add(target.id());
            return CompletableFuture.completedFuture(target.id() == null ? 60000L : 0L);
        });
        presence.update(account, true, "Map", 0);
        presence.update(account, false, null, 5000);
        presence.update(account, false, null, 6000);
        presence.update(account, false, null, 70000);
        assertEquals(Arrays.asList("Map", null), sent);
    }

    @Test
    void accountChangeCannotPublishThePreviousSessionToAnotherProfile() {
        final var sent = new ArrayList<String>();
        final var presence = new BedrockRichPresence(target -> {
            sent.add(target.id());
            return CompletableFuture.completedFuture(0L);
        });
        presence.update(mock(BedrockAuthManager.class), true, "Map", 0);
        presence.update(mock(BedrockAuthManager.class), true, null, 5000);
        assertEquals(List.of("Map"), sent);
    }

    @Test
    void xboxRequestUsesFixedDestinationAndEscapesTheServerId() throws Exception {
        final var request = BedrockRichPresence.request("12345", "fixture", "Map\"/1");
        assertEquals(URI.create("https://userpresence.xboxlive.com/users/xuid(12345)/devices/current/titles/current"), request.uri());
        assertThrows(IllegalArgumentException.class, () -> BedrockRichPresence.request("0)/other", "fixture", "Map"));
        final var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final var received = new CompletableFuture<String>();
        server.createContext(request.uri().getPath(), exchange -> {
            try (exchange) {
                if ("POST".equals(exchange.getRequestMethod())
                        && "3".equals(exchange.getRequestHeaders().getFirst("x-xbl-contract-version"))
                        && "fixture".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    received.complete(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                }
                exchange.sendResponseHeaders(201, -1);
            }
        });
        server.start();
        try (var client = HttpClient.newHttpClient()) {
            final var local = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + request.uri().getPath());
            client.send(HttpRequest.newBuilder(request, (_, _) -> true).uri(local).build(), HttpResponse.BodyHandlers.discarding());
            final var body = JsonParser.parseString(received.getNow("")).getAsJsonObject();
            assertEquals("active", body.get("state").getAsString());
            final var rich = body.getAsJsonObject("activity").getAsJsonObject("richPresence");
            assertEquals("Map\"/1", rich.get("id").getAsString());
            assertEquals("4fc10100-5f7a-4470-899b-280835760c07", rich.get("scid").getAsString());
        } finally {
            server.stop(0);
        }
    }

}
