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
package com.viaversion.viafabricplus.bedrock.party;

import net.pistonmaster.stackanvil.social.BedrockPartyDestination;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

final class BedrockPartyDestinationTest {

    @Test
    void malformedLobbyDataCannotStartTravel() {
        final JsonObject lobby = new JsonObject();
        assertNull(BedrockPartyDestination.parse(lobby));
        lobby.addProperty("DestinationType", "External");
        lobby.addProperty("DestinationId", "play.example.com");
        lobby.addProperty("DestinationPort", "19132");
        final var valid = BedrockPartyDestination.parse(lobby);
        assertNotNull(valid);
        assertEquals(BedrockPartyDestination.Intent.Notify, valid.intent());
        for (final String port : new String[] {"0", "-1", "65536", "19132.5", "invalid"}) {
            lobby.addProperty("DestinationPort", port);
            assertNull(BedrockPartyDestination.parse(lobby));
        }
        lobby.addProperty("DestinationPort", "19132");
        lobby.addProperty("Intent", "Unknown");
        assertNull(BedrockPartyDestination.parse(lobby));
    }

    @Test
    void renamedDestinationsDoNotRestartTravelButNewCookiesDo() {
        final var original =
                new BedrockPartyDestination(
                        BedrockPartyDestination.Type.External,
                        "play.example.com",
                        19132,
                        "First name",
                        "first",
                        BedrockPartyDestination.Intent.Notify);
        final var renamed =
                new BedrockPartyDestination(
                        original.type(),
                        original.id(),
                        original.port(),
                        "New name",
                        original.cookie(),
                        BedrockPartyDestination.Intent.OptIn);
        assertTrue(original.sameTarget(renamed));
        assertFalse(
                original.sameTarget(
                        new BedrockPartyDestination(
                                original.type(),
                                original.id(),
                                original.port(),
                                renamed.name(),
                                "second",
                                original.intent())));
        assertFalse(original.sameTarget(null));
    }

    @Test
    void realmIdsMustFitTheServiceIntegerRange() {
        for (final String id : new String[] {"0", "-1", "1/other", "9223372036854775808"}) {
            assertThrows(
                    IllegalArgumentException.class,
                    () ->
                            new BedrockPartyDestination(
                                    BedrockPartyDestination.Type.Realm,
                                    id,
                                    0,
                                    "",
                                    "",
                                    BedrockPartyDestination.Intent.Notify));
        }
        assertDoesNotThrow(
                () ->
                        new BedrockPartyDestination(
                                BedrockPartyDestination.Type.Realm,
                                Long.toString(Long.MAX_VALUE),
                                0,
                                "",
                                "",
                                BedrockPartyDestination.Intent.OptIn));
    }

}
