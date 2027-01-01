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

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Authored binding expressions use the equipped slot and the owner's native skeleton. */
public final class BedrockAttachableBindings {

    private final Map<String, BedrockMolang.Program> programs;

    public BedrockAttachableBindings(final JsonObject geometry) throws IOException {
        final Map<String, BedrockMolang.Program> programs = new LinkedHashMap<>();
        if (geometry.has("bones")) {
            for (final var value : geometry.getAsJsonArray("bones")) {
                final var bone = value.getAsJsonObject();
                if (bone.has("binding")) {
                    programs.put(bone.get("name").getAsString(),
                        BedrockMolang.Program.parse(new JsonPrimitive(bone.get("binding").getAsString()), 0));
                }
            }
        }
        this.programs = Collections.unmodifiableMap(programs);
    }

    /** Declared anchors can be inspected before the equipped item's scripts run. */
    public Set<String> bones() {
        return this.programs.keySet();
    }

    Resolved evaluate(final BedrockMolang molang) throws IOException {
        final Map<String, String> targets = new LinkedHashMap<>();
        for (final var entry : this.programs.entrySet()) {
            final var value = molang.value(entry.getValue());
            if (value.isString()) {
                targets.put(entry.getKey(), value.getAsString());
            }
        }
        if (!molang.hasCompleteQueries()) {
            throw new IOException("Attachable binding requires unsupported queries " + molang.missingQueries());
        }
        return new Resolved(this.programs.keySet(), targets);
    }

    /**
     * Queries the equipped owner supplies to its attachables. Target 1.26.60.5 registers query.time_stamp with
     * callback 142cb8120, which returns the owner's level tick as a float. Hive's Chroma Crown cycles its colour
     * frames with it.
     */
    public static Map<String, Object> queries(final long levelTick) {
        return Map.of("item_slot_to_bone_name", (BedrockActorAnimation.Query) arguments -> {
            if (arguments.isEmpty() || !(arguments.getFirst() instanceof String slot)) {
                return "";
            }
            return switch (slot) {
                case "main_hand" -> "rightitem";
                case "off_hand" -> "leftitem";
                default -> slot;
            };
        }, "time_stamp", (float) levelTick);
    }

    /** A declared expression suppresses implicit same-name binding even when it produces no owner name. */
    public record Resolved(Set<String> declared, Map<String, String> targets) {
        public static final Resolved EMPTY = new Resolved(Set.of(), Map.of());

        public Resolved {
            declared = Set.copyOf(declared);
            targets = Map.copyOf(targets);
            if (!declared.containsAll(targets.keySet())) {
                throw new IllegalArgumentException("Undeclared attachable binding target");
            }
        }
    }

}
