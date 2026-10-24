/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

class CookingRecipeSearchTest {

    @Test
    void normalizesTheQueryAndKeepsNameProductionLazy() {
        assertTrue(new CookingRecipeSearch("").matches(() -> fail("Unexpected primary lookup"), () -> fail("Unexpected label lookup")));
        assertTrue(new CookingRecipeSearch("STRASSE").matches(() -> bytes("Straße"), () -> fail("Unexpected label lookup")));
        assertTrue(new CookingRecipeSearch("CAFÉ").matches(() -> bytes("other"), () -> bytes("§aCafé")));
        assertFalse(new CookingRecipeSearch("§acafé").matches(() -> bytes("other"), () -> bytes("§aCafé")));
        assertFalse(new CookingRecipeSearch(" beef ").matches(() -> bytes("Beef"), () -> bytes("")));
        assertFalse(new CookingRecipeSearch("beef raw").matches(() -> bytes("Raw Beef"), () -> bytes("")));
        assertFalse(new CookingRecipeSearch("be" + Character.toString(0x200B) + "ef").matches(() -> bytes("Beef"), () -> bytes("")));
        final byte[] query = bytes("BEEF");
        final var search = new CookingRecipeSearch(query);
        query[0] = 'x';
        assertTrue(search.matches(() -> bytes("Beef"), () -> fail("Unexpected label lookup")));
    }

    @Test
    void strippingUsesTheNativeByteAutomatonIncludingIncompleteAndUnknownCodes() {
        assertArrayEquals(bytes("A§ZB§xC"), CookingRecipeSearch.stripFormatting(bytes("§aA§ZB§xC§w")));
        assertArrayEquals(bytes("A"), CookingRecipeSearch.stripFormatting(bytes("A§")));
        assertArrayEquals(bytes("A"), CookingRecipeSearch.stripFormatting(new byte[]{'A', (byte) 0xC2}));
        assertArrayEquals(new byte[]{(byte) 0xC2, (byte) 0xC2, (byte) 0xA7, 'a'},
                CookingRecipeSearch.stripFormatting(new byte[]{(byte) 0xC2, (byte) 0xC2, (byte) 0xA7, 'a'}));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_COOKING_SEARCH", matches = ".+")
    void matchesTheCapturedPredicateCompositionAndLazyNameBoundaries() throws Exception {
        final var data = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_COOKING_SEARCH")))).getAsJsonObject();
        int cases = 0;
        for (final var element : data.getAsJsonArray("rows")) {
            final var row = element.getAsJsonObject();
            final var primary = new AtomicInteger();
            final var secondary = new AtomicInteger();
            final var search = new CookingRecipeSearch(row.get("query").getAsString());
            final boolean admitted = row.get("filtering").getAsBoolean() || row.get("eligible").getAsBoolean();
            final boolean match = admitted && search.matches(
                    () -> {
                        primary.incrementAndGet();
                        return bytes(row.get("primary").getAsString());
                    },
                    () -> {
                        secondary.incrementAndGet();
                        return bytes(row.get("secondary").getAsString());
                    });
            assertEquals(row.get("result").getAsInt(), match ? row.get("availability").getAsInt() : 3);
            assertEquals(row.get("primaryCalls").getAsInt(), primary.get());
            assertEquals(row.get("secondaryCalls").getAsInt(), secondary.get());
            cases++;
        }
        assertEquals(304, cases);
    }

    private static byte[] bytes(final String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

}
