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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.GameRule;
import net.raphimc.viabedrock.protocol.packet.PlayPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GameRuleMappingsTest {

    @Test
    void incompleteOrTrailingUpdatesCannotChangeRuleValuesOrEditability() throws Exception {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getServerState()).thenReturn(State.PLAY);
        final var rules = new GameRulesStorage(user, new GameRule[]{new GameRule("randomTickSpeed", true, 3)}, Map.of("randomtickspeed", 1));
        doReturn(rules).when(user).get(GameRulesStorage.class);
        final var protocol = new RuleProtocol();
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.GAME_RULE_ARRAY.write(input, new GameRule[]{new GameRule("randomTickSpeed", false, 9), new GameRule("randomTickSpeed", false, 7)});
            final int size = input.writerIndex();
            input.writeByte(0);
            protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.GAME_RULES_CHANGED, input.duplicate(), user));
            assertEquals(3, rules.<Integer>getGameRule("randomtickspeed"));
            assertEquals("/gamerule randomTickSpeed 4", rules.toBedrockGameRuleCommand(40, "4"));
            input.writerIndex(size - 1);
            protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.GAME_RULES_CHANGED, input.duplicate(), user));
            assertEquals(3, rules.<Integer>getGameRule("randomtickspeed"));
            assertEquals("/gamerule randomTickSpeed 4", rules.toBedrockGameRuleCommand(40, "4"));
            input.writerIndex(size);
            protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.GAME_RULES_CHANGED, input.duplicate(), user));
            assertEquals(7, rules.<Integer>getGameRule("randomtickspeed"));
            assertNull(rules.toBedrockGameRuleCommand(40, "4"));
        } finally {
            input.release();
        }
    }

    @Test
    void unknownVariantsInvalidateTheBatchButNullAndUnrecognizedNamesDoNot() throws Exception {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getServerState()).thenReturn(State.PLAY);
        final var rules = new GameRulesStorage(user, new GameRule[0], Map.of("randomtickspeed", 1));
        doReturn(rules).when(user).get(GameRulesStorage.class);
        final var protocol = new RuleProtocol();
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 3);
            BedrockTypes.GAME_RULE.write(input, new GameRule("RANDOMTICKSPEED", true, 5));
            // The Kelvin sign folds to ASCII k under Unicode case conversion.
            BedrockTypes.GAME_RULE.write(input, new GameRule("randomTicKSpeed", false, 8));
            BedrockTypes.STRING.write(input, "randomTickSpeed");
            input.writeBoolean(false);
            final int tag = input.writerIndex();
            input.writeByte(4);
            protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.GAME_RULES_CHANGED, input.duplicate(), user));
            assertEquals(1, rules.<Integer>getGameRule("randomtickspeed"));
            input.setByte(tag, 0);
            protocol.receive(new PacketWrapperImpl(ClientboundBedrockPackets.GAME_RULES_CHANGED, input.duplicate(), user));
            assertEquals(5, rules.<Integer>getGameRule("randomtickspeed"));
        } finally {
            input.release();
        }
    }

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
        assertNull(storage.toBedrockGameRuleCommand(40, "4"));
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
                GameRuleMappings.command(rules, 0, "false"));
        assertNull(GameRuleMappings.command(rules, 0, "false; stop"));
        assertNull(GameRuleMappings.command(rules, 18, "false"));
        assertNull(GameRuleMappings.command(Map.of("dodaylightcycle", new GameRule("doDayLightCycle", false, true)),
                0, "false"));
    }

    @Test
    void playerWaypointsIntRuleBacksTheJavaLocatorBarSwitch() {
        assertEquals(Map.of("minecraft:locator_bar", "false"),
                GameRuleMappings.toJavaValues(List.of(new GameRule("playerWaypoints", true, 0), new GameRule("locatorBar", true, true))));
        assertEquals(Map.of("minecraft:locator_bar", "true"),
                GameRuleMappings.toJavaValues(List.of(new GameRule("playerWaypoints", true, 1))));
        assertEquals(Map.of(), GameRuleMappings.toJavaValues(List.of(new GameRule("playerWaypoints", true, 2))));

        final Map<String, GameRule> rules = Map.of("playerwaypoints", new GameRule("playerWaypoints", true, 1));
        assertEquals("/gamerule playerWaypoints off", GameRuleMappings.command(rules, 21, "false"));
        assertEquals("/gamerule playerWaypoints everyone", GameRuleMappings.command(rules, 21, "true"));
        assertNull(GameRuleMappings.command(Map.of("playerwaypoints", new GameRule("playerWaypoints", true, 2)), 21, "true"));
        assertNull(GameRuleMappings.command(rules, 21, "1"));
    }

    private static final class RuleProtocol extends BedrockProtocol {
        private RuleProtocol() {
            PlayPackets.register(this);
        }

        private void receive(final PacketWrapperImpl packet) throws Exception {
            this.clientboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
        }
    }

}
