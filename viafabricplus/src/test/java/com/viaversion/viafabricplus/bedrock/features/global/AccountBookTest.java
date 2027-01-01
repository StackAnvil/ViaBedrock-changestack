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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class AccountBookTest {

    private static AccountBook<JsonObject> book() {
        return new AccountBook<>(entry -> entry.get("xuid").getAsString());
    }

    private static JsonObject account(final String id, final String name) {
        final JsonObject entry = new JsonObject();
        entry.addProperty("xuid", id);
        entry.addProperty("name", name);
        return entry;
    }

    private static AccountBook<JsonObject> reopen(final AccountBook<JsonObject> book) {
        final var copy = book();
        copy.read(JsonParser.parseString(book.write(entry -> entry).toString()).getAsJsonObject(), entry -> entry);
        return copy;
    }

    @Test
    void legacyLoginAndServerPreferencesSurviveRenewalAndRestart() {
        final var accounts = book();
        final var first = account("11", "First");
        accounts.read(first, entry -> entry);
        assertSame(first, accounts.get());
        accounts.add(account("22", "Second"));
        accounts.bind(AccountBook.serverKey("Example.ORG", 19132), accounts.get());
        accounts.add(account("22", "Renamed"));
        accounts.select(first);

        final var saved = reopen(accounts);
        assertEquals(2, saved.all().size());
        assertEquals(first, saved.get());
        assertEquals(account("22", "Renamed"), saved.forServer("example.org:19132"));
        assertNull(saved.forServer("example.org:19133"));
    }

    @Test
    void rejectedSignInLeavesCurrentAccountAndAssignmentsIntact() {
        final var accounts = book();
        final var first = account("11", "First");
        accounts.add(first);
        accounts.bind("a:19132", first);
        assertThrows(IllegalArgumentException.class, () -> accounts.add(account("", "Unknown")));
        assertSame(first, accounts.get());
        assertSame(first, accounts.forServer("a:19132"));
    }

    @Test
    void removingActiveLoginClearsOnlyItsAssignmentsAndDoesNotSignInAnotherPlayer() {
        final var accounts = book();
        accounts.add(account("11", "First"));
        accounts.bind("a:19132", accounts.get());
        accounts.add(account("22", "Second"));
        accounts.bind("b:19132", accounts.get());
        accounts.remove(accounts.get());
        final var saved = reopen(accounts);
        assertNull(saved.get());
        assertNull(saved.forServer("b:19132"));
        assertEquals(account("11", "First"), saved.forServer("a:19132"));
        saved.remove(saved.all().getFirst());
        assertTrue(reopen(saved).all().isEmpty());
    }

}
