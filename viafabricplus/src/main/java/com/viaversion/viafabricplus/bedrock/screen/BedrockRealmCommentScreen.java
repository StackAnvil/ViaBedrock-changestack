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

import com.google.gson.JsonObject;
import net.pistonmaster.stackanvil.realms.BedrockRealmStories;

import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import java.util.List;
import java.util.concurrent.CompletableFuture;

final class BedrockRealmCommentScreen extends BedrockRealmPanelScreen {

    private final BedrockRealmStories stories;
    private final String root;
    private final JsonObject comment;
    private final BedrockAuthManager account;
    private final boolean moderate;
    private final Runnable changed;

    BedrockRealmCommentScreen(
            final BedrockRealmStories stories,
            final String root,
            final JsonObject comment,
            final BedrockAuthManager account,
            final boolean moderate,
            final Runnable changed) {
        super("Comment actions");
        this.stories = stories;
        this.root = root;
        this.comment = comment;
        this.account = account;
        this.moderate = moderate;
        this.changed = changed;
    }

    @Override
    protected CompletableFuture<List<Row>> fetch() {
        final var profile = this.account.getXboxUserProfile().getCached();
        final String author = text(this.comment, "xuid");
        final String id = text(this.comment, "id");
        return CompletableFuture.completedFuture(
                List.of(
                        this.row(
                                "like",
                                "Comment likes",
                                Long.toString(number(this.comment, "likeCount")),
                                new Control(
                                        bool(this.comment, "hasLiked") ? "Unlike" : "Like",
                                        !id.isBlank() && this.comment.has("hasLiked"),
                                        () ->
                                                this.mutate(
                                                        () ->
                                                                this.stories.likeComment(
                                                                        this.root,
                                                                        id,
                                                                        !bool(
                                                                                this.comment,
                                                                                "hasLiked")),
                                                        () -> {
                                                            this.changed.run();
                                                            this.onClose();
                                                        }))),
                        this.row(
                                "report",
                                "Report comment",
                                text(this.comment, "text"),
                                new Control(
                                        "Report",
                                        !id.isBlank(),
                                        () ->
                                                new BedrockRealmReportScreen(
                                                                this.stories, this.root, author, id)
                                                        .open(this))),
                        this.row(
                                "delete",
                                "Delete comment",
                                "This comment will be permanently removed.",
                                new Control(
                                        "Delete",
                                        !id.isBlank()
                                                && (this.moderate
                                                        || profile != null
                                                                && profile.getId().equals(author)),
                                        () ->
                                                this.confirm(
                                                        "Delete this comment?",
                                                        "This comment will be permanently removed.",
                                                        () ->
                                                                this.stories.deleteComment(
                                                                        this.root, id),
                                                        () -> {
                                                            this.changed.run();
                                                            this.onClose();
                                                        })))));
    }

}
