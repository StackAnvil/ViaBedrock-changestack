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

import com.google.gson.JsonParser;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ServerData;
import net.raphimc.viabedrock.protocol.storage.MatchmakingQueue;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockServerCatalogTest {

    @Test
    void directJoinDoesNotInheritMatchmakingFromTheSameCatalogAddress() {
        final var entry = new BedrockServerConnection.Experience("Parkour", "example.invalid");
        final var catalog = mock(UserConnection.class);
        BedrockServerConnection.configureMatchmaking(entry, catalog);
        verify(catalog).put(any(MatchmakingQueue.class));

        final var direct = mock(UserConnection.class);
        BedrockServerConnection.configureMatchmaking(new ServerData(entry.name, entry.ip, ServerData.Type.OTHER), direct);
        verifyNoInteractions(direct);
    }

    @Test
    void promotionsRankMatchingConnectActionsWithoutChangingTheServerList() throws IOException {
        final var servers = BedrockServerCatalog.parse(JsonParser.parseString("""
            {"data":{"Items":[
              {"Id":"a","Title":{"NEUTRAL":"A"},"DisplayProperties":{"promotion":{
                "buttonActionType":"connect","buttonActionUri":"a","promotionRank":2}}},
              {"Id":"b","Title":{"NEUTRAL":"B"},"DisplayProperties":{"experienceId":"farm","promotion":{
                "buttonActionType":"connect","buttonActionUri":"farm","promotionRank":1,
                "buttonText":"Farm It!","caption":"Play Now!","badgeImageUri":"farm.gif"}}},
              {"Id":"c","Title":{"NEUTRAL":"C"},"DisplayProperties":{"promotion":{
                "buttonActionType":"connect","buttonActionUri":"other"}}},
              {"Id":"d","Title":{"NEUTRAL":"D"},"DisplayProperties":{"promotion":{
                "buttonActionType":"open","buttonActionUri":"d"}}},
              {"Id":"e","Title":{"NEUTRAL":"E"},"DisplayProperties":{}}
            ]}}
            """).getAsJsonObject());
        final var promoted = BedrockServerCatalog.promotions(servers);
        assertEquals(List.of("a", "b", "c", "d", "e"), servers.stream().map(BedrockServerCatalog.Server::id).toList());
        assertEquals(List.of(servers.get(1), servers.get(0)), promoted);
        assertEquals(new BedrockServerCatalog.Promotion("farm.gif", "Play Now!", "Farm It!", 1), promoted.getFirst().promotion());
        assertTrue(BedrockServerCatalog.promotions(servers.subList(2, 5)).isEmpty());
    }

    @Test
    void unknownPlayerCountsLeaveRoomForDirectStatusWhileZeroIsPreserved() throws IOException {
        final var response = JsonParser.parseString("""
            {"result":[
              {"experienceId":"empty","playerCount":0},
              {"experienceId":"missing"},
              {"experienceId":"negative","playerCount":-1},
              {"experienceId":"overflow","playerCount":4294967297},
              {"experienceId":"fraction","playerCount":2.5},
              {"experienceId":"active","playerCount":45}
            ]}
            """).getAsJsonObject();
        assertEquals(Map.of("empty", 0, "active", 45), BedrockServerCatalog.parsePlayerCounts(response));
    }

    @Test
    void onlyAnOmittedCatalogPortUsesTheDefault() throws IOException {
        final var response = JsonParser.parseString("""
            {"data":{"Items":[
              {"Id":"default","Title":{"NEUTRAL":"Default"},"DisplayProperties":{"url":"example.test"}},
              {"Id":"invalid","Title":{"NEUTRAL":"Invalid"},"DisplayProperties":{"url":"example.test","port":19132.5}}
            ]}}
            """).getAsJsonObject();
        final var servers = BedrockServerCatalog.parse(response);
        assertEquals("example.test:19132", servers.getFirst().address());
        assertFalse(servers.getLast().hasAddress());
    }

    @Test
    void invalidJoinPortsCannotTruncateToTheUsableDestination() {
        for (final String port : new String[]{"19132.5", "4294986428"}) {
            final var response = JsonParser.parseString("""
                {"result":{"networkProtocol":"NetherNet","ipV4Address":"example.test","port":%s}}
                """.formatted(port)).getAsJsonObject();
            assertThrows(IOException.class, () -> BedrockServerCatalog.parseJoin(response), port);
        }
    }

    @Test
    void keepsHostedAndDirectExperiencesTogetherInCatalogOrderRegardlessOfLegacyRank() throws Exception {
        final var response = JsonParser.parseString("""
            {"data":{"Items":[
              {"Id":"hosted","Title":{"NEUTRAL":"Hosted"},"DisplayProperties":{"url":"","experienceId":"world"}},
              {"Id":"direct","Title":{"NEUTRAL":"Direct"},"DisplayProperties":{"url":"example.test","port":19132}},
              {"Id":"legacy","Title":{"NEUTRAL":"Legacy"},"DisplayProperties":{"rank":3}}
            ]}}
            """).getAsJsonObject();

        final var servers = BedrockServerCatalog.parse(response);
        assertEquals(3, servers.size());
        assertEquals("world", servers.getFirst().experienceId());
        assertFalse(servers.getFirst().hasAddress());
        assertEquals("example.test:19132", servers.get(1).address());
        assertEquals("legacy", servers.getLast().experienceId());
    }

    @Test
    void creatorNetherNetJoinsKeepTheNetworkIdWithoutAnIpAddressOrPort() throws Exception {
        final var response = JsonParser.parseString("""
            {"result":{"networkProtocol":"NetherNet_JsonRpc","netherNetId":"12345678-1234-1234-1234-123456789abc",
              "destinationInfo":{"experienceName":"Example"}}}
            """).getAsJsonObject();
        final var join = BedrockServerCatalog.parseJoin(response);
        assertEquals("12345678-1234-1234-1234-123456789abc", join.address());
        assertEquals("NetherNet_JsonRpc", join.networkProtocol());
    }

    @Test
    void httpNetherNetJoinsUseTheSignalingHostAndPort() throws Exception {
        final var response = JsonParser.parseString("""
            {"result":{"networkProtocol":"NetherNet","ipV4Address":"example.test","port":19132}}
            """).getAsJsonObject();
        final var join = BedrockServerCatalog.parseJoin(response);
        assertEquals("nethernet://example.test:19132", join.address());
        assertEquals("NetherNet", join.networkProtocol());
    }

    @Test
    void socketJoinsRetainTheirAdvertisedPort() throws Exception {
        final var response = JsonParser.parseString("""
            {"result":{"ipV4Address":"127.0.0.1","port":19132}}
            """).getAsJsonObject();
        assertEquals("127.0.0.1:19132", BedrockServerCatalog.parseJoin(response).address());
    }

    @Test
    void aNetherNetJoinCannotUseAnIpFallbackWhenTheNetworkIdIsMissing() {
        final var response = JsonParser.parseString("""
            {"result":{"networkProtocol":"NetherNet_JsonRpc","ipV4Address":"127.0.0.1","port":19132}}
            """).getAsJsonObject();
        assertThrows(IOException.class, () -> BedrockServerCatalog.parseJoin(response));
    }

}
