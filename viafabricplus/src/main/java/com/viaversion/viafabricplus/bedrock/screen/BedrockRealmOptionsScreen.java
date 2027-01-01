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

import static net.pistonmaster.stackanvil.realms.BedrockRealmData.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** Edits typed world settings without dropping the other native game rules. */
final class BedrockRealmOptionsScreen extends BedrockRealmPanelScreen {

    private static final Set<String> OPTIONS =
            Set.of(
                    "slotName",
                    "gameMode",
                    "difficulty",
                    "cheatsAllowed",
                    "forceGameMode",
                    "texturePacksRequired");
    private final BedrockRealmHubService service;
    private final Predicate<String> can;
    private final Runnable changed;
    private JsonObject world;
    private JsonObject options;

    BedrockRealmOptionsScreen(
            final BedrockRealmHubService service,
            final Predicate<String> can,
            final Runnable changed) {
        super("World settings");
        this.service = service;
        this.can = can;
        this.changed = changed;
    }

    @Override
    protected CompletableFuture<List<Row>> fetch() {
        return this.service
                .world()
                .thenApply(
                        world -> {
                            this.world = world;
                            this.options = new JsonObject();
                            for (final JsonElement element : array(world, "slots")) {
                                final JsonObject slot = element.getAsJsonObject();
                                if (number(slot, "slotId") == number(world, "activeSlot")) {
                                    this.options =
                                            JsonParser.parseString(text(slot, "options"))
                                                    .getAsJsonObject();
                                    break;
                                }
                            }
                            final List<Row> rows = new ArrayList<>();
                            this.options.entrySet().stream()
                                    .filter(
                                            entry ->
                                                    OPTIONS.contains(entry.getKey())
                                                            && entry.getValue().isJsonPrimitive())
                                    .sorted(Map.Entry.comparingByKey())
                                    .forEach(
                                            entry ->
                                                    rows.add(
                                                            this.option(
                                                                    entry.getKey(),
                                                                    entry.getValue(),
                                                                    false)));
                            object(this.options, "worldSettings").entrySet().stream()
                                    .filter(
                                            entry ->
                                                    entry.getValue().isJsonObject()
                                                            && entry.getValue()
                                                                    .getAsJsonObject()
                                                                    .has("value"))
                                    .sorted(Map.Entry.comparingByKey())
                                    .forEach(
                                            entry ->
                                                    rows.add(
                                                            this.option(
                                                                    entry.getKey(),
                                                                    entry.getValue()
                                                                            .getAsJsonObject()
                                                                            .get("value"),
                                                                    true)));
                            return List.copyOf(rows);
                        });
    }

    private Row option(final String key, final JsonElement value, final boolean rule) {
        final String label = key.replaceAll("([a-z])([A-Z])", "$1 $2");
        return this.row(
                (rule ? "rule:" : "option:") + key,
                label,
                value.getAsString(),
                new Control(
                        "Change",
                        this.can.test("game_settings:edit"),
                        () -> this.edit(key, value, rule)));
    }

    private void edit(final String key, final JsonElement value, final boolean rule) {
        if (value.getAsJsonPrimitive().isBoolean()) {
            final JsonObject updated = this.options.deepCopy();
            if (rule) {
                object(object(updated, "worldSettings"), key)
                        .addProperty("value", !value.getAsBoolean());
            } else {
                updated.addProperty(key, !value.getAsBoolean());
            }
            this.confirm(
                    "Change " + key + "?",
                    "The active world may restart to apply this setting.",
                    () ->
                            this.service.saveWorldOptions(
                                    text(this.world, "name"), text(this.world, "motd"), updated),
                    this.changed);
        } else {
            final boolean numeric = value.getAsJsonPrimitive().isNumber();
            final int max =
                    key.equals("gameMode")
                            ? 2
                            : key.equals("difficulty")
                                    ? 3
                                    : key.equals("playersSleepingPercentage")
                                            ? 100
                                            : Integer.MAX_VALUE;
            new BedrockRealmValueScreen(
                            key.replaceAll("([a-z])([A-Z])", "$1 $2"),
                            value.getAsString(),
                            numeric ? "Enter a number from 0 to " + max : "Enter a world name",
                            numeric ? 10 : 32,
                            input -> numeric ? integer(input, 0, max) : !input.isBlank(),
                            input -> {
                                final JsonObject updated = this.options.deepCopy();
                                if (rule) {
                                    object(object(updated, "worldSettings"), key)
                                            .addProperty("value", Integer.parseInt(input));
                                } else if (numeric) {
                                    updated.addProperty(key, Integer.parseInt(input));
                                } else {
                                    updated.addProperty(key, input);
                                }
                                return this.service.saveWorldOptions(
                                        text(this.world, "name"),
                                        text(this.world, "motd"),
                                        updated);
                            },
                            () -> {
                                this.changed.run();
                                this.reload();
                            })
                    .open(this);
        }
    }

    static boolean integer(final String input, final int min, final int max) {
        try {
            final int value = Integer.parseInt(input);
            return value >= min && value <= max;
        } catch (final NumberFormatException _) {
            return false;
        }
    }

}
