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

import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;

/**
 * Molang queries that only test one actor status flag. Target 1.26.60.5 registers each of these with a callback that
 * returns 1.0 when the flag is set and 0.0 otherwise, including when there is no actor. Several names share a flag.
 */
final class NativeActorFlagQueries {

    static final Map<String, ActorFlags> FLAGS = Map.ofEntries(
            Map.entry("is_onfire", ActorFlags.ONFIRE),
            Map.entry("is_sneaking", ActorFlags.SNEAKING),
            Map.entry("is_sprinting", ActorFlags.SPRINTING),
            Map.entry("is_using_item", ActorFlags.USINGITEM),
            Map.entry("is_invisible", ActorFlags.INVISIBLE),
            Map.entry("is_in_love", ActorFlags.INLOVE),
            Map.entry("is_saddled", ActorFlags.SADDLED),
            Map.entry("is_powered", ActorFlags.POWERED),
            Map.entry("is_ignited", ActorFlags.IGNITED),
            Map.entry("is_baby", ActorFlags.BABY),
            Map.entry("is_critical", ActorFlags.CRITICAL),
            Map.entry("is_silent", ActorFlags.SILENT),
            Map.entry("is_wall_climbing", ActorFlags.WALLCLIMBING),
            Map.entry("can_climb", ActorFlags.CANCLIMB),
            Map.entry("can_swim", ActorFlags.CANSWIM),
            Map.entry("can_fly", ActorFlags.CANFLY),
            Map.entry("can_walk", ActorFlags.CANWALK),
            Map.entry("is_resting", ActorFlags.RESTING),
            Map.entry("is_sitting", ActorFlags.SITTING),
            Map.entry("is_angry", ActorFlags.ANGRY),
            Map.entry("is_interested", ActorFlags.INTERESTED),
            Map.entry("is_charged", ActorFlags.CHARGED),
            Map.entry("is_tamed", ActorFlags.TAMED),
            Map.entry("is_orphaned", ActorFlags.ORPHANED),
            Map.entry("is_leashed", ActorFlags.LEASHED),
            Map.entry("is_sheared", ActorFlags.SHEARED),
            Map.entry("is_gliding", ActorFlags.GLIDING),
            Map.entry("is_elder", ActorFlags.ELDER),
            Map.entry("is_moving", ActorFlags.MOVING),
            Map.entry("is_breathing", ActorFlags.BREATHING),
            Map.entry("is_chested", ActorFlags.CHESTED),
            Map.entry("is_stackable", ActorFlags.STACKABLE),
            Map.entry("show_bottom", ActorFlags.SHOW_BOTTOM),
            Map.entry("is_standing", ActorFlags.STANDING),
            Map.entry("is_shaking", ActorFlags.SHAKING),
            Map.entry("is_idling", ActorFlags.IDLING),
            Map.entry("is_casting", ActorFlags.CASTING),
            Map.entry("is_charging", ActorFlags.CHARGING),
            Map.entry("can_power_jump", ActorFlags.CAN_POWER_JUMP),
            Map.entry("can_dash", ActorFlags.CAN_DASH),
            Map.entry("is_lingering", ActorFlags.LINGERING),
            Map.entry("has_collision", ActorFlags.HAS_COLLISION),
            Map.entry("has_gravity", ActorFlags.HAS_GRAVITY),
            Map.entry("is_fire_immune", ActorFlags.FIRE_IMMUNE),
            Map.entry("is_dancing", ActorFlags.DANCING),
            Map.entry("is_enchanted", ActorFlags.ENCHANTED),
            Map.entry("is_transforming", ActorFlags.IS_TRANSFORMING),
            Map.entry("can_damage_nearby_mobs", ActorFlags.DAMAGENEARBYMOBS),
            Map.entry("is_swimming", ActorFlags.SWIMMING),
            Map.entry("is_bribed", ActorFlags.BRIBED),
            Map.entry("is_pregnant", ActorFlags.IS_PREGNANT),
            Map.entry("is_laying_egg", ActorFlags.LAYING_EGG),
            Map.entry("is_eating", ActorFlags.EATING),
            Map.entry("is_laying_down", ActorFlags.LAYING_DOWN),
            Map.entry("is_sneezing", ActorFlags.SNEEZING),
            Map.entry("is_rolling", ActorFlags.ROLLING),
            Map.entry("is_scared", ActorFlags.SCARED),
            Map.entry("blocking", ActorFlags.BLOCKING),
            Map.entry("is_sleeping", ActorFlags.SLEEPING),
            Map.entry("is_illager_captain", ActorFlags.IS_ILLAGER_CAPTAIN),
            Map.entry("is_stunned", ActorFlags.STUNNED),
            Map.entry("is_roaring", ActorFlags.ROARING),
            Map.entry("is_delayed_attacking", ActorFlags.DELAYED_ATTACK),
            Map.entry("is_avoiding_mobs", ActorFlags.IS_AVOIDING_MOBS),
            Map.entry("is_avoiding_block", ActorFlags.IS_AVOIDING_BLOCK),
            Map.entry("facing_target_to_range_attack", ActorFlags.FACING_TARGET_TO_RANGE_ATTACK),
            Map.entry("is_in_ui", ActorFlags.IS_IN_UI),
            Map.entry("is_stalking", ActorFlags.STALKING),
            Map.entry("is_emoting", ActorFlags.EMOTING),
            Map.entry("is_celebrating", ActorFlags.CELEBRATING),
            Map.entry("is_admiring", ActorFlags.ADMIRING),
            Map.entry("is_celebrating_special", ActorFlags.CELEBRATING_SPECIAL),
            Map.entry("out_of_control", ActorFlags.OUT_OF_CONTROL),
            Map.entry("is_ram_attacking", ActorFlags.RAM_ATTACK),
            Map.entry("is_playing_dead", ActorFlags.PLAYING_DEAD),
            Map.entry("is_croaking", ActorFlags.CROAKING),
            Map.entry("is_eating_mob", ActorFlags.EAT_MOB),
            Map.entry("is_jump_goal_jumping", ActorFlags.JUMP_GOAL_JUMP),
            Map.entry("is_emerging", ActorFlags.EMERGING),
            Map.entry("is_sniffing", ActorFlags.SNIFFING),
            Map.entry("is_digging", ActorFlags.DIGGING),
            Map.entry("is_sonic_boom", ActorFlags.SONIC_BOOM),
            Map.entry("has_dash_cooldown", ActorFlags.HAS_DASH_COOLDOWN),
            Map.entry("is_searching", ActorFlags.SEARCHING),
            Map.entry("is_crawling", ActorFlags.CRAWLING),
            Map.entry("is_scenting", ActorFlags.TIMER_FLAG_1),
            Map.entry("timer_flag_1", ActorFlags.TIMER_FLAG_1),
            Map.entry("is_feeling_happy", ActorFlags.TIMER_FLAG_2),
            Map.entry("is_rising", ActorFlags.TIMER_FLAG_2),
            Map.entry("timer_flag_2", ActorFlags.TIMER_FLAG_2),
            Map.entry("timer_flag_3", ActorFlags.TIMER_FLAG_3));
    /** Marks a query map that carries native flags, so an absent flag query reads as clear instead of missing. */
    static final String PRESENT = "\0native_flags";

    private NativeActorFlagQueries() {
    }

    /**
     * Adds the set flags only. Every actor frame copies its query map several times, and writing all of these names
     * as false made those copies dominate per-frame allocation. A clear flag is read as 0 through {@link #PRESENT}.
     */
    static void put(final Map<String, Object> queries, final Set<ActorFlags> flags) {
        queries.put(PRESENT, true);
        FLAGS.forEach((name, flag) -> {
            if (flags.contains(flag)) {
                queries.put(name, true);
            }
        });
    }

    /** Whether an absent query reads as a clear native flag in this query map. */
    static boolean clear(final Map<String, ?> queries, final String name) {
        return FLAGS.containsKey(name) && queries.containsKey(PRESENT);
    }

}
