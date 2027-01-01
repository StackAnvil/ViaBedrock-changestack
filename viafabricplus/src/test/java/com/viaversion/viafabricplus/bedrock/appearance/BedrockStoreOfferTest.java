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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.google.gson.JsonParser;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.UUID;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockStoreOfferTest {

    private static final UUID ID = UUID.fromString("87d37c2e-6f50-4a49-83a7-0ff287dfac74");

    @Test
    void onlyTheAccountThatOwnsTheConnectionCanLookUpAnOffer() throws Exception {
        final var account = mock(BedrockAuthManager.class);
        final var identity = mock(AuthData.class);
        final var owner = new KeyPair(mock(PublicKey.class), null);
        when(account.getSessionKeyPair()).thenReturn(owner);
        when(identity.getSessionKeyPair()).thenReturn(new KeyPair(mock(PublicKey.class), null));
        final var product = new BedrockStoreOffer(ID, false);
        try (var catalog = mockStatic(BedrockMarketplaceAssets.class)) {
            assertNull(product.load(account, identity, "en_us"));
            catalog.verifyNoInteractions();
            when(identity.getSessionKeyPair()).thenReturn(owner);
            final var item = JsonParser.parseString("""
                    {"Id":"87d37c2e-6f50-4a49-83a7-0ff287dfac74","Title":{"neutral":"Island"}}
                    """).getAsJsonObject();
            catalog.when(() -> BedrockMarketplaceAssets.published(account, ID.toString())).thenReturn(item);
            assertEquals("Island", product.load(account, identity, "en_us").title());
            catalog.verify(() -> BedrockMarketplaceAssets.published(account, ID.toString()));
            catalog.verifyNoMoreInteractions();
        }
    }

    @Test
    void selectTheRequestedPersonaItemAndResolveTranslationsIndependently() {
        final var item = JsonParser.parseString("""
                {"Id":"87d37c2e-6f50-4a49-83a7-0ff287dfac74","ContentType":"PersonaDurable",
                 "Title":{"de-DE":"Hut","NEUTRAL":"Hat"},"Description":{"neutral":"A tall hat"},
                 "DisplayProperties":{"creatorName":"Fixture"}}
                """).getAsJsonObject();
        final var offer = new BedrockStoreOffer(ID, true);
        assertEquals(new BedrockStoreOffer.Details("Hut", "Fixture", "A tall hat"), offer.resolve(item, "de_de"));
        assertEquals("Hat", offer.resolve(item, "fr_fr").title());
        item.addProperty("Id", "00000000-0000-0000-0000-000000000000");
        assertNull(offer.resolve(item, "de_de"));
    }

    @Test
    void aMarketplaceProductCannotStandInForThePersonaPiece() {
        final var item = JsonParser.parseString("""
                {"Id":"87d37c2e-6f50-4a49-83a7-0ff287dfac74","ContentType":"World","Title":{"en-US":"Island"}}
                """).getAsJsonObject();
        assertNull(new BedrockStoreOffer(ID, true).resolve(item, "en_us"));
        final var product = new BedrockStoreOffer(ID, false);
        assertEquals(new BedrockStoreOffer.Details("Island", "", ""), product.resolve(item, "en_us"));
        item.addProperty("Title", false);
        assertNull(product.resolve(item, "en_us"));
    }

}
