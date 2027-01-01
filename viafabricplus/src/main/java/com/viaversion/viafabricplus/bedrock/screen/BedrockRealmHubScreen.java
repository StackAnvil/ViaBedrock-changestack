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
import com.viaversion.viafabricplus.bedrock.features.realms.ClientRealmAccount;
import com.viaversion.viafabricplus.bedrock.screen.RealmMembers.MemberFilter;
import com.viaversion.viafabricplus.bedrock.screen.RealmMembers.MemberSort;
import com.viaversion.viafabricplus.bedrock.screen.impl.realms.BedrockRealmsScreen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockSocialService;
import net.pistonmaster.stackanvil.realms.BedrockRealmData;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;
import net.pistonmaster.stackanvil.realms.BedrockRealmPermissions;
import net.pistonmaster.stackanvil.realms.BedrockRealmStories;
import com.viaversion.viafabricplus.bedrock.features.realms.BedrockRealmsError;
import net.pistonmaster.stackanvil.realms.BedrockRelativeTime;
import com.viaversion.viafabricplus.bedrock.visual.BedrockEventImages;
import com.viaversion.viafabricplus.bedrock.visual.BedrockImageCache;
import com.viaversion.viafabricplus.bedrock.visual.BedrockPlayerImages;
import com.viaversion.viafabricplus.bedrock.visual.BedrockRealmImages;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import com.viaversion.viafabricplus.screen.base.list.VFPListEntry;
import com.viaversion.viafabricplus.screen.base.list.VFPTextEntry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.extra.realms.model.RealmsServer;

import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/** Community, Timeline, World, and Settings for one Bedrock Realm. */
public final class BedrockRealmHubScreen extends VFPScreen {

    private static final int TAB_Y = 48;
    private static final int SUBTAB_Y = 71;
    private static final int LIST_Y = 95;
    private static final int ROW_WIDTH = 620;
    private static final int SECONDARY = 0xFFC9C9C9;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d");

    private final RealmsServer realm;
    private final BedrockAuthManager account;
    private final BedrockRealmHubService service;
    private String defaultPermission;
    private final Map<String, String> names = new HashMap<>();
    private final Set<String> pendingNames = new HashSet<>();
    private final Set<String> resolvedProfiles = new HashSet<>();
    private Tab tab = Tab.COMMUNITY;
    private Community community = Community.STORIES;
    private World worldTab = World.OVERVIEW;
    private Settings settingsTab = Settings.HUB;
    @Nullable
    private JsonObject world;
    @Nullable
    private JsonObject storySettings;
    @Nullable
    private JsonObject events;
    @Nullable
    private JsonObject activity;
    @Nullable
    private JsonObject blocked;
    private boolean blockedLoading;
    private final Map<String, Boolean> onlineMembers = new HashMap<>();
    @Nullable
    private JsonObject backups;
    @Nullable
    private BedrockRealmStories stories;
    private final JsonArray clubPosts = new JsonArray();
    private List<BedrockRealmStories.Story> feed = List.of();
    private final Set<String> viewedStories = new HashSet<>();
    private String clubContinuation = "";
    private String eventContinuation = "";
    private boolean clubLoading;
    private boolean clubLoaded;
    private boolean moreEvents = true;
    @Nullable
    private JsonObject adminLog;
    private boolean adminLogLoading;
    private JsonArray roleDefinitions = new JsonArray();
    private JsonArray roleAssignments = new JsonArray();
    private long permissionRevision;
    private boolean permissionsLoading;
    private boolean permissionsLoaded;
    private boolean worldLoading;
    private boolean storiesLoading;
    private boolean activityLoading;
    private boolean backupsLoading;
    private boolean settingsLoading;
    private boolean busy;
    private boolean showOptedOut;
    private int weekOffset;
    private String memberQuery = "";
    private MemberFilter memberFilter = MemberFilter.ALL;
    private MemberSort memberSort = MemberSort.RECENT;
    private BedrockRealmPermissions permissions = new BedrockRealmPermissions(false, Set.of());
    private HubList list;
    private Button primaryButton;
    private Button secondaryButton;
    private Button removeButton;
    private Button refreshButton;

    public BedrockRealmHubScreen(final RealmsServer realm, final BedrockAuthManager account) {
        super(Component.literal(realm.getNameOr("Realm") + " Hub"), true);
        this.realm = realm;
        this.account = account;
        this.service = new BedrockRealmHubService(new ClientRealmAccount(account), realm.getId());
        this.defaultPermission = string(realm.getRawResponse(), "defaultPermission");
    }

    @Override
    protected void init() {
        final int tabWidth = Math.min(128, (this.width - 20) / 4);
        final int tabX = (this.width - tabWidth * 4) / 2;
        for (final Tab choice : Tab.values()) {
            final Button button =
                    Button.builder(
                                    Component.literal(label(choice)),
                                    _ -> {
                                        this.tab = choice;
                                        this.rebuildWidgets();
                                        this.loadCurrent();
                                    })
                            .pos(tabX + choice.ordinal() * tabWidth, TAB_Y)
                            .size(tabWidth, 20)
                            .build();
            button.active = choice != this.tab;
            this.addRenderableWidget(button);
        }
        if (this.tab == Tab.COMMUNITY) {
            this.addSubtabs(
                    Community.values().length,
                    choice -> label(Community.values()[choice]),
                    choice -> {
                        this.community = Community.values()[choice];
                        this.rebuildWidgets();
                        this.loadCurrent();
                    },
                    this.community.ordinal());
        } else if (this.tab == Tab.SETTINGS) {
            this.addSubtabs(
                    Settings.values().length,
                    choice -> label(Settings.values()[choice]),
                    choice -> {
                        this.settingsTab = Settings.values()[choice];
                        this.rebuildWidgets();
                    },
                    this.settingsTab.ordinal());
        } else if (this.tab == Tab.WORLD) {
            this.addSubtabs(
                    World.values().length,
                    choice -> label(World.values()[choice]),
                    choice -> {
                        this.worldTab = World.values()[choice];
                        this.rebuildWidgets();
                    },
                    this.worldTab.ordinal());
        } else if (this.tab == Tab.TIMELINE) {
            this.addRenderableWidget(
                    Button.builder(
                                    Component.literal("<"),
                                    _ -> {
                                        this.weekOffset = Math.min(4, this.weekOffset + 1);
                                        this.rebuildWidgets();
                                    })
                            .pos(this.width / 2 - 128, SUBTAB_Y)
                            .size(28, 20)
                            .build());
            this.addRenderableWidget(
                                    Button.builder(
                                                    Component.literal("Week of " + this.firstDay()),
                                                    _ -> {
                                                    })
                                            .pos(this.width / 2 - 96, SUBTAB_Y)
                                            .size(192, 20)
                                            .build())
                            .active =
                    false;
            final Button next =
                    Button.builder(
                                    Component.literal(">"),
                                    _ -> {
                                        this.weekOffset = Math.max(0, this.weekOffset - 1);
                                        this.rebuildWidgets();
                                    })
                            .pos(this.width / 2 + 100, SUBTAB_Y)
                            .size(28, 20)
                            .build();
            next.active = this.weekOffset > 0;
            this.addRenderableWidget(next);
        }
        if (this.tab == Tab.COMMUNITY && this.community == Community.MEMBERS) {
            final int controlsWidth = Math.min(560, this.width - 24);
            final int left = (this.width - controlsWidth) / 2;
            final int filterWidth = controlsWidth * 27 / 100;
            final int sortWidth = controlsWidth * 32 / 100;
            this.addRenderableWidget(
                    Button.builder(
                                    Component.literal(
                                            "Filter: "
                                                    + this.memberFilter.name().replace('_', ' ')),
                                    _ -> {
                                        this.memberFilter =
                                                MemberFilter.values()[
                                                        (this.memberFilter.ordinal() + 1)
                                                                % MemberFilter.values().length];
                                        this.rebuildWidgets();
                                    })
                            .pos(left, 95)
                            .size(filterWidth, 20)
                            .build());
            this.addRenderableWidget(
                    Button.builder(
                                    Component.literal(
                                            "Sort: " + this.memberSort.name().replace('_', ' ')),
                                    _ -> {
                                        this.memberSort =
                                                MemberSort.values()[
                                                        (this.memberSort.ordinal() + 1)
                                                                % MemberSort.values().length];
                                        this.rebuildWidgets();
                                    })
                            .pos(left + filterWidth + 4, 95)
                            .size(sortWidth, 20)
                            .build());
            final EditBox search =
                    this.addRenderableWidget(
                            new EditBox(
                                    this.font,
                                    left + filterWidth + sortWidth + 8,
                                    95,
                                    controlsWidth - filterWidth - sortWidth - 8,
                                    20,
                                    Component.literal("Search members")));
            search.setHint(Component.literal("Search members"));
            search.setValue(this.memberQuery);
            search.setResponder(
                    value -> {
                        this.memberQuery = value.trim();
                        this.populate();
                    });
        }

        this.list =
                this.addRenderableWidget(
                        new HubList(
                                this.minecraft,
                                this.width,
                                this.height,
                                this.tab == Tab.COMMUNITY && this.community == Community.MEMBERS
                                        ? 120
                                        : LIST_Y,
                                FOOTER_HEIGHT,
                                this.tab == Tab.TIMELINE
                                        ? 30
                                        : this.tab == Tab.COMMUNITY
                                                        && this.community == Community.STORIES
                                                ? 48
                                                : 37));
        this.primaryButton = Button.builder(Component.literal(""), _ -> this.primary()).build();
        this.secondaryButton = Button.builder(Component.literal(""), _ -> this.secondary()).build();
        this.removeButton = Button.builder(Component.empty(), _ -> this.extra()).build();
        this.refreshButton =
                Button.builder(Component.literal("Refresh"), _ -> this.refresh()).build();
        this.addFooter(
                this.primaryButton, this.secondaryButton, this.removeButton, this.refreshButton);
        this.populate();
        super.init();
        this.loadCurrent();
    }

    @Override
    public void tick() {
        super.tick();
        final HubEntry selected = this.selected();
        this.primaryButton.setVisible(
                this.tab != Tab.COMMUNITY || this.community != Community.ADMIN_LOG);
        this.removeButton.setVisible(
                this.tab == Tab.COMMUNITY && this.community != Community.ADMIN_LOG
                        || this.tab == Tab.WORLD
                        || this.tab == Tab.SETTINGS && this.settingsTab == Settings.SERVER);
        this.removeButton.setMessage(
                Component.literal(
                        this.tab == Tab.COMMUNITY
                                ? this.community == Community.STORIES ? "Add story" : "Invite links"
                                : "Manage Realm"));
        this.primaryButton.setMessage(
                Component.literal(
                    switch (this.tab) {
                        case COMMUNITY ->
                            this.community == Community.STORIES
                                            ? "Open story"
                                            : "Member profile";
                        case TIMELINE -> "Opt in or out";
                        case WORLD ->
                            this.worldTab == World.BACKUPS
                                            ? "Restore backup"
                                            : selected != null && selected.kind.equals("option")
                                                    ? "Change world option"
                                                    : "Activate slot";
                        case SETTINGS ->
                            this.settingsTab == Settings.SERVER
                                            ? selected != null
                                                            && selected.kind.equals(
                                                                    "default-permission")
                                                    ? "Change default permission"
                                                    : "Edit Realm info"
                                            : "Change setting";
                    }));
        this.secondaryButton.setMessage(
                Component.literal(
                    switch (this.tab) {
                        case COMMUNITY ->
                            this.community == Community.STORIES
                                            ? "Load more"
                                            : "Invite player";
                        case TIMELINE ->
                            this.showOptedOut ? "Show activity" : "Opted-out members";
                        case WORLD, SETTINGS ->
                            this.world != null && "OPEN".equals(string(this.world, "state"))
                                            ? "Close Realm"
                                            : "Open Realm";
                    }));
        this.primaryButton.active = this.primaryActionAvailable(selected);
        this.secondaryButton.active =
                !this.busy
                        && this.world != null
                        && (this.tab == Tab.TIMELINE
                                || this.tab == Tab.COMMUNITY
                                        && (this.community == Community.STORIES
                                                ? !this.clubLoading
                                                        && !this.storiesLoading
                                                        && (this.moreEvents
                                                                || !this.clubContinuation.isBlank())
                                                : this.can("members:invite"))
                                || this.tab == Tab.WORLD
                                        && this.worldTab == World.OVERVIEW
                                        && this.can(
                                                this.world != null
                                                                && "OPEN"
                                                                        .equals(
                                                                                string(
                                                                                        this.world,
                                                                                        "state"))
                                                        ? "world:close"
                                                        : "world:open"));
        this.secondaryButton.setVisible(
                this.tab == Tab.COMMUNITY && this.community != Community.ADMIN_LOG
                        || this.tab == Tab.WORLD && this.worldTab == World.OVERVIEW
                        || this.tab == Tab.TIMELINE);
        this.removeButton.active =
                !this.busy
                        && this.world != null
                        && (this.tab == Tab.COMMUNITY
                                ? this.community == Community.STORIES
                                        ? this.stories != null
                                        : this.can("invite_links:view")
                                : true);
        this.refreshButton.active =
                !this.busy
                        && !this.worldLoading
                        && !this.storiesLoading
                        && !this.activityLoading
                        && !this.settingsLoading
                        && !this.backupsLoading;
    }

    private boolean primaryActionAvailable(final @Nullable HubEntry selected) {
        return !this.busy
                && switch (this.tab) {
            case COMMUNITY ->
                selected != null
                                    && (selected.kind.equals("member")
                                            || selected.kind.equals("story"));
            case TIMELINE -> this.storySettings != null;
            case WORLD ->
                this.can(
                                            this.worldTab == World.BACKUPS
                                                    ? "world:restore"
                                                    : selected != null
                                                                    && selected.kind.equals(
                                                                            "option")
                                                            ? "game_settings:edit"
                                                            : "world:change_slot")
                                    && selected != null
                                    && (this.worldTab == World.BACKUPS
                                            ? selected.kind.equals("backup")
                                            : selected.kind.equals("option")
                                                    || selected.kind.equals("slot")
                                                            && number(this.world, "activeSlot")
                                                                    != Integer.parseInt(
                                                                            selected.id));
            case SETTINGS ->
                selected != null
                                    && (this.settingsTab == Settings.SERVER
                                            ? (this.can("settings")
                                                            && selected.kind.equals("realm-info")
                                                    || this.can("members:set_default_permission")
                                                            && selected.kind.equals(
                                                                    "default-permission"))
                                            : this.storySettings != null
                                                    && selected.kind.equals("setting")
                                                    && (selected.id.equals("notifications")
                                                            || this.can("stories:edit_settings")));
        };
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        super.renderTitle(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 32, -1);
    }

    private void renderRealmPreview(final GuiGraphicsExtractor graphics) {
        final int x = (this.width - ROW_WIDTH) / 2 - 172;
        final int y = LIST_Y + 4;
        if (!BedrockRealmImages.drawPreview(
                graphics,
                this.world == null ? this.realm.getRawResponse() : this.world,
                x,
                y,
                154,
                86)) {
            graphics.centeredText(
                    this.font,
                    Component.translatable("bedrock_realms.viafabricplus.no_preview"),
                    x + 77,
                    y + 38,
                    SECONDARY);
        }
        graphics.text(this.font, this.realm.getNameOr("Realm"), x, y + 88, -1);
    }

    private void addSubtabs(
            final int count,
            final IntFunction<String> label,
            final IntConsumer action,
            final int selected) {
        final int width = 105;
        final int left = (this.width - count * width) / 2;
        for (int index = 0; index < count; index++) {
            final int value = index;
            final Button button =
                    Button.builder(Component.literal(label.apply(index)), _ -> action.accept(value))
                            .pos(left + index * width, SUBTAB_Y)
                            .size(width, 20)
                            .build();
            button.active = index != selected;
            this.addRenderableWidget(button);
        }
    }

    private static String label(final Tab tab) {
        return switch (tab) {
            case COMMUNITY -> "Community";
            case TIMELINE -> "Timeline";
            case WORLD -> "World";
            case SETTINGS -> "Settings";
        };
    }

    private static String label(final Community tab) {
        return switch (tab) {
            case STORIES -> "Story feed";
            case MEMBERS -> "Members";
            case ADMIN_LOG -> "Admin log";
        };
    }

    private static String label(final Settings tab) {
        return tab == Settings.HUB ? "Hub" : "Server";
    }

    private static String label(final World tab) {
        return tab == World.OVERVIEW ? "Overview" : "Backups";
    }

    private void loadCurrent() {
        final long loadRevision = this.permissionRevision;
        if (this.world == null && !this.worldLoading) {
            this.worldLoading = true;
            this.service
                    .world()
                    .whenComplete(
                            (result, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.worldLoading = false;
                                                        if (error == null) {
                                                            this.world = result;
                                                            if (this.stories == null
                                                                    && !string(result, "clubId")
                                                                            .isBlank()) {
                                                                this.stories =
                                                                        new BedrockRealmStories(
                                                                                new ClientRealmAccount(this.account),
                                                                                string(
                                                                                        result,
                                                                                        "clubId"));
                                                            }
                                                            this.resolveNames();
                                                            this.loadCurrent();
                                                        } else {
                                                            this.report(error);
                                                        }
                                                        this.populate();
                                                    }));
        }
        if (this.world != null && !this.permissionsLoaded && !this.permissionsLoading) {
            this.permissionsLoading = true;
            final long revision = this.permissionRevision;
            final JsonObject permissionWorld = this.world;
            final var profile = this.account.getXboxUserProfile().getCached();
            if (profile != null) {
                this.service
                        .roles()
                        .thenCombine(
                                this.service.userRoles(profile.getId()),
                                (definitions, assignments) -> {
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        if (revision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.roleDefinitions =
                                                                array(definitions, "result");
                                                        this.roleAssignments =
                                                                array(assignments, "result");
                                                        this.permissions =
                                                                BedrockRealmPermissions.resolve(
                                                                        this.realm.getId(),
                                                                        profile.getId(),
                                                                        permissionWorld,
                                                                        this.roleDefinitions,
                                                                        this.roleAssignments);
                                                        this.permissionsLoading = false;
                                                        this.permissionsLoaded = true;
                                                        this.loadCurrent();
                                                        this.populate();
                                                    });
                                    return null;
                                })
                        .exceptionally(
                                error -> {
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        if (revision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.permissionsLoading = false;
                                                        this.permissionsLoaded = true;
                                                        this.report(error);
                                                    });
                                    return null;
                                });
            } else {
                this.permissionsLoading = false;
            }
        }
        if (this.tab == Tab.COMMUNITY
                && this.community == Community.STORIES
                && this.events == null
                && !this.storiesLoading) {
            this.storiesLoading = true;
            this.service
                    .events()
                    .whenComplete(
                            (result, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.storiesLoading = false;
                                                        if (error == null) {
                                                            this.events = result;
                                                            this.service
                                                                    .acknowledgeEvents(
                                                                            array(result, "result"))
                                                                    .thenRunAsync(
                                                                            BedrockRealmsScreen
                                                                                    ::invalidateUnread,
                                                                            Minecraft.getInstance())
                                                                    .exceptionally(
                                                                            errorAck -> {
                                                                                this.report(
                                                                                        errorAck);
                                                                                return null;
                                                                            });
                                                            final JsonArray page =
                                                                    array(result, "result");
                                                            this.moreEvents = page.size() == 50;
                                                            this.eventContinuation =
                                                                    page.isEmpty()
                                                                            ? ""
                                                                            : string(
                                                                                    page.get(
                                                                                                    page
                                                                                                                    .size()
                                                                                                            - 1)
                                                                                            .getAsJsonObject(),
                                                                                    "timestamp");
                                                            this.updateFeed();
                                                            this.resolveNames();
                                                        } else {
                                                            this.report(error);
                                                        }
                                                        this.populate();
                                                    }));
        }
        if (this.tab == Tab.COMMUNITY
                && this.community == Community.STORIES
                && this.stories != null
                && !this.clubLoaded
                && !this.clubLoading) {
            this.loadClubPage();
        }
        if (this.tab == Tab.COMMUNITY
                && this.community == Community.ADMIN_LOG
                && this.adminLog == null
                && !this.adminLogLoading
                && this.can("world:view_admin_logs")) {
            this.adminLogLoading = true;
            this.service
                    .adminLog()
                    .whenComplete(
                            (result, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.adminLogLoading = false;
                                                        if (error == null) {
                                                            this.adminLog = result;
                                                        } else {
                                                            this.report(error);
                                                        }
                                                        this.populate();
                                                    }));
        }
        if ((this.tab == Tab.TIMELINE
                        || this.tab == Tab.COMMUNITY && this.community == Community.MEMBERS)
                && this.activity == null
                && !this.activityLoading) {
            this.activityLoading = true;
            this.service
                    .activity()
                    .whenComplete(
                            (result, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.activityLoading = false;
                                                        if (error == null) {
                                                            this.activity = result;
                                                            this.resolveNames();
                                                        } else {
                                                            this.report(error);
                                                        }
                                                        this.populate();
                                                    }));
        }
        if (this.tab == Tab.COMMUNITY
                && this.community == Community.MEMBERS
                && this.memberFilter == MemberFilter.BLOCKED
                && this.blocked == null
                && !this.blockedLoading
                && this.can("members:list_blocked")) {
            this.blockedLoading = true;
            this.service
                    .blockedPlayers()
                    .whenComplete(
                            (result, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.blockedLoading = false;
                                                        if (error == null) {
                                                            this.blocked = result;
                                                        } else {
                                                            this.report(error);
                                                        }
                                                        this.resolveNames();
                                                        this.populate();
                                                    }));
        }
        if ((this.tab == Tab.SETTINGS || this.tab == Tab.TIMELINE)
                && this.storySettings == null
                && !this.settingsLoading) {
            this.settingsLoading = true;
            this.service
                    .storySettings()
                    .whenComplete(
                            (result, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.settingsLoading = false;
                                                        if (error == null) {
                                                            this.storySettings = result;
                                                        } else {
                                                            this.report(error);
                                                        }
                                                        this.populate();
                                                    }));
        }
        if (this.tab == Tab.WORLD
                && this.worldTab == World.BACKUPS
                && this.backups == null
                && !this.backupsLoading
                && this.world != null
                && this.can("world:list_backups")) {
            this.backupsLoading = true;
            this.service
                    .backups(number(this.world, "activeSlot"))
                    .whenComplete(
                            (result, error) ->
                                    Minecraft.getInstance()
                                            .execute(
                                                    () -> {
                                                        if (loadRevision != this.permissionRevision) {
                                                            return;
                                                        }
                                                        this.backupsLoading = false;
                                                        if (error == null) {
                                                            this.backups = result;
                                                        } else {
                                                            this.report(error);
                                                        }
                                                        this.populate();
                                                    }));
        }
    }

    private void refresh() {
        this.permissionRevision++;
        this.viewedStories.clear();
        this.worldLoading = false;
        this.storiesLoading = false;
        this.clubLoading = false;
        this.settingsLoading = false;
        this.activityLoading = false;
        this.backupsLoading = false;
        this.adminLogLoading = false;
        this.blockedLoading = false;
        this.blocked = null;
        this.permissionsLoading = false;
        this.world = null;
        this.permissionsLoaded = false;
        this.permissions = new BedrockRealmPermissions(false, Set.of());
        this.blocked = null;
        if (this.tab == Tab.COMMUNITY) {
            this.events = null;
            this.clubPosts.asList().clear();
            this.clubLoaded = false;
            this.clubContinuation = "";
            this.eventContinuation = "";
            this.moreEvents = true;
            this.adminLog = null;
        }
        if (this.tab == Tab.TIMELINE
                || this.tab == Tab.COMMUNITY && this.community == Community.MEMBERS) {
            this.activity = null;
        }
        if (this.tab == Tab.WORLD && this.worldTab == World.BACKUPS) {
            this.backups = null;
        }
        if (this.tab == Tab.SETTINGS || this.tab == Tab.TIMELINE) {
            this.storySettings = null;
        }
        this.populate();
        this.loadCurrent();
    }

    private void resolveNames() {
        final Set<String> ids = new HashSet<>();
        if (this.world != null) {
            for (final JsonElement member : array(this.world, "players")) {
                final JsonObject player = member.getAsJsonObject();
                final String id = string(player, "uuid");
                final String name = string(player, "name");
                if (!name.isBlank()) {
                    this.names.put(id, name);
                }
                if (id.matches("[0-9]+")
                        && !this.resolvedProfiles.contains(id)
                        && !this.pendingNames.contains(id)) {
                    ids.add(id);
                }
            }
        }
        if (this.blocked != null) {
            for (final JsonElement value : array(this.blocked, "result")) {
                final String id =
                        value.isJsonObject()
                                ? string(value.getAsJsonObject(), "uuid")
                                : value.isJsonPrimitive() ? value.getAsString() : "";
                if (id.matches("[0-9]+")
                        && !this.resolvedProfiles.contains(id)
                        && !this.pendingNames.contains(id)) {
                    ids.add(id);
                }
            }
        }
        if (this.activity != null && object(this.activity, "result") != null) {
            final JsonObject activities = object(object(this.activity, "result"), "activity");
            if (activities != null) {
                for (final String id : activities.keySet()) {
                    if (id.matches("[0-9]+")
                            && !this.resolvedProfiles.contains(id)
                            && !this.pendingNames.contains(id)) {
                        ids.add(id);
                    }
                }
            }
        }
        if (this.events != null) {
            for (final JsonElement element : array(this.events, "result")) {
                for (final JsonElement player : array(element.getAsJsonObject(), "players")) {
                    final String id = player.getAsString();
                    if (id.matches("[0-9]+")
                            && !this.resolvedProfiles.contains(id)
                            && !this.pendingNames.contains(id)) {
                        ids.add(id);
                    }
                }
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        this.pendingNames.addAll(ids);
        final List<String> lookup = new ArrayList<>(ids);
        CompletableFuture<Void> request = CompletableFuture.completedFuture(null);
        for (int offset = 0; offset < lookup.size(); offset += 100) {
            final List<String> batch =
                    List.copyOf(lookup.subList(offset, Math.min(lookup.size(), offset + 100)));
            request =
                    request.thenCompose(
                            _ ->
                                    BedrockSocialService.profiles(new ClientSocialAccount(this.account), batch)
                                            .handle(
                                                    (found, error) -> {
                                                        Minecraft.getInstance()
                                                                .execute(
                                                                        () -> {
                                                                            this.pendingNames
                                                                                    .removeAll(
                                                                                            batch);
                                                                            if (error == null) {
                                                                                this
                                                                                        .resolvedProfiles
                                                                                        .addAll(
                                                                                                batch);
                                                                                for (final var
                                                                                        profile
                                                                                                : found) {
                                                                                    this.names.put(
                                                                                            profile
                                                                                                    .xuid(),
                                                                                            profile
                                                                                                    .gamertag());
                                                                                    this
                                                                                            .onlineMembers
                                                                                            .put(
                                                                                                    profile
                                                                                                            .xuid(),
                                                                                                    profile
                                                                                                            .online());
                                                                                }
                                                                                this.populate();
                                                                            }
                                                                        });
                                                        return null;
                                                    }));
        }
    }

    private void populate() {
        if (this.list == null) {
            return;
        }
        final HubEntry selected = this.selected();
        final double scroll = this.list.scrollAmount();
        this.list.reset();
        switch (this.tab) {
            case COMMUNITY -> {
                if (this.community == Community.STORIES) {
                    this.populateStories();
                } else if (this.community == Community.MEMBERS) {
                    this.populateMembers();
                } else {
                    this.populateAdminLog();
                }
            }
            case TIMELINE -> this.populateTimeline();
            case WORLD -> {
                if (this.worldTab == World.BACKUPS) {
                    this.populateBackups();
                } else {
                    this.populateWorld();
                }
            }
            case SETTINGS -> this.populateSettings();
        }
        if (selected != null) {
            for (final VFPListEntry entry : this.list.children()) {
                if (entry instanceof HubEntry candidate
                        && candidate.kind.equals(selected.kind)
                        && candidate.id.equals(selected.id)) {
                    this.list.setFocused(candidate);
                    break;
                }
            }
        }
        this.list.setScrollAmount(scroll);
    }

    private void populateStories() {
        if (this.events == null && !this.clubLoaded) {
            this.message(
                    this.storiesLoading
                            ? "Loading stories..."
                            : "Stories are unavailable. Select Refresh to retry.");
            return;
        }
        if (this.can("stories:delete") && this.stories != null) {
            this.list.append(
                    new HubEntry(
                            "moderate",
                            "moderate",
                            "Moderate stories",
                            "Review reported stories and comments",
                            ""));
        }
        if (this.feed.isEmpty()) {
            this.message("No stories yet.");
        }
        for (final BedrockRealmStories.Story story : this.feed) {
            final JsonObject event = story.event();
            final String label =
                    event == null
                            ? story.author()
                            : string(event, "eventName").replaceAll("(?<=[a-z])(?=[A-Z])", " ");
            final List<String> players = new ArrayList<>();
            for (final JsonElement id : array(event, "players")) {
                players.add(this.name(id.getAsString()));
            }
            this.list.append(
                    new HubEntry(
                            "story",
                            story.id(),
                            label,
                            story.body().isBlank() ? String.join(", ", players) : story.body(),
                            story.timestamp()));
        }
    }

    private void markViewed(final BedrockRealmStories.Story story) {
        if (this.stories == null || story.root().isBlank() || !this.viewedStories.add(story.root())) {
            return;
        }
        this.stories
                .markRead(story.root())
                .whenComplete(
                        (_, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    if (error == null) {
                                                        BedrockRealmsScreen.invalidateUnread();
                                                    }
                                                }));
    }

    private void updateFeed() {
        this.feed = BedrockRealmStories.merge(this.clubPosts, array(this.events, "result"));
    }

    private void loadClubPage() {
        if (this.stories == null || this.clubLoading) {
            return;
        }
        this.clubLoading = true;
        final long revision = this.permissionRevision;
        final String cursor = this.clubContinuation;
        this.stories
                .feed(cursor)
                .whenComplete(
                        (result, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    if (revision != this.permissionRevision) {
                                                        return;
                                                    }
                                                    this.clubLoading = false;
                                                    this.clubLoaded = true;
                                                    if (error == null) {
                                                        this.clubPosts.addAll(
                                                                array(result, "activityItems"));
                                                        final String next =
                                                                string(result, "contToken");
                                                        this.clubContinuation =
                                                                next.equals(cursor) ? "" : next;
                                                        this.updateFeed();
                                                    } else {
                                                        this.report(error);
                                                    }
                                                    this.populate();
                                                }));
    }

    private void loadMoreStories() {
        if (!this.clubContinuation.isBlank()) {
            this.loadClubPage();
        }
        if (!this.moreEvents || this.storiesLoading || this.events == null) {
            return;
        }
        this.storiesLoading = true;
        final long revision = this.permissionRevision;
        final String cursor = this.eventContinuation;
        this.service
                .events(cursor)
                .whenComplete(
                        (result, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    if (revision != this.permissionRevision) {
                                                        return;
                                                    }
                                                    this.storiesLoading = false;
                                                    if (error == null) {
                                                        final JsonArray page =
                                                                array(result, "result");
                                                        array(this.events, "result").addAll(page);
                                                        this.eventContinuation =
                                                                page.isEmpty()
                                                                        ? ""
                                                                        : string(
                                                                                page.get(
                                                                                                page
                                                                                                                .size()
                                                                                                        - 1)
                                                                                        .getAsJsonObject(),
                                                                                "timestamp");
                                                        this.moreEvents =
                                                                page.size() == 50
                                                                        && !this.eventContinuation
                                                                                .equals(cursor);
                                                        this.updateFeed();
                                                        this.resolveNames();
                                                    } else {
                                                        this.report(error);
                                                    }
                                                    this.populate();
                                                }));
    }

    private void populateAdminLog() {
        if (!this.can("world:view_admin_logs")) {
            this.message(
                    this.permissionsLoading
                            ? "Loading permissions..."
                            : "Your role cannot view the admin log.");
        } else if (this.adminLog == null) {
            this.message(
                    this.adminLogLoading ? "Loading admin log..." : "Select Refresh to retry.");
        } else {
            final JsonArray entries = array(this.adminLog, "result");
            if (entries.isEmpty()) {
                this.message("No admin activity yet.");
            }
            for (final JsonElement element : entries) {
                if (!element.isJsonObject()) {
                    continue;
                }
                final JsonObject entry = element.getAsJsonObject();
                this.list.append(
                        new HubEntry(
                                "summary",
                                string(entry, "id"),
                                string(entry, "eventName"),
                                object(entry, "details").entrySet().stream()
                                        .map(
                                                detail ->
                                                        detail.getKey()
                                                                + ": "
                                                                + detail.getValue().getAsString())
                                        .collect(Collectors.joining(" · ")),
                                string(entry, "timestamp")));
            }
        }
    }

    private void populateMembers() {
        if (this.world == null) {
            this.message(
                    this.worldLoading
                            ? "Loading members..."
                            : "Members are unavailable. Select Refresh to retry.");
            return;
        }
        final boolean blocked = this.memberFilter == MemberFilter.BLOCKED;
        if (blocked && this.blocked == null) {
            this.message(
                    this.blockedLoading
                            ? "Loading blocked members..."
                            : "Blocked members are unavailable. Select Refresh to retry.");
            return;
        }
        final var members = new RealmMembers(this.onlineMembers, this.activity, this::name);
        final var players = members.matching(
                blocked ? this.blocked : this.world, this.memberFilter, this.memberSort, this.memberQuery);
        for (final JsonObject player : players) {
            final String id = string(player, "uuid");
            final String name = this.name(id);
            final String state =
                    bool(player, "blocked")
                            ? "Blocked"
                            : bool(player, "online")
                                    ? "In Realm"
                                    : this.onlineMembers.getOrDefault(id, false)
                                            ? "Online"
                                            : bool(player, "accepted") ? "Offline" : "Invited";
            this.list.append(
                    new HubEntry(
                            "member",
                            id,
                            name,
                            string(player, "role") + " · " + string(player, "permission"),
                            state
                                    + (player.has("stories")
                                            ? bool(player, "stories")
                                                    ? " · Timeline on"
                                                    : " · Timeline off"
                                            : "")));
        }
        if (players.isEmpty()) {
            this.message("No members match the search.");
        }
    }

    private void populateTimeline() {
        if (this.showOptedOut) {
            this.populateOptedOut();
            return;
        }
        if (this.storySettings != null
                && !"OPT_IN".equals(string(this.storySettings, "playerOptIn"))) {
            this.message("Opt in to see Realm activity. Your play sessions will then appear here.");
            return;
        }
        if (this.activity == null) {
            this.message(
                    this.activityLoading
                            ? "Loading activity..."
                            : "Timeline is unavailable. Select Refresh to retry.");
            return;
        }
        final JsonObject result = object(this.activity, "result");
        final JsonObject sessions = object(result, "activity");
        if (sessions == null || sessions.isEmpty()) {
            this.message("No activity in this Realm yet.");
            return;
        }
        this.list.append(new HubEntry("timeline-header", "", "Player", "", ""));
        sessions.entrySet().stream()
                .filter(
                        entry ->
                                entry.getValue().isJsonArray()
                                        && !entry.getValue().getAsJsonArray().isEmpty())
                .sorted(
                        Comparator.comparing(
                                entry -> this.name(entry.getKey()), String.CASE_INSENSITIVE_ORDER))
                .forEach(
                        entry ->
                                this.list.append(
                                        new HubEntry(
                                                "timeline",
                                                entry.getKey(),
                                                this.name(entry.getKey()),
                                                "",
                                                "")));
    }

    private void populateOptedOut() {
        if (this.world == null) {
            this.message(
                    this.worldLoading
                            ? "Loading members..."
                            : "Members are unavailable. Select Refresh to retry.");
            return;
        }
        int count = 0;
        for (final JsonElement element : array(this.world, "players")) {
            final JsonObject player = element.getAsJsonObject();
            if (!player.has("stories") || bool(player, "stories") || !bool(player, "accepted")) {
                continue;
            }
            this.list.append(
                    new HubEntry(
                            "summary",
                            string(player, "uuid"),
                            this.name(string(player, "uuid")),
                            string(player, "role"),
                            "Opted out"));
            count++;
        }
        if (count == 0) {
            this.message("No opted-out members are listed for this Realm.");
        }
    }

    private void populateWorld() {
        if (this.world == null) {
            this.message(
                    this.worldLoading
                            ? "Loading world..."
                            : "World details are unavailable. Select Refresh to retry.");
            return;
        }
        final int active = number(this.world, "activeSlot");
        this.list.append(
                new HubEntry(
                        "summary",
                        "",
                        string(this.world, "name"),
                        string(this.world, "motd"),
                        string(this.world, "state")
                                + " · "
                                + number(this.world, "maxPlayers")
                                + " players"));
        for (final JsonElement element : array(this.world, "slots")) {
            final JsonObject slot = element.getAsJsonObject();
            final int id = number(slot, "slotId");
            final JsonObject options = slotOptions(slot);
            if (options == null) {
                continue;
            }
            final String name =
                    string(options, "slotName").isBlank()
                            ? "World " + id
                            : string(options, "slotName");
            final String mode =
                    bool(options, "hardcore")
                            ? "Hardcore"
                            : number(options, "gameMode") == 1 ? "Creative" : "Survival";
            this.list.append(
                    new HubEntry(
                            "slot",
                            String.valueOf(id),
                            name,
                            mode + " · " + string(options, "version"),
                            id == active ? "Active world" : "Slot " + id));
            if (id == active) {
                this.worldOption(
                        "gameMode",
                        "Game mode",
                        number(options, "gameMode") == 1 ? "Creative" : "Survival");
                this.worldOption(
                        "difficulty", "Difficulty", difficulty(number(options, "difficulty")));
                this.worldOption("pvp", "Player versus player", onOff(options, "pvp"));
                this.worldOption("cheatsAllowed", "Cheats", onOff(options, "cheatsAllowed"));
                this.worldOption(
                        "spawnMonsters", "Spawn monsters", onOff(options, "spawnMonsters"));
                this.worldOption("spawnAnimals", "Spawn animals", onOff(options, "spawnAnimals"));
            }
        }
    }

    private void populateBackups() {
        if (!this.can("world:list_backups")) {
            this.message(
                    this.permissionsLoading
                            ? "Loading permissions..."
                            : "Your role cannot view saves.");
            return;
        }
        if (this.backups == null) {
            this.message(this.backupsLoading ? "Loading saves..." : "Select Refresh to retry.");
            return;
        }
        final var saves = BedrockRealmData.saves(this.backups);
        this.list.append(
                new HubEntry(
                        "summary",
                        "",
                        "Save storage",
                        BedrockRealmData.size(saves.used()),
                        "of " + BedrockRealmData.size(saves.total())));
        for (final var backup : saves.backups()) {
            this.list.append(
                    new HubEntry(
                            "backup",
                            backup.id(),
                            backup.name().isBlank() ? "World save" : backup.name(),
                            backup.date(),
                            backup.automatic() ? "Automatic" : "Manual"));
        }
        if (saves.backups().isEmpty()) {
            this.message("No saves yet.");
        }
    }

    private void populateSettings() {
        if (this.settingsTab == Settings.HUB && this.storySettings == null) {
            this.message(
                    this.settingsLoading
                            ? "Loading settings..."
                            : "Settings are unavailable. Select Refresh to retry.");
            return;
        }
        if (this.settingsTab == Settings.HUB) {
            this.setting("notifications", "Badge notifications", "Show unread stories");
            this.setting("autostories", "Realm Events", "Post gameplay accomplishments");
            this.setting("coordinates", "Realm Event coordinates", "Show coordinates in events");
            this.setting(
                    "optInRequired",
                    "Require Timeline opt in",
                    "Members must opt in before playing");
            this.setting("timeline", "Timeline", "Let members view activity");
            if (this.storySettings.has("inGameChatMessages")) {
                this.setting(
                        "inGameChatMessages",
                        "In-game chat messages",
                        "Show chat in Realm Stories");
            }
        } else if (this.world != null) {
            this.list.append(
                    new HubEntry(
                            "realm-info", "", "Realm name", string(this.world, "name"), "Edit"));
            this.list.append(
                    new HubEntry(
                            "realm-info", "", "Description", string(this.world, "motd"), "Edit"));
            this.list.append(
                    new HubEntry(
                            "summary",
                            "",
                            "Player limit",
                            number(this.world, "maxPlayers") + " players",
                            ""));
            this.list.append(
                    new HubEntry(
                            "default-permission",
                            "",
                            "Default player permission",
                            "Applies to new members",
                            this.defaultPermission));
            final JsonObject activeOptions = this.activeOptions();
            if (activeOptions != null) {
                if (activeOptions.has("renderDistance")) {
                    this.list.append(
                            new HubEntry(
                                    "summary",
                                    "",
                                    "Render distance limit",
                                    number(activeOptions, "renderDistance") + " chunks",
                                    ""));
                }
                if (activeOptions.has("simDistance")) {
                    this.list.append(
                            new HubEntry(
                                    "summary",
                                    "",
                                    "Simulation distance",
                                    number(activeOptions, "simDistance") + " chunks",
                                    ""));
                }
            }
            this.list.append(
                    new HubEntry("summary", "", "Realm state", string(this.world, "state"), ""));
            this.list.append(
                    new HubEntry(
                            "summary",
                            "",
                            "Subscription",
                            this.realm.getDaysLeft() + " days remaining",
                            ""));
        } else {
            this.message(
                    this.worldLoading
                            ? "Loading server settings..."
                            : "Server settings are unavailable.");
        }
    }

    private void worldOption(final String key, final String label, final String value) {
        this.list.append(new HubEntry("option", key, label, "Active world", value));
    }

    private static String onOff(final JsonObject options, final String key) {
        return bool(options, key) ? "On" : "Off";
    }

    private static String difficulty(final int value) {
        return switch (value) {
            case 0 -> "Peaceful";
            case 1 -> "Easy";
            case 2 -> "Normal";
            case 3 -> "Hard";
            default -> "Unknown";
        };
    }

    private void setting(final String key, final String label, final String description) {
        this.list.append(
                new HubEntry(
                        "setting",
                        key,
                        label,
                        description,
                        bool(this.storySettings, key) ? "On" : "Off"));
    }

    private void message(final String text) {
        this.list.append(new VFPTextEntry(Component.literal(text)));
    }

    private void primary() {
        final HubEntry selected = this.selected();
        switch (this.tab) {
            case COMMUNITY -> {
                if (selected == null) {
                    return;
                }
                if (selected.kind.equals("moderate")
                        && this.stories != null
                        && this.can("stories:delete")) {
                    new BedrockRealmModerationScreen(this.stories, this::refresh).open(this);
                } else if (selected.kind.equals("story")) {
                    this.feed.stream()
                            .filter(story -> story.id().equals(selected.id))
                            .findFirst()
                            .ifPresent(
                                    story ->
                                            new BedrockRealmStoryScreen(
                                                            story,
                                                            this.stories,
                                                            this.account,
                                                            this.service,
                                                            this.can("stories:delete"),
                                                            this::refresh)
                                                    .open(this));
                } else if (selected.kind.equals("member")) {
                    final JsonObject member = RealmMembers.find(this.world,
                            this.memberFilter == MemberFilter.BLOCKED ? this.blocked : null, selected.id);
                    if (member != null) {
                        new BedrockRealmMemberScreen(
                                        this.service,
                                        this.account,
                                        member,
                                        this.name(selected.id),
                                        this.realm.getOwnerUidOr(""),
                                        this::can,
                                        this::refresh)
                                .open(this);
                    }
                }
            }
            case TIMELINE -> this.changeOptIn();
            case WORLD -> {
                if (selected != null) {
                    if (selected.kind.equals("backup")) {
                        this.restoreBackup(selected.id);
                    } else if (selected.kind.equals("option")) {
                        this.changeWorldOption(selected.id);
                    } else {
                        this.activateSlot(selected.id);
                    }
                }
            }
            case SETTINGS -> {
                if (selected != null) {
                    if (this.settingsTab == Settings.SERVER) {
                        if (selected.kind.equals("default-permission")) {
                            this.changeDefaultPermission();
                        } else {
                            this.editRealmInfo();
                        }
                    } else {
                        this.toggleSetting(selected.id);
                    }
                }
            }
        }
    }

    private void secondary() {
        if (this.tab == Tab.COMMUNITY) {
            if (this.community == Community.STORIES) {
                this.loadMoreStories();
                return;
            }
            new BedrockRealmInviteScreen(
                            this.account,
                            this.service,
                            () -> {
                                this.world = null;
                                this.loadCurrent();
                            })
                    .open(this);
            return;
        }
        if (this.tab == Tab.TIMELINE) {
            this.showOptedOut = !this.showOptedOut;
            this.populate();
            return;
        }
        if (this.world == null) {
            return;
        }
        final boolean open = !"OPEN".equals(string(this.world, "state"));
        this.minecraft.gui.setScreen(
                new ConfirmScreen(
                        confirmed -> {
                            this.minecraft.gui.setScreen(this);
                            if (confirmed) {
                                this.mutate(this.service.setOpen(open), () -> this.world = null);
                            }
                        },
                        Component.literal(open ? "Open Realm?" : "Close Realm?"),
                        Component.literal(
                                open
                                        ? "Members can join again."
                                        : "Members will be unable to join until you reopen it.")));
    }

    private void extra() {
        if (this.world == null) {
            return;
        }
        if (this.tab == Tab.COMMUNITY) {
            if (this.community == Community.STORIES && this.stories != null) {
                new BedrockRealmComposeScreen(
                                this.realm.getId(), this.stories, this.account, this::refresh)
                        .open(this);
            } else if (this.community == Community.MEMBERS && this.can("invite_links:view")) {
                new BedrockRealmLinksScreen(this.service, this::can).open(this);
            }
        } else {
            new BedrockRealmManagementScreen(
                            this.service,
                            number(this.world, "activeSlot"),
                            this::can,
                            this::refresh)
                    .open(this);
        }
    }

    private void activateSlot(final String id) {
        final int slot = Integer.parseInt(id);
        this.minecraft.gui.setScreen(
                new ConfirmScreen(
                        confirmed -> {
                            this.minecraft.gui.setScreen(this);
                            if (confirmed) {
                                this.mutate(
                                        this.service.activateSlot(slot), () -> this.world = null);
                            }
                        },
                        Component.literal("Activate world slot " + slot + "?"),
                        Component.literal("The Realm will switch to this world.")));
    }

    private void restoreBackup(final String id) {
        this.minecraft.gui.setScreen(
                new ConfirmScreen(
                        confirmed -> {
                            this.minecraft.gui.setScreen(this);
                            if (confirmed && this.world != null) {
                                this.mutate(
                                        this.service.restoreBackup(
                                                number(this.world, "activeSlot"), id),
                                        () -> {
                                            this.backups = null;
                                            this.world = null;
                                        });
                            }
                        },
                        Component.literal("Restore this backup?"),
                        Component.literal(
                                "The active Realm world will be replaced with this backup.")));
    }

    private void changeWorldOption(final String key) {
        new BedrockRealmOptionsScreen(this.service, this::can, this::refresh).open(this);
    }

    private void editRealmInfo() {
        if (this.world == null) {
            return;
        }
        new BedrockRealmInfoScreen(
                        this.service,
                        string(this.world, "name"),
                        string(this.world, "motd"),
                        () -> {
                            this.world = null;
                            this.loadCurrent();
                        })
                .open(this);
    }

    private void changeOptIn() {
        if (this.storySettings == null) {
            return;
        }
        final boolean optIn = !"OPT_IN".equals(string(this.storySettings, "playerOptIn"));
        this.mutate(this.service.updateTimelineOptIn(optIn), () -> this.storySettings = null);
    }

    private void toggleSetting(final String key) {
        if (this.storySettings == null || !this.storySettings.has(key)) {
            return;
        }
        this.mutate(
                this.service.updateStorySetting(key, !bool(this.storySettings, key)),
                () -> {
                    this.storySettings = null;
                    if (key.equals("notifications")) {
                        BedrockRealmsScreen.invalidateUnread();
                    }
                });
    }

    private void changeDefaultPermission() {
        if (this.world == null) {
            return;
        }
        final String current = this.defaultPermission;
        final String next =
            switch (current) {
                case "VISITOR" -> "MEMBER";
                case "MEMBER" -> "OPERATOR";
                default -> "VISITOR";
            };
        this.minecraft.gui.setScreen(
                new ConfirmScreen(
                        confirmed -> {
                            this.minecraft.gui.setScreen(this);
                            if (confirmed) {
                                this.mutate(
                                        this.service.changeDefaultPermission(next),
                                        () -> {
                                            this.defaultPermission = next;
                                        });
                            }
                        },
                        Component.literal("Change default player permission?"),
                        Component.literal(
                                "New members will join as "
                                        + next.toLowerCase(Locale.ROOT)
                                        + ".")));
    }

    private void mutate(final CompletableFuture<JsonObject> operation, final Runnable invalidate) {
        this.busy = true;
        operation.whenComplete(
                (_, error) ->
                        Minecraft.getInstance()
                                .execute(
                                        () -> {
                                            this.busy = false;
                                            if (error != null) {
                                                this.report(error);
                                            } else {
                                                invalidate.run();
                                                this.loadCurrent();
                                            }
                                            this.populate();
                                        }));
    }

    @Nullable
    private JsonObject activeOptions() {
        if (this.world == null) {
            return null;
        }
        final int active = number(this.world, "activeSlot");
        for (final JsonElement element : array(this.world, "slots")) {
            final JsonObject slot = element.getAsJsonObject();
            if (number(slot, "slotId") == active) {
                return slotOptions(slot);
            }
        }
        return null;
    }

    @Nullable
    private static JsonObject slotOptions(final JsonObject slot) {
        try {
            final JsonElement parsed = JsonParser.parseString(string(slot, "options"));
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (final RuntimeException _) {
            return null;
        }
    }

    @Nullable
    private HubEntry selected() {
        return this.list.getFocused() instanceof HubEntry entry ? entry : null;
    }

    private boolean isOwner() {
        final var profile = this.account.getXboxUserProfile().getCached();
        return this.realm.getOwnerUid() != null
                && profile != null
                && this.realm.getOwnerUid().equals(profile.getId());
    }

    private boolean can(final String action) {
        return this.isOwner() || this.permissionsLoaded && this.permissions.allows(action);
    }

    private String name(final String id) {
        return this.names.getOrDefault(
                id,
                id.matches("[0-9]+")
                        ? "Xbox player …" + id.substring(Math.max(0, id.length() - 6))
                        : id);
    }

    private LocalDate firstDay() {
        return LocalDate.now().minusDays(6L + this.weekOffset * 7L);
    }

    private void report(final Throwable error) {
        ViaFabricPlusBedrock.impl().logger().error("Realm Hub request failed", error);
        showToast(BedrockRealmsError.describe(error));
    }

    @Nullable
    private static JsonObject object(
            final @Nullable JsonObject parent, final String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonObject()
                ? parent.getAsJsonObject(key)
                : null;
    }

    private static JsonArray array(final @Nullable JsonObject parent, final String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonArray()
                ? parent.getAsJsonArray(key)
                : new JsonArray();
    }

    private static String string(final @Nullable JsonObject parent, final String key) {
        return parent != null && parent.has(key) && !parent.get(key).isJsonNull()
                ? parent.get(key).getAsString()
                : "";
    }

    private static int number(final @Nullable JsonObject parent, final String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonPrimitive()
                ? parent.get(key).getAsInt()
                : 0;
    }

    private static boolean bool(final @Nullable JsonObject parent, final String key) {
        return parent != null
                && parent.has(key)
                && parent.get(key).isJsonPrimitive()
                && parent.get(key).getAsBoolean();
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (this.tab == Tab.WORLD && this.width >= 960) {
            this.renderRealmPreview(graphics);
        }
    }

    private enum Tab {
        COMMUNITY,
        TIMELINE,
        WORLD,
        SETTINGS
    }

    private enum Community {
        STORIES,
        MEMBERS,
        ADMIN_LOG
    }

    private enum World {
        OVERVIEW,
        BACKUPS
    }

    private enum Settings {
        HUB,
        SERVER
    }

    private final class HubList extends ActionList {
        private HubList(
                final Minecraft minecraft,
                final int width,
                final int height,
                final int top,
                final int bottom,
                final int entryHeight) {
            super(minecraft, width, height, top, bottom, entryHeight);
        }

        private void reset() {
            this.clearEntries();
        }

        private void append(final VFPListEntry entry) {
            this.addEntry(entry);
        }

        @Override
        protected boolean activate(final VFPListEntry entry) {
            if (entry instanceof HubEntry selected
                    && BedrockRealmHubScreen.this.tab != Tab.TIMELINE
                    && BedrockRealmHubScreen.this.primaryActionAvailable(selected)) {
                BedrockRealmHubScreen.this.primary();
                return true;
            }
            return false;
        }

        @Override
        public int getRowWidth() {
            return Math.min(ROW_WIDTH, this.width - 20);
        }
    }

    private final class HubEntry extends VFPListEntry {
        private final String kind;
        private final String id;
        private final String title;
        private final String description;
        private final String detail;
        @Nullable
        private final Instant eventTimestamp;
        @Nullable
        private final BedrockRealmStories.Story story;

        private HubEntry(
                final String kind,
                final String id,
                final String title,
                final String description,
                final String detail) {
            this.kind = kind;
            this.id = id;
            this.title = title;
            this.description = description;
            this.detail = detail;
            this.eventTimestamp = kind.equals("story") ? BedrockRelativeTime.parse(detail) : null;
            this.story =
                    kind.equals("story")
                            ? BedrockRealmHubScreen.this.feed.stream()
                                    .filter(story -> story.id().equals(id))
                                    .findFirst()
                                    .orElse(null)
                            : null;
        }

        private String displayDetail() {
            return this.kind.equals("story")
                    ? BedrockRelativeTime.format(
                            this.eventTimestamp, Instant.now(), ZoneId.systemDefault())
                    : this.detail;
        }

        @Override
        @NonNull
        public Component getNarration() {
            return Component.literal(
                    this.title + " " + this.description + " " + this.displayDetail());
        }

        @Override
        public void mappedRender(
                final GuiGraphicsExtractor graphics, final int width, final int height) {
            final Font font = Minecraft.getInstance().font;
            final int color =
                    BedrockRealmHubScreen.this.list.getFocused() == this ? ACCENT_COLOR : -1;
            if (this.kind.startsWith("timeline")) {
                this.renderTimeline(graphics, width, height, font, color);
                return;
            }
            if (this.kind.equals("story")) {
                final String event = this.title.replace(" ", "");
                final boolean screenshot = this.story != null && !this.story.image().isBlank();
                final boolean hasImage = screenshot || BedrockEventImages.hasImage(event);
                final int textX = hasImage ? 67 : 7;
                if (screenshot) {
                    BedrockImageCache.drawRemote(
                            graphics, this.story.image(), 5, (height - 32) / 2, 56, 32);
                } else if (hasImage) {
                    BedrockEventImages.draw(graphics, event, 5, (height - 32) / 2, 56, 32);
                }
                if (this.story != null) {
                    BedrockRealmHubScreen.this.markViewed(this.story);
                }
                graphics.text(font, clip(font, this.title, width - textX - 7), textX, 4, color);
                graphics.text(
                        font,
                        clip(font, this.displayDetail(), width - textX - 7),
                        textX,
                        7 + font.lineHeight,
                        SECONDARY);
                if (!this.description.isBlank()) {
                    graphics.text(
                            font,
                            clip(font, this.description, width - textX - 7),
                            textX,
                            10 + font.lineHeight * 2,
                            SECONDARY);
                }
                return;
            }
            final boolean portrait =
                    this.kind.equals("member")
                            || this.kind.equals("summary") && this.id.matches("[0-9]+");
            final int textX = portrait ? 42 : 7;
            if (portrait) {
                BedrockPlayerImages.draw(graphics, this.id, 5, 3, 30);
            }
            graphics.text(font, clip(font, this.title, width - textX - 125), textX, 4, color);
            final String displayDetail = this.displayDetail();
            if (!displayDetail.isBlank()) {
                graphics.text(font, clip(font, displayDetail, 120), width - 125, 4, SECONDARY);
            }
            if (!this.description.isBlank()) {
                graphics.text(
                        font,
                        clip(font, this.description, width - textX - 8),
                        textX,
                        5 + font.lineHeight,
                        SECONDARY);
            }
        }

        private void renderTimeline(
                final GuiGraphicsExtractor graphics,
                final int width,
                final int height,
                final Font font,
                final int color) {
            final int labelWidth = Math.min(140, width / 3);
            final int labelX = this.kind.equals("timeline-header") ? 7 : 33;
            if (!this.kind.equals("timeline-header")) {
                BedrockPlayerImages.draw(graphics, this.id, 5, 3, 24);
            }
            graphics.text(font, clip(font, this.title, labelWidth - labelX - 3), labelX, 9, color);
            final int dayWidth = (width - labelWidth) / 7;
            for (int day = 0; day < 7; day++) {
                final LocalDate date = BedrockRealmHubScreen.this.firstDay().plusDays(day);
                final int x = labelWidth + day * dayWidth;
                graphics.fill(x, 0, x + 1, height - 2, 0xFF1D1E20);
                if (this.kind.equals("timeline-header")) {
                    graphics.text(font, DAY.format(date), x + 4, 9, SECONDARY);
                    continue;
                }
                final JsonObject sessions =
                        object(object(BedrockRealmHubScreen.this.activity, "result"), "activity");
                if (sessions == null || !sessions.has(this.id)) {
                    continue;
                }
                final long start = date.atStartOfDay(ZoneId.systemDefault()).toEpochSecond();
                final long end =
                        date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toEpochSecond();
                for (final JsonElement element : sessions.getAsJsonArray(this.id)) {
                    final JsonObject session = element.getAsJsonObject();
                    final long begin = Math.max(start, session.get("s").getAsLong());
                    final long finish = Math.min(end, session.get("e").getAsLong());
                    if (finish <= begin) {
                        continue;
                    }
                    final int barX =
                            x
                                    + 3
                                    + (int)
                                            ((begin - start)
                                                    * Math.max(1, dayWidth - 6)
                                                    / (end - start));
                    final int barEnd =
                            x
                                    + 3
                                    + (int)
                                            ((finish - start)
                                                    * Math.max(1, dayWidth - 6)
                                                    / (end - start));
                    graphics.fill(barX, 5, Math.max(barX + 2, barEnd), height - 7, ACCENT_COLOR);
                }
            }
        }

        private static String clip(final Font font, final String value, final int width) {
            return font.width(value) <= width
                    ? value
                    : font.plainSubstrByWidth(value, Math.max(0, width - 8)) + "…";
        }
    }

}
