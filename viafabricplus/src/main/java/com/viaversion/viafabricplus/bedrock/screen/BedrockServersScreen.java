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

import net.minecraft.client.gui.GuiPipeline;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerCatalog;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerCatalog.Server;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerConnection;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerStatus;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerStatus.Status;
import com.viaversion.viafabricplus.bedrock.visual.BedrockImageCache;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import com.viaversion.viafabricplus.screen.base.list.VFPListEntry;
import com.viaversion.viafabricplus.screen.base.list.VFPTextEntry;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

/** A Java-style browser for the Bedrock Servers tab's live catalog. */
public final class BedrockServersScreen extends VFPScreen {

    public static final Component TITLE = Component.translatable("screen.viafabricplus.bedrock_servers");
    private static final int BANNER_HEIGHT = 42;
    private static final int CONTENT_TOP = BedrockScreenLayout.TOP_BAR + 4;
    private static final int ROW_WIDTH = 360;
    private static final int DETAILS_MIN_WIDTH = 150;
    private static final int SECONDARY = BedrockScreenLayout.MUTED;
    private static final int PING_WIDTH = 10;
    private static final Identifier PING_UNKNOWN = Identifier.withDefaultNamespace("icon/ping_unknown");
    private static final Identifier[] PING = {
        Identifier.withDefaultNamespace("icon/ping_1"), Identifier.withDefaultNamespace("icon/ping_2"),
        Identifier.withDefaultNamespace("icon/ping_3"), Identifier.withDefaultNamespace("icon/ping_4"),
        Identifier.withDefaultNamespace("icon/ping_5")
    };

    private List<Server> promotions = List.of();
    private int promotionIndex;
    @Nullable
    private Button promotionButton;
    private int listTop;
    private List<Server> servers = List.of();
    private final BedrockServerPings pings = new BedrockServerPings(BedrockServerStatus::ping,
        task -> Minecraft.getInstance().execute(task));
    private Map<String, Integer> counts = Map.of();
    private boolean requested;
    private boolean loading;
    private boolean failed;
    private boolean joining;
    private boolean countsLoading;
    private long lastCountsRefresh;
    private long lastStatusRefresh;
    private int generation;
    private ServerList list;
    private Button joinButton;
    private Button detailsButton;
    private Button refreshButton;
    @Nullable
    private BedrockAuthManager visibleAccount;

    public BedrockServersScreen() {
        super(TITLE, true);
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        BedrockScreenLayout.title(graphics, this.font, this.width, this.title);
    }

    /** The list and, on windows wide enough, a details column beside it, centered as one block. */
    private int blockWidth() {
        return Math.min(this.width - BedrockScreenLayout.MARGIN * 2, 760);
    }

    private boolean showDetails() {
        return this.blockWidth() >= ROW_WIDTH / 2 + DETAILS_MIN_WIDTH + BedrockScreenLayout.MARGIN + 160;
    }

    private int listWidth() {
        return this.showDetails() ? Math.min(ROW_WIDTH + 20, this.blockWidth() * 11 / 20) : this.blockWidth();
    }

    private int listLeft() {
        return (this.width - this.blockWidth()) / 2;
    }

    private int detailsLeft() {
        return this.listLeft() + this.listWidth() + BedrockScreenLayout.MARGIN;
    }

    @Override
    protected void rebuildWidgets() {
        final String selectedId = this.selected() == null ? null : this.selected().id();
        super.rebuildWidgets();
        if (selectedId != null) {
            for (final VFPListEntry entry : this.list.children()) {
                if (entry instanceof ServerEntry serverEntry && serverEntry.server.id().equals(selectedId)) {
                    this.list.setFocused(entry);
                    break;
                }
            }
        }
    }

    @Override
    protected void init() {
        this.listTop = CONTENT_TOP;
        this.promotionButton = null;
        if (!this.promotions.isEmpty()) {
            this.addPromotion();
            this.listTop += BANNER_HEIGHT + BedrockScreenLayout.GAP;
        }
        this.list = this.addRenderableWidget(new ServerList(this.minecraft, this.width, this.height, this.listTop,
            FOOTER_HEIGHT, this.font.lineHeight * 2 + 16));
        this.list.updateSizeAndPosition(this.listWidth(), this.height - this.listTop - FOOTER_HEIGHT, this.listLeft(), this.listTop);

        this.joinButton = Button.builder(Component.translatable("bedrock_servers.viafabricplus.join"), _ -> this.joinOrSignIn()).build();
        this.detailsButton = Button.builder(Component.translatable("bedrock_servers.viafabricplus.details"), _ -> this.details()).build();
        this.refreshButton = Button.builder(Component.translatable("bedrock_servers.viafabricplus.refresh"), _ -> this.refresh()).build();
        this.addFooter(this.joinButton, this.detailsButton, this.refreshButton);
        super.init();
        if (!this.requested) {
            this.visibleAccount = ViaFabricPlusBedrock.impl().account().get();
            this.refresh();
        }
    }

    private void addPromotion() {
        final int right = this.listLeft() + this.blockWidth();
        final int y = CONTENT_TOP + (BANNER_HEIGHT - 20) / 2;
        final int width = Math.min(120, this.blockWidth() / 3);
        final boolean multiple = this.promotions.size() > 1;
        this.promotionButton = this.addRenderableWidget(Button.builder(this.promotionLabel(),
            _ -> this.join(this.promotions.get(this.promotionIndex)))
            .bounds(right - width - (multiple ? 24 : 0), y, width, 20).build());
        if (multiple) {
            this.addRenderableWidget(Button.builder(Component.literal(">"), _ -> {
                this.promotionIndex = (this.promotionIndex + 1) % this.promotions.size();
                this.promotionButton.setMessage(this.promotionLabel());
            }).bounds(right - 20, y, 20, 20).build());
        }
    }

    private Component promotionLabel() {
        final String text = this.promotions.get(this.promotionIndex).promotion().buttonText();
        return text.isBlank() ? Component.translatable("bedrock_servers.viafabricplus.join") : Component.literal(text);
    }

    private void renderPromotion(final GuiGraphicsExtractor graphics) {
        final Server server = this.promotions.get(this.promotionIndex);
        final var promotion = server.promotion();
        final int left = this.listLeft();
        BedrockScreenLayout.panel(graphics, left, CONTENT_TOP, this.promotionButton.getX() - left - 4, BANNER_HEIGHT);
        graphics.fill(left, CONTENT_TOP, left + 2, CONTENT_TOP + BANNER_HEIGHT, 0xFFFFAA00);
        int x = left + 8;
        final int right = this.promotionButton.getX() - 10;
        final int badgeWidth = Math.min(100, (right - x) / 2);
        if (BedrockImageCache.drawRemote(graphics, promotion.badge(), x, CONTENT_TOP + 4, badgeWidth, BANNER_HEIGHT - 8, true)) {
            x += badgeWidth + 6;
        }
        final String caption = promotion.caption();
        final String translated = caption.startsWith("gathering.") ? I18n.get(caption) : caption;
        final String label = translated.isBlank() || translated.startsWith("gathering.")
            ? I18n.get("bedrock_servers.viafabricplus.promoted") : translated;
        graphics.text(this.font, this.fit(label, right - x), x, CONTENT_TOP + 9, 0xFFFFCC55);
        graphics.text(this.font, this.fit(server.name(), right - x), x, CONTENT_TOP + 22, -1);
    }

    @Override
    public void tick() {
        super.tick();
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account != this.visibleAccount) {
            this.generation++;
            this.loading = false;
            this.countsLoading = false;
            this.servers = List.of();
            this.promotions = List.of();
            this.promotionIndex = 0;
            this.visibleAccount = account;
            this.refresh();
        }
        final Server selected = this.selected();
        this.joinButton.setMessage(Component.translatable(account == null
            ? "bedrock_servers.viafabricplus.sign_in_button" : "bedrock_servers.viafabricplus.join"));
        this.joinButton.active = (account == null || selected != null) && !this.joining
            && Minecraft.getInstance().getConnection() == null;
        if (this.promotionButton != null) {
            this.promotionButton.active = !this.joining && Minecraft.getInstance().getConnection() == null;
        }
        this.detailsButton.active = selected != null;
        this.refreshButton.active = account != null && !this.loading;
        if (!this.servers.isEmpty() && !this.loading) {
            final long now = System.nanoTime();
            if (now - this.lastCountsRefresh > 30_000_000_000L) {
                this.refreshCounts(this.generation);
            }
            if (now - this.lastStatusRefresh > 30_000_000_000L) {
                this.lastStatusRefresh = now;
                this.pings.ping(this.servers);
            }
        }
    }

    @Nullable
    private Server selected() {
        return this.list != null && this.list.getFocused() instanceof ServerEntry entry ? entry.server : null;
    }

    private void refresh() {
        if (this.loading) {
            return;
        }
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null) {
            this.servers = List.of();
            this.pings.clear();
            this.counts = Map.of();
            this.failed = false;
            this.requested = true;
            this.rebuildWidgets();
            return;
        }
        this.requested = true;
        this.loading = true;
        this.failed = false;
        final int currentGeneration = ++this.generation;
        this.pings.restart();
        this.countsLoading = false;
        BedrockServerCatalog.load(account).whenComplete((results, error) -> Minecraft.getInstance().execute(() -> {
            if (currentGeneration != this.generation) {
                return;
            }
            this.loading = false;
            this.failed = error != null;
            if (error == null) {
                this.servers = results;
                this.promotions = BedrockServerCatalog.promotions(results);
                this.promotionIndex = 0;
                this.pings.clear();
                this.counts = Map.of();
                this.lastStatusRefresh = System.nanoTime();
                this.pings.ping(results);
                this.refreshCounts(currentGeneration);
            } else {
                ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock server catalog", error);
                if (!this.servers.isEmpty()) {
                    showToast(Component.translatable("bedrock_servers.viafabricplus.failed"));
                }
            }
            if (Minecraft.getInstance().gui.screen() == this) {
                this.rebuildWidgets();
            }
        }));
        if (this.list != null) {
            this.rebuildWidgets();
        }
    }

    private void refreshCounts(final int currentGeneration) {
        if (this.countsLoading) {
            return;
        }
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (account == null) {
            return;
        }
        this.countsLoading = true;
        this.lastCountsRefresh = System.nanoTime();
        BedrockServerCatalog.playerCounts(account).whenComplete((results, error) -> Minecraft.getInstance().execute(() -> {
            if (currentGeneration != this.generation) {
                return;
            }
            this.countsLoading = false;
            if (error == null) {
                this.counts = results;
            } else {
                ViaFabricPlusBedrock.impl().logger().debug("Could not refresh Bedrock player counts", error);
            }
        }));
    }

    private void join(final @Nullable Server selected) {
        final BedrockAuthManager account = ViaFabricPlusBedrock.impl().account().get();
        if (selected != null && account != null && !this.joining && Minecraft.getInstance().getConnection() == null) {
            this.joining = true;
            BedrockServerConnection.join(account, selected).whenComplete((_, error) -> Minecraft.getInstance().execute(() -> {
                this.joining = false;
                if (error != null) {
                    ViaFabricPlusBedrock.impl().logger().warn("Could not join Bedrock server " + selected.name(), error);
                    showToast(Component.translatable("bedrock_servers.viafabricplus.join_failed"));
                }
            }));
        }
    }

    private void joinOrSignIn() {
        if (ViaFabricPlusBedrock.impl().account().get() == null) {
            new BedrockAccountsScreen().open(this);
        } else {
            this.join(this.selected());
        }
    }

    private void details() {
        final Server selected = this.selected();
        if (selected != null) {
            new BedrockServerDetailsScreen(selected, this.pings.status(selected.id()), this.counts.get(selected.experienceId())).open(this);
        }
    }

    private void renderDetails(final GuiGraphicsExtractor graphics) {
        if (!this.showDetails()) {
            return;
        }
        final int panelLeft = this.detailsLeft();
        final int panelWidth = this.listLeft() + this.blockWidth() - panelLeft;
        final int bottom = this.height - FOOTER_HEIGHT - 4;
        BedrockScreenLayout.panel(graphics, panelLeft, this.listTop, panelWidth, bottom - this.listTop);
        final Server selected = this.selected();
        final int left = panelLeft + 8;
        final int width = panelWidth - 16;
        if (selected == null) {
            graphics.textWithWordWrap(this.font, Component.translatable("bedrock_servers.viafabricplus.select_server"),
                left, this.listTop + 8, width, SECONDARY);
            return;
        }
        int y = this.listTop + 8;
        if (!selected.banner().isBlank()) {
            final int bannerHeight = Math.min(96, Math.max(40, width / 3));
            BedrockImageCache.drawRemote(graphics, selected.banner(), left, y, width, bannerHeight);
            y += bannerHeight + 8;
        }
        graphics.text(this.font, this.fit(selected.name(), width), left, y, -1);
        y += this.font.lineHeight + 3;
        graphics.text(this.font, this.fit(selected.creator(), width), left, y, SECONDARY);
        y += this.font.lineHeight + 8;
        final Status status = this.pings.status(selected.id());
        final Component players = this.counts.containsKey(selected.experienceId())
            ? Component.translatable("bedrock_servers.viafabricplus.players_online", this.counts.get(selected.experienceId()))
            : status != null ? Component.translatable("bedrock_servers.viafabricplus.players", status.players(), status.maxPlayers())
            : null;
        if (players != null) {
            graphics.text(this.font, players, left, y, -1);
        }
        if (status != null) {
            final Component ping = Component.translatable("bedrock_servers.viafabricplus.ping", status.latencyMillis());
            final int pingX = left + width - PING_WIDTH;
            drawPing(graphics, status, pingX, y);
            graphics.text(this.font, ping, pingX - 4 - this.font.width(ping), y, SECONDARY);
        }
        if (players != null || status != null) {
            y += this.font.lineHeight + 8;
        }
        for (final FormattedCharSequence line : this.font.split(Component.literal(selected.description()), width)) {
            if (y + this.font.lineHeight >= bottom - 4) {
                return;
            }
            graphics.text(this.font, line, left, y, SECONDARY);
            y += this.font.lineHeight + 2;
        }
        if (!selected.newsTitle().isBlank() && y + this.font.lineHeight * 2 + 12 < bottom - 4) {
            y += 8;
            graphics.text(this.font, this.fit(selected.newsTitle(), width), left, y, -1);
            y += this.font.lineHeight + 3;
            graphics.text(this.font, this.fit(selected.news(), width), left, y, SECONDARY);
        }
    }

    /** Draws the vanilla server list ping bars, using the Java thresholds for the measured latency. */
    private static void drawPing(final GuiGraphicsExtractor graphics, final Status status, final int x, final int y) {
        final long latency = status.latencyMillis();
        final int bars = latency < 0 ? 0 : latency < 150 ? 5 : latency < 300 ? 4 : latency < 600 ? 3 : latency < 1000 ? 2 : 1;
        graphics.blitSprite(GuiPipeline.TEXTURED, bars == 0 ? PING_UNKNOWN : PING[bars - 1], x, y, PING_WIDTH, 8);
    }

    private String fit(final String value, final int width) {
        return this.font.plainSubstrByWidth(value, Math.max(0, width));
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (this.promotionButton != null) {
            this.renderPromotion(graphics);
        }
        this.renderDetails(graphics);
    }

    private final class ServerList extends ActionList {

        private ServerList(final Minecraft minecraft, final int width, final int height, final int top,
                           final int bottom, final int entryHeight) {
            super(minecraft, width, height, top, bottom, entryHeight);
            if (BedrockServersScreen.this.servers.isEmpty()) {
                final String key = ViaFabricPlusBedrock.impl().account().get() == null ? "sign_in"
                    : BedrockServersScreen.this.loading ? "loading"
                    : BedrockServersScreen.this.failed ? "failed" : "empty";
                this.addEntry(new VFPTextEntry(Component.translatable("bedrock_servers.viafabricplus." + key)));
            } else {
                BedrockServersScreen.this.servers.forEach(server -> this.addEntry(new ServerEntry(this, server)));
            }
        }

        @Override
        public int getRowWidth() {
            return Math.min(ROW_WIDTH, this.width - 20);
        }

        @Override
        protected boolean activate(final VFPListEntry entry) {
            if (entry instanceof ServerEntry serverEntry) {
                BedrockServersScreen.this.join(serverEntry.server);
                return true;
            }
            return false;
        }
    }

    private final class ServerEntry extends VFPListEntry {

        private final ServerList parent;
        private final Server server;

        private ServerEntry(final ServerList parent, final Server server) {
            this.parent = parent;
            this.server = server;
        }

        @Override
        @NonNull
        public Component getNarration() {
            return Component.literal(this.server.name() + ", " + this.server.creator());
        }

        @Override
        public void mappedRender(final GuiGraphicsExtractor graphics, final int entryWidth, final int entryHeight) {
            final Font font = Minecraft.getInstance().font;
            if (this.parent.getFocused() == this) {
                // The Java server list outlines the selected server.
                graphics.fill(0, 0, entryWidth, 1, -1);
                graphics.fill(0, entryHeight - 1, entryWidth, entryHeight, -1);
                graphics.fill(0, 1, 1, entryHeight - 1, -1);
                graphics.fill(entryWidth - 1, 1, entryWidth, entryHeight - 1, -1);
            }
            final int icon = Math.min(32, entryHeight - 6);
            final int textX = icon + 9;
            BedrockImageCache.drawRemote(graphics, this.server.icon(), SLOT_MARGIN, (entryHeight - icon) / 2, icon, icon);
            final Status status = BedrockServersScreen.this.pings.status(this.server.id());
            final Integer count = BedrockServersScreen.this.counts.get(this.server.experienceId());
            final String right = count != null ? Integer.toString(count)
                : status == null ? "" : status.players() + "/" + status.maxPlayers();
            final int pingX = entryWidth - PING_WIDTH - SLOT_MARGIN - 2;
            final int rightX = (status == null ? entryWidth - SLOT_MARGIN : pingX - 4) - font.width(right);
            final int nameWidth = rightX - textX - 5;
            graphics.text(font, font.plainSubstrByWidth(this.server.name(), Math.max(0, nameWidth)), textX, SLOT_MARGIN + 1, -1);
            if (!right.isEmpty()) {
                graphics.text(font, right, rightX, SLOT_MARGIN + 1, SECONDARY);
            }
            if (status != null) {
                drawPing(graphics, status, pingX, SLOT_MARGIN + 1);
            }
            final String subtitle = this.server.creator().isBlank() ? this.server.description() : this.server.creator();
            graphics.text(font, font.plainSubstrByWidth(subtitle, Math.max(0, entryWidth - textX - SLOT_MARGIN)),
                textX, SLOT_MARGIN + font.lineHeight + 5, SECONDARY);
        }
    }

}
