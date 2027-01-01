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
import com.mojang.blaze3d.Blaze3D;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

final class BedrockRealmServerScreen extends BedrockRealmPanelScreen {

    private final BedrockRealmHubService service;
    private final Predicate<String> can;
    private final Runnable changed;

    BedrockRealmServerScreen(
            final BedrockRealmHubService service,
            final Predicate<String> can,
            final Runnable changed) {
        super("Server settings");
        this.service = service;
        this.can = can;
        this.changed = changed;
        this.global(
                new Control(
                        "Region settings",
                        this.can.test("settings"),
                        () -> new RegionScreen().open(this)));
    }

    @Override
    protected CompletableFuture<List<Row>> fetch() {
        return this.service
                .serverSettings()
                .thenApply(
                        response -> {
                            final JsonObject settings = result(response);
                            final List<Row> rows = new ArrayList<>();
                            for (final String key
                                    : List.of("playerCount", "renderDistance", "simDistance")) {
                                final JsonObject value = object(settings, key);
                                if (value.isEmpty()) {
                                    continue;
                                }
                                final String setting =
                                        key.equals("playerCount") ? "maxPlayers" : key;
                                final long current =
                                        value.get("current") != null
                                                        && !value.get("current").isJsonNull()
                                                ? number(value, "current")
                                                : number(value, "defaultValue");
                                final int min = (int) number(value, "min");
                                final int max = (int) number(value, "max");
                                final String label =
                                        key.equals("playerCount")
                                                ? "Player limit"
                                                : key.equals("renderDistance")
                                                        ? "Render distance"
                                                        : "Simulation distance";
                                rows.add(
                                        this.row(
                                                key,
                                                label,
                                                Long.toString(current),
                                                new Control(
                                                        "Change",
                                                        this.can.test("settings"),
                                                        () ->
                                                                new BedrockRealmValueScreen(
                                                                                label,
                                                                                Long.toString(
                                                                                        current),
                                                                                "Enter a value from "
                                                                                        + min
                                                                                        + " to "
                                                                                        + max,
                                                                                4,
                                                                                input ->
                                                                                        BedrockRealmOptionsScreen
                                                                                                .integer(
                                                                                                        input,
                                                                                                        min,
                                                                                                        max),
                                                                                input ->
                                                                                        this.service
                                                                                                .setServerLimit(
                                                                                                        setting,
                                                                                                        Integer
                                                                                                                .parseInt(
                                                                                                                        input)),
                                                                                () -> {
                                                                                    this.changed
                                                                                            .run();
                                                                                    this.reload();
                                                                                })
                                                                        .open(this))));
                            }
                            rows.add(
                                    this.row(
                                            "subscription",
                                            "Subscription",
                                            text(settings, "tier"),
                                            new Control(
                                                    "View subscription",
                                                    this.can.test("subscription:view"),
                                                    () -> new SubscriptionScreen().open(this))));
                            return List.copyOf(rows);
                        });
    }

    private final class SubscriptionScreen extends BedrockRealmPanelScreen {
        SubscriptionScreen() {
            super("Realm subscription");
            this.global(
                    new Control(
                            "Manage Microsoft subscriptions",
                            BedrockRealmServerScreen.this.can.test("subscription"),
                            () ->
                                    Blaze3D.openUri(
                                            URI.create("https://account.microsoft.com/services"))));
        }

        @Override
        protected CompletableFuture<List<Row>> fetch() {
            return BedrockRealmServerScreen.this
                    .service
                    .subscription()
                    .thenApply(
                            response -> {
                                final List<Row> rows = new ArrayList<>();
                                final JsonObject subscription = result(response);
                                for (final String key
                                        : List.of(
                                                "type",
                                                "startDate",
                                                "daysLeft",
                                                "expirationDate",
                                                "autoRenew",
                                                "expired")) {
                                    if (subscription.has(key)
                                            && subscription.get(key).isJsonPrimitive()) {
                                        rows.add(
                                                this.row(
                                                        key,
                                                        key.replaceAll("([a-z])([A-Z])", "$1 $2"),
                                                        text(subscription, key)));
                                    }
                                }
                                return List.copyOf(rows);
                            });
        }
    }

    private final class RegionScreen extends BedrockRealmPanelScreen {
        RegionScreen() {
            super("Realm region");
        }

        @Override
        protected CompletableFuture<List<Row>> fetch() {
            return BedrockRealmServerScreen.this
                    .service
                    .regions()
                    .thenApply(
                            response -> {
                                final List<Row> rows = new ArrayList<>();
                                rows.add(
                                        this.row(
                                                "automatic",
                                                "Automatic region",
                                                "Choose a region automatically.",
                                                new Control(
                                                        "Select", true, () -> this.choose("", 0))));
                                rows.add(
                                        this.row(
                                                "owner",
                                                "Closest to owner",
                                                "Choose a region near the Realm owner.",
                                                new Control(
                                                        "Select", true, () -> this.choose("", 1))));
                                for (final JsonElement element
                                        : array(response, "regionDataList")) {
                                    if (!element.isJsonObject()) {
                                        continue;
                                    }
                                    final JsonObject region = element.getAsJsonObject();
                                    final String name = text(region, "regionName");
                                    if (name.isBlank()) {
                                        continue;
                                    }
                                    rows.add(
                                            this.row(
                                                    name,
                                                    name,
                                                    "Service quality: "
                                                            + text(region, "serviceQuality"),
                                                    new Control(
                                                            "Select",
                                                            true,
                                                            () -> this.choose(name, 2))));
                                }
                                return List.copyOf(rows);
                            });
        }

        private void choose(final String region, final int preference) {
            final JsonObject value = new JsonObject();
            value.addProperty("regionSelectionPreference", preference);
            value.addProperty("preferredRegion", region);
            this.confirm(
                    "Change Realm region?",
                    "The Realm may restart to apply this region.",
                    () -> BedrockRealmServerScreen.this.service.saveRegion(value),
                    BedrockRealmServerScreen.this.changed);
        }
    }

}
