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

import com.viaversion.viafabricplus.bedrock.features.realms.ClientRealmAccount;
import com.google.gson.JsonObject;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class BedrockRealmWorldScreen extends BedrockRealmPanelScreen {

    private final BedrockRealmHubService service;
    private final int slot;
    private final Predicate<String> can;
    private final Runnable changed;

    BedrockRealmWorldScreen(
            final BedrockRealmHubService service,
            final int slot,
            final Predicate<String> can,
            final Runnable changed) {
        super("Realm world");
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
                                "download",
                                "Download world",
                                "Save a Bedrock world archive to your computer.",
                                new Control(
                                        "Download",
                                        this.can.test("world:download"),
                                        () ->
                                                download(
                                                        this,
                                                        () -> this.service.downloadWorld(this.slot),
                                                        this.slot))),
                        this.row(
                                "replace",
                                "Replace world",
                                "Upload an exported .mcworld archive into this Realm slot.",
                                new Control(
                                        "Replace",
                                        this.can.test("world:replace"),
                                        () -> this.upload())),
                        this.row(
                                "reset",
                                "Reset world",
                                "Generate a new world in the active Realm slot.",
                                new Control(
                                        "Reset",
                                        this.can.test("world:reset"),
                                        () ->
                                                this.confirm(
                                                        "Reset this world?",
                                                        "The active world will be replaced. Save or download it first.",
                                                        this.service::resetWorld,
                                                        this.changed)))));
    }

    private void upload() {
        new BedrockRealmValueScreen(
                        "Replace Realm world",
                        "",
                        "Enter the full path of an exported Bedrock .mcworld file",
                        2048,
                        value -> {
                            try {
                                return Files.isRegularFile(Path.of(value));
                            } catch (final RuntimeException _) {
                                return false;
                            }
                        },
                        value ->
                                this.service
                                        .uploadWorld(this.slot)
                                        .thenCompose(
                                                response ->
                                                        ClientRealmAccount.TRANSFER.upload(
                                                                response, Path.of(value))),
                        () -> {
                            this.changed.run();
                            this.reload();
                        })
                .confirmation(
                        "The world in slot "
                                + this.slot
                                + " will be replaced. Save or download it first.")
                .open(this);
    }

    static void download(
            final BedrockRealmPanelScreen parent,
            final Supplier<CompletableFuture<JsonObject>> request,
            final int slot) {
        final Path directory =
                Minecraft.getInstance().gameDirectory.toPath().resolve("realm-downloads");
        final String initial =
                directory
                        .resolve(
                                "realm-slot-"
                                        + slot
                                        + "-"
                                        + Instant.now().getEpochSecond()
                                        + ".mcworld")
                        .toString();
        new BedrockRealmValueScreen(
                        "Download Realm world",
                        initial,
                        "Enter the full path for the downloaded .mcworld archive",
                        2048,
                        value -> {
                            try {
                                return !value.isBlank() && !Files.exists(Path.of(value));
                            } catch (final RuntimeException _) {
                                return false;
                            }
                        },
                        value ->
                                request.get()
                                        .thenCompose(
                                                response ->
                                                        ClientRealmAccount.TRANSFER.download(
                                                                response, Path.of(value))),
                        () ->
                                BedrockRealmPanelScreen.showToast(
                                        Component.literal("World downloaded")))
                .open(parent);
    }

}
