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

import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

final class BedrockRealmManagementScreen extends BedrockRealmPanelScreen {

    private final BedrockRealmHubService service;
    private final Predicate<String> can;
    private final int slot;
    private final Runnable changed;

    BedrockRealmManagementScreen(
            final BedrockRealmHubService service,
            final int slot,
            final Predicate<String> can,
            final Runnable changed) {
        super("Manage Realm");
        this.service = service;
        this.slot = slot;
        this.can = can;
        this.changed = changed;
    }

    @Override
    protected CompletableFuture<List<Row>> fetch() {
        return CompletableFuture.completedFuture(
                List.of(
                        this.row(
                                "world",
                                "Realm world",
                                "Download, replace, and reset the world",
                                new Control(
                                        "Open",
                                        this.can.test("world:download")
                                                || this.can.test("world:replace")
                                                || this.can.test("world:reset"),
                                        () ->
                                                new BedrockRealmWorldScreen(
                                                                this.service,
                                                                this.slot,
                                                                this.can,
                                                                this.changed)
                                                        .open(this))),
                        this.row(
                                "options",
                                "World settings",
                                "Game mode, difficulty, cheats, game rules, and recipe unlock",
                                new Control(
                                        "Open",
                                        this.can.test("game_settings:view:unclassified"),
                                        () ->
                                                new BedrockRealmOptionsScreen(
                                                                this.service,
                                                                this.can,
                                                                this.changed)
                                                        .open(this))),
                        this.row(
                                "saves",
                                "World saves",
                                "Create, restore, rename, convert, and delete saves",
                                new Control(
                                        "Open",
                                        this.can.test("world:list_backups"),
                                        () ->
                                                new BedrockRealmSavesScreen(
                                                                this.service,
                                                                this.slot,
                                                                this.can,
                                                                this.changed)
                                                        .open(this))),
                        this.row(
                                "links",
                                "Invite links",
                                "Create, enable, disable, expire, copy, and delete links",
                                new Control(
                                        "Open",
                                        this.can.test("invite_links:view"),
                                        () ->
                                                new BedrockRealmLinksScreen(this.service, this.can)
                                                        .open(this))),
                        this.row(
                                "packs",
                                "Realm packs",
                                "Resource and behavior pack order and variants",
                                new Control(
                                        "Open",
                                        this.can.test("packs:view"),
                                        () ->
                                                new BedrockRealmPacksScreen(
                                                                this.service,
                                                                this.slot,
                                                                this.can,
                                                                this.changed)
                                                        .open(this))),
                        this.row(
                                "server",
                                "Server settings",
                                "Player and distance limits, region, and subscription",
                                new Control(
                                        "Open",
                                        this.can.test("settings:view")
                                                || this.can.test("subscription:view"),
                                        () ->
                                                new BedrockRealmServerScreen(
                                                                this.service,
                                                                this.can,
                                                                this.changed)
                                                        .open(this)))));
    }

}
