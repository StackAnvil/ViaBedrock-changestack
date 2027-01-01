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
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

final class BedrockRealmLinksScreen extends BedrockRealmPanelScreen {

    private final BedrockRealmHubService service;
    private final Predicate<String> can;

    BedrockRealmLinksScreen(final BedrockRealmHubService service, final Predicate<String> can) {
        super("Invite links");
        this.service = service;
        this.can = can;
        this.global(
                new Control(
                        "Create invite link",
                        can.test("invite_links:create"),
                        () -> this.expiry(null)));
    }

    @Override
    protected CompletableFuture<List<Row>> fetch() {
        return this.service
                .inviteLinks()
                .thenApply(
                        response -> {
                            final List<Row> rows = new ArrayList<>();
                            for (final JsonElement element : array(response, "result")) {
                                if (!element.isJsonObject()) {
                                    continue;
                                }
                                final JsonObject link = element.getAsJsonObject();
                                final String id = text(link, "linkId");
                                if (id.isBlank()) {
                                    continue;
                                }
                                rows.add(
                                        this.row(
                                                id,
                                                bool(link, "enabled")
                                                        ? "Enabled invite link"
                                                        : "Disabled invite link",
                                                text(link, "url"),
                                                new Control(
                                                        "Copy link",
                                                        !text(link, "url").isBlank(),
                                                        () ->
                                                                this.minecraft.keyboardHandler
                                                                        .setClipboard(
                                                                                text(link, "url"))),
                                                new Control(
                                                        bool(link, "enabled")
                                                                ? "Disable"
                                                                : "Enable",
                                                        this.can.test("invite_links:update"),
                                                        () ->
                                                                this.mutate(
                                                                        () ->
                                                                                this.service
                                                                                        .updateInviteLink(
                                                                                                id,
                                                                                                !bool(
                                                                                                        link,
                                                                                                        "enabled"),
                                                                                                number(
                                                                                                        link,
                                                                                                        "expirationDate")),
                                                                        () -> {
                                                                        })),
                                                new Control(
                                                        "Manage",
                                                        this.can.test("invite_links:update")
                                                                || this.can.test(
                                                                        "invite_links:delete"),
                                                        () -> new LinkScreen(link).open(this))));
                            }
                            return List.copyOf(rows);
                        });
    }

    private void expiry(final JsonObject link) {
        final long expires =
                link == null
                        ? Instant.now().plusSeconds(7 * 24 * 60 * 60).toEpochMilli()
                        : number(link, "expirationDate");
        new BedrockRealmValueScreen(
                        link == null ? "Create invite link" : "Invite link expiry",
                        expires > 0 ? Instant.ofEpochMilli(expires).toString() : "",
                        "Enter an ISO date and time, or leave blank for no expiry",
                        32,
                        input -> {
                            try {
                                return input.isBlank()
                                        || Instant.parse(input).isAfter(Instant.now());
                            } catch (final RuntimeException _) {
                                return false;
                            }
                        },
                        input -> {
                            final long expiry =
                                    input.isBlank() ? 0 : Instant.parse(input).toEpochMilli();
                            return link == null
                                    ? this.service.createInviteLink(expiry)
                                    : this.service.updateInviteLink(
                                            text(link, "linkId"), bool(link, "enabled"), expiry);
                        },
                        this::reload)
                .open(this);
    }

    private final class LinkScreen extends BedrockRealmPanelScreen {
        private final JsonObject link;

        LinkScreen(final JsonObject link) {
            super("Manage invite link");
            this.link = link.deepCopy();
        }

        @Override
        protected CompletableFuture<List<Row>> fetch() {
            return CompletableFuture.completedFuture(
                    List.of(
                            this.row(
                                    "expiry",
                                    "Expiry",
                                    number(this.link, "expirationDate") > 0
                                            ? Instant.ofEpochMilli(
                                                            number(this.link, "expirationDate"))
                                                    .toString()
                                            : "No expiry",
                                    new Control(
                                            "Change expiry",
                                            BedrockRealmLinksScreen.this.can.test(
                                                    "invite_links:update"),
                                            () -> BedrockRealmLinksScreen.this.expiry(this.link))),
                            this.row(
                                    "delete",
                                    "Delete link",
                                    "Players will no longer be able to join with this link.",
                                    new Control(
                                            "Delete",
                                            BedrockRealmLinksScreen.this.can.test(
                                                    "invite_links:delete"),
                                            () ->
                                                    this.confirm(
                                                            "Delete this invite link?",
                                                            "This link will stop working permanently.",
                                                            () ->
                                                                    BedrockRealmLinksScreen.this
                                                                            .service
                                                                            .deleteInviteLink(
                                                                                    text(
                                                                                            this
                                                                                                    .link,
                                                                                            "linkId")),
                                                            () -> {
                                                                this.onClose();
                                                                BedrockRealmLinksScreen.this
                                                                        .reload();
                                                            })))));
        }
    }

}
