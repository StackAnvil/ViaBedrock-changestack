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

import net.raphimc.viabedrock.protocol.model.GameRule;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

final class GameRuleMappings {

    // Java 26.4.1 lists rules by resource key but submits edits by built-in registry ID.
    private static final Map<String, JavaRule> BEDROCK_TO_JAVA = Map.ofEntries(
            Map.entry("commandblockoutput", new JavaRule(6, "command_block_output")),
            Map.entry("commandblocksenabled", new JavaRule(5, "command_blocks_work")),
            Map.entry("dodaylightcycle", new JavaRule(0, "advance_time")),
            Map.entry("doweathercycle", new JavaRule(1, "advance_weather")),
            Map.entry("dotiledrops", new JavaRule(3, "block_drops")),
            Map.entry("doentitydrops", new JavaRule(10, "entity_drops")),
            Map.entry("domobloot", new JavaRule(29, "mob_drops")),
            Map.entry("domobspawning", new JavaRule(47, "spawn_mobs")),
            Map.entry("drowningdamage", new JavaRule(7, "drowning_damage")),
            Map.entry("falldamage", new JavaRule(11, "fall_damage")),
            Map.entry("firedamage", new JavaRule(12, "fire_damage")),
            Map.entry("freezedamage", new JavaRule(15, "freeze_damage")),
            Map.entry("doimmediaterespawn", new JavaRule(17, "immediate_respawn")),
            Map.entry("keepinventory", new JavaRule(18, "keep_inventory")),
            Map.entry("dolimitedcrafting", new JavaRule(20, "limited_crafting")),
            Map.entry("mobgriefing", new JavaRule(31, "mob_griefing")),
            Map.entry("naturalregeneration", new JavaRule(32, "natural_health_regeneration")),
            Map.entry("playerssleepingpercentage", new JavaRule(36, "players_sleeping_percentage")),
            Map.entry("playerwaypoints", new JavaRule(21, "locator_bar")),
            Map.entry("projectilescanbreakblocks", new JavaRule(37, "projectiles_can_break_blocks")),
            Map.entry("pvp", new JavaRule(38, "pvp")),
            Map.entry("randomtickspeed", new JavaRule(40, "random_tick_speed")),
            Map.entry("sendcommandfeedback", new JavaRule(43, "send_command_feedback")),
            Map.entry("showdeathmessages", new JavaRule(45, "show_death_messages")),
            Map.entry("spawnradius", new JavaRule(42, "respawn_radius")),
            Map.entry("tntexplodes", new JavaRule(55, "tnt_explodes")),
            Map.entry("tntexplosiondropdecay", new JavaRule(56, "tnt_explosion_drop_decay"))
    );

    // Protocol 2259 broadcasts both rules. Use the integer playerWaypoints for edits,
    // since locatorbar is the legacy boolean that Bedrock migrates on load.
    private static final String PLAYER_WAYPOINTS = "playerwaypoints";

    private static final Map<Integer, String> JAVA_TO_BEDROCK = BEDROCK_TO_JAVA.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(entry -> entry.getValue().id(), Map.Entry::getKey));

    static Map<String, String> toJavaValues(final Collection<GameRule> gameRules) {
        final Map<String, String> values = new HashMap<>();
        for (GameRule rule : gameRules) {
            final String bedrockName = rule.name().toLowerCase(Locale.ROOT);
            final JavaRule javaRule = BEDROCK_TO_JAVA.get(bedrockName);
            if (javaRule == null || !rule.editable()) {
                continue;
            }
            if (bedrockName.equals(PLAYER_WAYPOINTS)) {
                if (isWaypointMode(rule.value())) {
                    values.put("minecraft:" + javaRule.name(), Boolean.toString(rule.value().equals(1)));
                }
            } else if (rule.value() instanceof Boolean || rule.value() instanceof Integer) {
                values.put("minecraft:" + javaRule.name(), rule.value().toString());
            }
        }
        return values;
    }

    static String command(final Map<String, GameRule> gameRules, final int javaId, final String value) {
        final String bedrockName = JAVA_TO_BEDROCK.get(javaId);
        if (bedrockName == null) {
            return null;
        }
        final GameRule rule = gameRules.get(bedrockName);
        if (rule == null || !rule.editable()) {
            return null;
        }
        if (PLAYER_WAYPOINTS.equals(bedrockName)) {
            if (!isWaypointMode(rule.value()) || !validValue(Boolean.FALSE, value)) {
                return null;
            }
            return "/gamerule " + rule.name() + " " + ("true".equals(value) ? "everyone" : "off");
        }
        if (!validValue(rule.value(), value)) {
            return null;
        }
        return "/gamerule " + rule.name() + " " + value;
    }

    private static boolean isWaypointMode(final Object value) {
        return value instanceof Integer mode && (mode == 0 || mode == 1);
    }

    private static boolean validValue(final Object currentValue, final String value) {
        if (currentValue instanceof Boolean) {
            return "true".equals(value) || "false".equals(value);
        }
        if (currentValue instanceof Integer) {
            try {
                Integer.parseInt(value);
                return true;
            } catch (final NumberFormatException ignored) {
                return false;
            }
        }
        return false;
    }

    private GameRuleMappings() {
    }

    private record JavaRule(int id, String name) {
    }

}
