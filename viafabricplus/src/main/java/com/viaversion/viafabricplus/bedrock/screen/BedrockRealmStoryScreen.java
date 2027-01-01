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

import com.viaversion.viafabricplus.bedrock.features.friends.ClientSocialAccount;
import com.viaversion.viafabricplus.bedrock.screen.impl.realms.BedrockRealmsScreen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockSocialService;
import net.pistonmaster.stackanvil.realms.BedrockRealmData;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;
import net.pistonmaster.stackanvil.realms.BedrockRealmStories;
import com.viaversion.viafabricplus.bedrock.features.realms.BedrockRealmsError;
import com.viaversion.viafabricplus.bedrock.visual.BedrockImageCache;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import com.viaversion.viafabricplus.screen.base.list.VFPListEntry;
import com.viaversion.viafabricplus.screen.base.list.VFPTextEntry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Keeps comment drafts intact when an asynchronous request fails. */
public final class BedrockRealmStoryScreen extends VFPScreen {

    private final BedrockRealmStories.Story story;
    @Nullable
    private final BedrockRealmStories stories;
    private final BedrockAuthManager account;
    private final BedrockRealmHubService realm;
    private final boolean moderate;
    private final Runnable changed;
    @Nullable
    private JsonObject comments;
    private boolean loading;
    private boolean busy;
    private boolean liked;
    private String draft = "";
    private CommentList list;
    private MultiLineEditBox text;
    private Button post;
    private Button like;
    private Button delete;
    private Button report;
    private String continuation = "";
    private final Map<String, String> names = new HashMap<>();
    private final Set<String> requestedNames = new HashSet<>();

    public BedrockRealmStoryScreen(
            final BedrockRealmStories.Story story,
            final @Nullable BedrockRealmStories stories,
            final BedrockAuthManager account,
            final BedrockRealmHubService realm,
            final boolean moderate,
            final Runnable changed) {
        super(Component.literal("Story comments"), true);
        this.story = story;
        this.stories = stories;
        this.account = account;
        this.realm = realm;
        this.moderate = moderate;
        this.changed = changed;
        this.liked = story.liked();
    }

    @Override
    protected void init() {
        final int width = Math.min(560, this.width - 24);
        this.list =
                this.addRenderableWidget(
                        new CommentList(this.minecraft, this.width, this.height, 135, 128, 46));
        this.text =
                this.addRenderableWidget(
                        MultiLineEditBox.builder()
                                .setX((this.width - width) / 2)
                                .setY(this.height - 119)
                                .setPlaceholder(Component.literal("Write a comment..."))
                                .build(this.font, width, 44, Component.literal("Comment")));
        this.text.setCharacterLimit(350);
        this.text.setLineLimit(10);
        this.text.setValue(this.draft);
        this.text.setValueListener(value -> this.draft = value);
        this.post = Button.builder(Component.literal("Post comment"), _ -> this.post()).build();
        this.like = Button.builder(Component.literal("Like"), _ -> this.like()).build();
        this.delete = Button.builder(Component.literal("Delete story"), _ -> this.delete()).build();
        this.report = Button.builder(Component.literal("Manage"), _ -> this.manage()).build();
        this.delete.setVisible(false);
        this.addFooter(this.like, this.post, this.delete, this.report);
        this.populate();
        super.init();
        if (this.comments == null && !this.loading) {
            this.load();
        }
    }

    @Override
    public void tick() {
        super.tick();
        final boolean connected = this.stories != null && !this.story.root().isBlank();
        this.report.active = connected && !this.busy;
        this.post.active = connected && !this.busy && !this.draft.isBlank();
        this.like.active = connected && !this.busy;
        this.like.setMessage(Component.literal(this.liked ? "Unlike" : "Like"));
        final var profile = this.account.getXboxUserProfile().getCached();
        this.delete.setVisible(
                this.moderate || profile != null && profile.getId().equals(this.story.authorId()));
        this.delete.active = !this.busy && this.delete.isVisible();
        this.text.active = connected && !this.busy;
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        super.renderTitle(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 32, -1);
        final int left = (this.width - Math.min(560, this.width - 24)) / 2;
        graphics.text(this.font, this.story.author(), left, 57, -1);
        final int bodyX = this.story.image().isBlank() ? left : left + 88;
        if (!this.story.image().isBlank()) {
            BedrockImageCache.drawRemote(graphics, this.story.image(), left, 72, 80, 45);
        }
        final String body =
                this.story.body().isBlank() && this.story.event() != null
                        ? string(this.story.event(), "eventName")
                        : this.story.body();
        int y = 72;
        for (final var line : this.font.split(Component.literal(body), this.width - bodyX - left)) {
            if (y > 117) {
                break;
            }
            graphics.text(this.font, line, bodyX, y, -1);
            y += 10;
        }
    }

    private void load() {
        if (this.loading || this.stories == null || this.story.root().isBlank()) {
            return;
        }
        this.loading = true;
        this.populate();
        this.stories
                .comments(this.story.root())
                .whenComplete(
                        (result, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    this.loading = false;
                                                    if (error != null) {
                                                        showToast(
                                                                BedrockRealmsError.describe(error));
                                                    } else {
                                                        this.comments = result;
                                                        this.continuation =
                                                                string(result, "continuationToken");
                                                        this.loadNames();
                                                    }
                                                    this.populate();
                                                }));
        this.stories
                .markRead(this.story.root())
                .thenRunAsync(BedrockRealmsScreen::invalidateUnread, Minecraft.getInstance())
                .exceptionally(_ -> null);
    }

    private void loadNames() {
        if (this.comments == null) {
            return;
        }
        final List<String> ids =
                BedrockRealmData.array(this.comments, "comments").asList().stream()
                        .filter(JsonElement::isJsonObject)
                        .map(JsonElement::getAsJsonObject)
                        .map(comment -> string(comment, "xuid"))
                        .filter(
                                id ->
                                        id.matches("[0-9]{1,20}")
                                                && !this.requestedNames.contains(id))
                        .distinct()
                        .toList();
        this.requestedNames.addAll(ids);
        for (int offset = 0; offset < ids.size(); offset += 100) {
            final List<String> batch =
                    List.copyOf(ids.subList(offset, Math.min(ids.size(), offset + 100)));
            BedrockSocialService.profiles(new ClientSocialAccount(this.account), batch)
                    .whenComplete(
                            (profiles, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (error == null) {
                                                            for (final var profile : profiles) {
                                                                this.names.put(
                                                                        profile.xuid(),
                                                                        profile.gamertag());
                                                            }
                                                            this.populate();
                                                        } else {
                                                            this.requestedNames.removeAll(batch);
                                                        }
                                                    }));
        }
    }

    private void populate() {
        if (this.list == null) {
            return;
        }
        this.list.reset();
        if (this.comments == null) {
            this.list.append(
                    new VFPTextEntry(
                            Component.literal(
                                    this.loading
                                            ? "Loading comments..."
                                            : this.story.root().isBlank()
                                                    ? "Load more stories in the feed to retrieve this event's comments."
                                                    : "Select Refresh to retry.")));
        } else if (this.comments.has("comments") && this.comments.get("comments").isJsonArray()) {
            if (this.comments.getAsJsonArray("comments").isEmpty()) {
                this.list.append(new VFPTextEntry(Component.literal("No comments yet.")));
            }
            for (final JsonElement element : this.comments.getAsJsonArray("comments")) {
                if (!element.isJsonObject()) {
                    continue;
                }
                final JsonObject comment = element.getAsJsonObject();
                this.list.append(new CommentEntry(comment));
            }
        }
    }

    private void manage() {
        new StoryActions().open(this);
    }

    private void openComment(final JsonObject comment) {
        new BedrockRealmCommentScreen(
                        this.stories,
                        this.story.root(),
                        comment,
                        this.account,
                        this.moderate,
                        this::load)
                .open(this);
    }

    private void post() {
        final var profile = this.account.getXboxUserProfile().getCached();
        if (this.stories == null || profile == null || this.busy || this.draft.isBlank()) {
            return;
        }
        this.mutate(
                this.stories.comment(this.story.root(), profile.getId(), this.draft),
                () -> {
                    this.draft = "";
                    this.text.setValue("");
                    this.load();
                });
    }

    private void like() {
        if (this.stories == null || this.busy) {
            return;
        }
        final boolean next = !this.liked;
        this.mutate(this.stories.like(this.story.root(), next), () -> this.liked = next);
    }

    private void delete() {
        if (!this.delete.isVisible() || this.busy) {
            return;
        }
        this.minecraft.gui.setScreen(
                new ConfirmScreen(
                        confirmed -> {
                            this.minecraft.gui.setScreen(this);
                            if (confirmed) {
                                this.mutate(
                                        this.stories != null && !this.story.root().isBlank()
                                                ? this.stories.deleteStory(this.story.root())
                                                : this.realm.deleteStory(this.story.id()),
                                        () -> {
                                            this.changed.run();
                                            this.onClose();
                                        });
                            }
                        },
                        Component.literal("Delete this story?"),
                        Component.literal("The story and its comments will be removed.")));
    }

    private void mutate(final CompletableFuture<JsonObject> operation, final Runnable success) {
        this.busy = true;
        operation.whenComplete(
                (_, error) ->
                        Minecraft.getInstance()
                                .execute(
                                        () -> {
                                            this.busy = false;
                                            if (error != null) {
                                                showToast(BedrockRealmsError.describe(error));
                                            } else {
                                                success.run();
                                            }
                                        }));
    }

    private static String string(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private final class StoryActions extends BedrockRealmPanelScreen {
        StoryActions() {
            super("Story actions");
        }

        @Override
        protected CompletableFuture<List<Row>> fetch() {
            return CompletableFuture.completedFuture(
                    List.of(
                            this.row(
                                    "report",
                                    "Report story",
                                    "Send a report to the Realm owner or Xbox moderators",
                                    new Control(
                                            "Report",
                                            true,
                                            () ->
                                                    new BedrockRealmReportScreen(
                                                                    BedrockRealmStoryScreen.this
                                                                            .stories,
                                                                    BedrockRealmStoryScreen.this
                                                                            .story.root(),
                                                                    BedrockRealmStoryScreen.this
                                                                            .story.authorId(),
                                                                    "")
                                                            .open(this))),
                            this.row(
                                    "more",
                                    "More comments",
                                    BedrockRealmStoryScreen.this.continuation.isBlank()
                                            ? "All comments loaded"
                                            : "Load the next page",
                                    new Control(
                                            "Load more",
                                            !BedrockRealmStoryScreen.this.continuation.isBlank(),
                                            () ->
                                                    this.mutate(
                                                            () ->
                                                                    BedrockRealmStoryScreen.this
                                                                            .stories
                                                                            .comments(
                                                                                    BedrockRealmStoryScreen
                                                                                            .this
                                                                                            .story
                                                                                            .root(),
                                                                                    BedrockRealmStoryScreen
                                                                                            .this
                                                                                            .continuation)
                                                                            .thenAccept(
                                                                                    response ->
                                                                                            Minecraft
                                                                                                    .getInstance()
                                                                                                    .execute(
                                                                                                            () -> {
                                                                                                                BedrockRealmStoryScreen
                                                                                                                        .this
                                                                                                                        .comments
                                                                                                                        .getAsJsonArray(
                                                                                                                                "comments")
                                                                                                                        .addAll(
                                                                                                                                BedrockRealmData
                                                                                                                                        .array(
                                                                                                                                                response,
                                                                                                                                                "comments"));
                                                                                                                BedrockRealmStoryScreen
                                                                                                                                .this
                                                                                                                                .continuation =
                                                                                                                        string(
                                                                                                                                response,
                                                                                                                                "continuationToken");
                                                                                                                BedrockRealmStoryScreen
                                                                                                                        .this
                                                                                                                        .loadNames();
                                                                                                                BedrockRealmStoryScreen
                                                                                                                        .this
                                                                                                                        .populate();
                                                                                                            })),
                                                            this::onClose))),
                            this.row(
                                    "image",
                                    "Screenshot",
                                    "View the full screenshot",
                                    new Control(
                                            "View image",
                                            !BedrockRealmStoryScreen.this.story.image().isBlank(),
                                            () ->
                                                    new BedrockRealmImageScreen(
                                                                    BedrockRealmStoryScreen.this
                                                                            .story.image())
                                                            .open(this))),
                            this.row(
                                    "refresh",
                                    "Refresh comments",
                                    "Check for new comments",
                                    new Control(
                                            "Refresh",
                                            true,
                                            () -> {
                                                this.onClose();
                                                BedrockRealmStoryScreen.this.load();
                                            }))));
        }
    }

    private final class CommentEntry extends VFPListEntry {
        private final JsonObject comment;

        CommentEntry(final JsonObject comment) {
            this.comment = comment;
        }

        @Override
        @NonNull
        public Component getNarration() {
            return Component.literal(
                    BedrockRealmStoryScreen.this.names.getOrDefault(
                                    string(this.comment, "xuid"), "Player")
                            + ": "
                            + string(this.comment, "text"));
        }

        @Override
        public void mappedRender(
                final GuiGraphicsExtractor graphics, final int width, final int height) {
            int y = 4;
            for (final var line
                    : Minecraft.getInstance().font.split(this.getNarration(), width - 8)) {
                if (y + 10 > height) {
                    break;
                }
                graphics.text(Minecraft.getInstance().font, line, 4, y, -1);
                y += 10;
            }
        }
    }

    private final class CommentList extends ActionList {
        private CommentList(
                final Minecraft minecraft,
                final int width,
                final int height,
                final int top,
                final int bottom,
                final int rowHeight) {
            super(minecraft, width, height, top, bottom, rowHeight);
        }

        void reset() {
            this.clearEntries();
        }

        void append(final VFPListEntry entry) {
            this.addEntry(entry);
        }

        @Override
        public int getRowWidth() {
            return Math.min(560, this.width - 24);
        }

        @Override
        protected boolean activate(final VFPListEntry entry) {
            if (entry instanceof CommentEntry comment) {
                BedrockRealmStoryScreen.this.openComment(comment.comment);
                return true;
            }
            return false;
        }
    }

}
