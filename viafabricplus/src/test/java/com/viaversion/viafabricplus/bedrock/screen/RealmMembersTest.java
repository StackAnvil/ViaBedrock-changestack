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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.screen.RealmMembers.MemberFilter;
import com.viaversion.viafabricplus.bedrock.screen.RealmMembers.MemberSort;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class RealmMembersTest {

    @Test
    void distinguishesOnlineFriendsFromPlayersInTheRealmAndOrdersByLastVisit() {
        final JsonObject world = JsonParser.parseString("""
                {"players":[{"uuid":"1"},{"uuid":"2"},{"uuid":"3","online":true}]}
                """).getAsJsonObject();
        final JsonObject activity = JsonParser.parseString("""
                {"result":{"activity":{"1":[{"e":20},{"e":5}],"2":[{"e":10}]}}}
                """).getAsJsonObject();
        final var names = Map.of("1", "Sam", "2", "Alex", "3", "Sky");
        final var members = new RealmMembers(Map.of("1", true), activity, names::get);
        assertEquals(List.of("3", "1", "2"), ids(members.matching(world, MemberFilter.ALL, MemberSort.RECENT, "")));
        assertEquals(List.of("1", "3"), ids(members.matching(world, MemberFilter.ONLINE, MemberSort.ALPHABETICAL, "S")));
        assertEquals(List.of("3"), ids(members.matching(world, MemberFilter.IN_REALM, MemberSort.RECENT, "")));
    }

    @Test
    void blockedMembersCanBeIdsOrObjectsAndDoNotModifyTheResponse() {
        final JsonObject blocked = JsonParser.parseString("""
                {"result":["1",{"uuid":"2","role":"Player"}]}
                """).getAsJsonObject();
        final var members = new RealmMembers(Map.of(), null, id -> id);
        assertEquals(List.of("1", "2"), ids(members.matching(blocked, MemberFilter.BLOCKED, MemberSort.ALPHABETICAL, "")));
        assertTrue(RealmMembers.find(null, blocked, "1").get("blocked").getAsBoolean());
        assertEquals("Player", RealmMembers.find(null, blocked, "2").get("role").getAsString());
        assertFalse(blocked.getAsJsonArray("result").get(1).getAsJsonObject().has("blocked"));
    }

    private static List<String> ids(final List<JsonObject> members) {
        return members.stream().map(member -> member.get("uuid").getAsString()).toList();
    }

}
