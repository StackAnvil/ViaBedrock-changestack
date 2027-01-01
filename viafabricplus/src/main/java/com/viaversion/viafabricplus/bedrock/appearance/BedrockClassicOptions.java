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
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Classic skin animation aliases and render flags carried in SkinResourcePatch. */
public record BedrockClassicOptions(
        Map<String, String> animations, Map<String, Boolean> rendering) {

    private static final Set<String> FLAGS =
            Set.of("enable_attachables", "held_item_ignores_lighting", "hide_armor");
    private static final Pattern ALIAS = Pattern.compile("[a-zA-Z0-9_:.\\-]{1,128}");
    private static final Pattern REFERENCE =
            Pattern.compile("(?:animation|controller\\.animation)\\.[a-zA-Z0-9_:.\\-]{1,240}");

    public static final BedrockClassicOptions EMPTY = new BedrockClassicOptions(Map.of(), Map.of());

    public BedrockClassicOptions {
        if (animations.size() > 128 || rendering.size() > 3) {
            throw new IllegalArgumentException("Too many classic skin options");
        }
        for (final var entry : animations.entrySet()) {
            if (!ALIAS.matcher(entry.getKey()).matches()
                    || (!entry.getValue().isEmpty()
                            && !REFERENCE.matcher(entry.getValue()).matches())) {
                throw new IllegalArgumentException("Invalid classic skin animation alias");
            }
        }
        if (!FLAGS.containsAll(rendering.keySet())) {
            throw new IllegalArgumentException("Invalid classic skin render flag");
        }
        animations = Map.copyOf(animations);
        rendering = Map.copyOf(rendering);
    }

    public static BedrockClassicOptions read(final JsonObject definition) throws IOException {
        try {
            final Map<String, String> animations = new LinkedHashMap<>();
            if (definition.has("animations")) {
                for (final var entry : definition.getAsJsonObject("animations").entrySet()) {
                    if (!entry.getValue().isJsonPrimitive()
                            || !entry.getValue().getAsJsonPrimitive().isString()) {
                        throw new IOException("The skin animation alias must name an animation");
                    }
                    animations.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
            final Map<String, Boolean> rendering = new LinkedHashMap<>();
            for (final String flag : FLAGS) {
                if (!definition.has(flag)) {
                    continue;
                }
                if (!definition.get(flag).isJsonPrimitive()
                        || !definition.get(flag).getAsJsonPrimitive().isBoolean()) {
                    throw new IOException("The skin render flag must be a boolean");
                }
                rendering.put(flag, definition.get(flag).getAsBoolean());
            }
            return new BedrockClassicOptions(animations, rendering);
        } catch (final RuntimeException e) {
            throw new IOException("The classic skin options are invalid", e);
        }
    }

    /** Resolved geometry flags override explicit skin aliases in the target's conversion order. */
    static BedrockClassicOptions read(final JsonObject definition, final BedrockClassicModel model)
            throws IOException {
        final BedrockClassicOptions options = read(definition);
        if (model == null) {
            return options;
        }
        final JsonObject selected;
        try {
            selected =
                    JsonParser.parseString(model.geometry())
                            .getAsJsonObject()
                            .getAsJsonArray("minecraft:geometry")
                            .get(0)
                            .getAsJsonObject();
        } catch (final RuntimeException e) {
            throw new IOException("The resolved skin geometry is invalid", e);
        }
        final Map<String, String> animations = new LinkedHashMap<>(options.animations());
        if (geometryFlag(selected, "animationArmsDown")) {
            animations.put("move.arms", "animation.player.move.arms.stationary");
        }
        if (geometryFlag(selected, "animationArmsOutFront")) {
            animations.put("move.arms", "animation.player.move.arms.zombie");
            animations.put("riding.arms", "animation.player.riding.arms.zombie");
            animations.put("holding", "animation.player.holding.zombie");
        }
        if (geometryFlag(selected, "animationInvertedCrouch")) {
            animations.put("sneaking", "animation.player.move.sneaking.inverted");
        }
        if (geometryFlag(selected, "animationStatueOfLibertyArms")) {
            animations.put("move.arms", "animation.player.move.arms.statue_of_liberty");
        }
        if (geometryFlag(selected, "animationSingleArmAnimation")) {
            animations.put("move.arms", "animation.player.move.arms.single");
        }
        if (geometryFlag(selected, "animationNoHeadBob")) {
            animations.put("bob", "animation.player.bob.stationary");
        }
        if (geometryFlag(selected, "animationSingleLegAnimation")) {
            animations.put("move.legs", "animation.player.move.legs.single");
            animations.put("swimming.legs", "animation.player.swim.legs.single");
        }
        if (geometryFlag(selected, "animationStationaryLegs")) {
            animations.put("move.legs", "animation.player.move.legs.stationary");
            animations.put("swimming.legs", "animation.player.swim.legs.stationary");
        }
        if (geometryFlag(selected, "animationUpsideDown")) {
            animations.put("humanoid_base_pose", "animation.player.base_pose.upside_down");
            animations.put("look_at_target", "animation.player.look_at_target.inverted");
            animations.put("look_at_target_ui", "animation.player.look_at_target.inverted");
            animations.put("move.legs", "animation.player.move.legs.inverted");
        }
        try {
            return new BedrockClassicOptions(animations, options.rendering());
        } catch (final IllegalArgumentException e) {
            throw new IOException("The assembled classic skin options are invalid", e);
        }
    }

    private static boolean geometryFlag(final JsonObject model, final String name)
            throws IOException {
        if (!model.has(name)) {
            return false;
        }
        if (!model.get(name).isJsonPrimitive() || !model.get(name).getAsJsonPrimitive().isBoolean()) {
            throw new IOException("The skin geometry animation flag must be a boolean");
        }
        return model.get(name).getAsBoolean();
    }

    public JsonObject write() {
        final JsonObject json = new JsonObject();
        if (!this.animations.isEmpty()) {
            final JsonObject aliases = new JsonObject();
            this.animations.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> aliases.addProperty(entry.getKey(), entry.getValue()));
            json.add("animations", aliases);
        }
        this.rendering.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> json.addProperty(entry.getKey(), entry.getValue()));
        return json;
    }

    public String resourcePatch(final String geometryPatch) {
        final JsonObject patch =
                JsonParser.parseString(geometryPatch).getAsJsonObject();
        this.write().entrySet().forEach(entry -> patch.add(entry.getKey(), entry.getValue()));
        return patch.toString();
    }

}
