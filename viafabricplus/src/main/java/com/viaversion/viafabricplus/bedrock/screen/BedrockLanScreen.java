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

import com.viaversion.viafabricplus.bedrock.lan.BedrockLanAddress;
import net.pistonmaster.stackanvil.nethernet.BedrockLanDiscovery;
import net.pistonmaster.stackanvil.nethernet.BedrockLanWorld;
import net.pistonmaster.stackanvil.nethernet.BedrockLanWorld.AuthMode;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.BedrockConnectionUtil;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import com.viaversion.viafabricplus.screen.base.list.VFPListEntry;
import com.viaversion.viafabricplus.screen.base.list.VFPTextEntry;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.jspecify.annotations.NonNull;

/** LAN worlds use direct discovery and are available without an Xbox account. */
public final class BedrockLanScreen extends VFPScreen {

    public static final Component TITLE = Component.translatable("screen.viafabricplus.bedrock_lan");

    private static final int SECONDARY_COLOR = 0xFFB8B8B8;
    private List<BedrockLanWorld> worlds = List.of();
    private boolean scanning;
    private boolean scanFailed;
    private int scanGeneration;
    private SlotList list;
    private Button joinButton;
    private Button loginButton;
    private Button refreshButton;
    private AuthMode authMode = AuthMode.SELF_SIGNED;
    private BedrockLanWorld selectedWorld;

    public BedrockLanScreen() {
        super(TITLE, true);
    }

    @Override
    public void renderTitle(final GuiGraphicsExtractor graphics) {
        super.renderTitle(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 32, -1);
    }

    @Override
    protected void init() {
        this.list = this.addRenderableWidget(new SlotList(this.minecraft, this.width, this.height, CONTENT_TOP, FOOTER_HEIGHT,
            (this.font.lineHeight + 2) * 3));
        this.joinButton = Button.builder(Component.translatable("bedrock_lan.viafabricplus.join"), _ -> this.join()).build();
        this.loginButton = Button.builder(Component.empty(), _ -> this.toggleLogin()).build();
        this.refreshButton = Button.builder(Component.translatable("bedrock_lan.viafabricplus.refresh"), _ -> this.scan()).build();
        this.addFooter(this.joinButton, this.loginButton, this.refreshButton);
        super.init();
        if (this.scanGeneration == 0) {
            this.scan();
        }
    }

    @Override
    public void tick() {
        super.tick();
        final BedrockLanWorld world = this.selected();
        if (world != this.selectedWorld) {
            this.selectedWorld = world;
            this.authMode = this.preferredMode(world);
        }
        final boolean accountPresent = ViaFabricPlusBedrock.impl().account().get() != null;
        final boolean canJoin = world != null && world.compatible(ProtocolConstants.BEDROCK_PROTOCOL_VERSION)
            && !world.full() && Minecraft.getInstance().getConnection() == null
            && (this.authMode == AuthMode.SELF_SIGNED
                && world.acceptsSelfSignedAuth()
                || this.authMode == AuthMode.ONLINE && accountPresent
                    && world.acceptsOnlineAuth());
        this.joinButton.active = canJoin;
        this.loginButton.active = world != null && accountPresent && world.acceptsOnlineAuth() && world.acceptsSelfSignedAuth();
        this.loginButton.setMessage(Component.translatable(this.authMode == AuthMode.SELF_SIGNED
            ? "bedrock_lan.viafabricplus.offline_login" : "bedrock_lan.viafabricplus.xbox_login"));
        this.refreshButton.active = !this.scanning;
    }

    private void scan() {
        if (this.scanning) {
            return;
        }
        this.scanning = true;
        this.scanFailed = false;
        final int generation = ++this.scanGeneration;
        BedrockLanDiscovery.discover().whenCompleteAsync((results, error) -> {
            if (generation != this.scanGeneration) {
                return;
            }
            this.scanning = false;
            this.scanFailed = error != null;
            if (error == null) {
                this.worlds = results.stream().filter(world -> world.compatible(ProtocolConstants.BEDROCK_PROTOCOL_VERSION))
                    .sorted(Comparator.comparing(BedrockLanWorld::name, String.CASE_INSENSITIVE_ORDER)).toList();
            } else {
                ViaFabricPlusBedrock.impl().logger().warn("Could not scan for Bedrock LAN worlds", error);
            }
            if (Minecraft.getInstance().gui.screen() == this) {
                this.rebuildWidgets();
            }
        }, Minecraft.getInstance());
        this.rebuildWidgets();
    }

    private BedrockLanWorld selected() {
        return this.list != null && this.list.getFocused() instanceof WorldEntry entry ? entry.world : null;
    }

    private AuthMode preferredMode(final BedrockLanWorld world) {
        if (world == null) {
            return AuthMode.ONLINE;
        }
        if (world.acceptsSelfSignedAuth()) {
            return AuthMode.SELF_SIGNED;
        }
        return AuthMode.ONLINE;
    }

    private void toggleLogin() {
        this.authMode = this.authMode == AuthMode.ONLINE ? AuthMode.SELF_SIGNED : AuthMode.ONLINE;
    }

    private void join() {
        final BedrockLanWorld world = this.selected();
        if (world != null && this.joinButton.active) {
            BedrockConnectionUtil.connectLan(new BedrockLanAddress(world, this.authMode));
        }
    }

    private final class SlotList extends ActionList {

        private SlotList(final Minecraft minecraft, final int width, final int height, final int top,
                         final int bottom, final int entryHeight) {
            super(minecraft, width, height, top, bottom, entryHeight);
            if (BedrockLanScreen.this.worlds.isEmpty()) {
                this.addEntry(new VFPTextEntry(Component.translatable(BedrockLanScreen.this.scanning
                    ? "bedrock_lan.viafabricplus.scanning" : BedrockLanScreen.this.scanFailed
                        ? "bedrock_lan.viafabricplus.scan_failed" : "bedrock_lan.viafabricplus.empty")));
            } else {
                BedrockLanScreen.this.worlds.forEach(world -> this.addEntry(new WorldEntry(world)));
            }
        }

        @Override
        protected boolean activate(final VFPListEntry entry) {
            if (entry instanceof WorldEntry) {
                BedrockLanScreen.this.join();
                return true;
            }
            return false;
        }

        @Override
        public int getRowWidth() {
            return Math.min(352, this.width - 20);
        }

    }

    private static final class WorldEntry extends VFPListEntry {

        private final BedrockLanWorld world;

        private WorldEntry(final BedrockLanWorld world) {
            this.world = world;
        }

        @Override
        public @NonNull Component getNarration() {
            return Component.literal(this.world.name() + ", " + this.world.version() + ", "
                + this.world.players() + "/" + this.world.maxPlayers());
        }

        @Override
        public void mappedRender(final GuiGraphicsExtractor graphics, final int entryWidth, final int entryHeight) {
            final Font font = Minecraft.getInstance().font;
            final String players = this.world.players() + "/" + this.world.maxPlayers();
            final String details = "NetherNet" + "  •  " + this.world.version() + "  •  " + this.world.responder().getAddress().getHostAddress();
            graphics.text(font, font.plainSubstrByWidth(this.world.name(), entryWidth - font.width(players) - 22),
                SLOT_MARGIN, SLOT_MARGIN + 1, -1);
            graphics.text(font, players, entryWidth - font.width(players) - SLOT_MARGIN, SLOT_MARGIN + 1, -1);
            graphics.text(font, font.plainSubstrByWidth(details, entryWidth - SLOT_MARGIN * 2),
                SLOT_MARGIN, SLOT_MARGIN + font.lineHeight + 4, SECONDARY_COLOR);
        }

    }

}
