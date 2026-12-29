/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import net.raphimc.viabedrock.protocol.model.GameRule;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GameRuleMappingsTest {

    @Test
    void malformedUpdatesKeepTheLastValidRuleAndDoNotBlockLaterEdits() {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getServerState()).thenReturn(State.PLAY);
        final var storage = new GameRulesStorage(user, new GameRule[]{
            new GameRule("doImmediateRespawn", true, false),
            new GameRule("randomTickSpeed", true, 3)
        }, Map.of("doimmediaterespawn", false, "randomtickspeed", 1, "playerwaypoints", 1));

        storage.updateGameRules(new GameRule[]{
            new GameRule("DOIMMEDIATERESPAWN", false, 1),
            new GameRule("randomTickSpeed", false, true),
            new GameRule("randomTickSpeed", true, 0.5F),
            new GameRule("playerWaypoints", true, 0)
        });

        assertEquals(Boolean.FALSE, storage.getGameRule("doImmediateRespawn"));
        assertEquals("3", storage.getJavaGameRuleValues().get("minecraft:random_tick_speed"));
        assertEquals("false", storage.getJavaGameRuleValues().get("minecraft:locator_bar"));
        storage.updateGameRules(new GameRule[]{new GameRule("randomTickSpeed", false, 3)});
        assertNull(storage.toBedrockGameRuleCommand("minecraft:random_tick_speed", "4"));
    }

    @Test
    void mapsOnlyEditableRulesWithCompatibleJavaTypes() {
        final List<GameRule> rules = List.of(
                new GameRule("doDayLightCycle", true, false),
                new GameRule("randomTickSpeed", true, 4),
                new GameRule("keepInventory", false, true),
                new GameRule("customRule", true, true));

        assertEquals(Map.of("minecraft:advance_time", "false", "minecraft:random_tick_speed", "4"),
                GameRuleMappings.toJavaValues(rules));
    }

    @Test
    void acceptsOnlyKnownEditableRuleChangesWithValidValues() {
        final GameRule rule = new GameRule("doDayLightCycle", true, true);
        final Map<String, GameRule> rules = Map.of("dodaylightcycle", rule);

        assertEquals("/gamerule doDayLightCycle false",
                GameRuleMappings.command(rules, "minecraft:advance_time", "false"));
        assertNull(GameRuleMappings.command(rules, "minecraft:advance_time", "false; stop"));
        assertNull(GameRuleMappings.command(rules, "minecraft:keep_inventory", "false"));
        assertNull(GameRuleMappings.command(Map.of("dodaylightcycle", new GameRule("doDayLightCycle", false, true)),
                "minecraft:advance_time", "false"));
    }

    @Test
    void playerWaypointsIntRuleBacksTheJavaLocatorBarSwitch() {
        assertEquals(Map.of("minecraft:locator_bar", "false"),
                GameRuleMappings.toJavaValues(List.of(new GameRule("playerWaypoints", true, 0), new GameRule("locatorBar", true, true))));
        assertEquals(Map.of("minecraft:locator_bar", "true"),
                GameRuleMappings.toJavaValues(List.of(new GameRule("playerWaypoints", true, 1))));
        assertEquals(Map.of(), GameRuleMappings.toJavaValues(List.of(new GameRule("playerWaypoints", true, 2))));

        final Map<String, GameRule> rules = Map.of("playerwaypoints", new GameRule("playerWaypoints", true, 1));
        assertEquals("/gamerule playerWaypoints 0", GameRuleMappings.command(rules, "minecraft:locator_bar", "false"));
        assertEquals("/gamerule playerWaypoints 1", GameRuleMappings.command(rules, "minecraft:locator_bar", "true"));
        assertNull(GameRuleMappings.command(rules, "minecraft:locator_bar", "1"));
    }

}
