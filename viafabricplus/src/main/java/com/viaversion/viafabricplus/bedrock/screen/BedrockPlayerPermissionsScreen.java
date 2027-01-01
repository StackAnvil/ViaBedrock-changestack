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

import com.viaversion.viafabricplus.bedrock.features.global.BedrockPlayerNames;
import com.viaversion.viafabricplus.bedrock.screen.BedrockPlayerPermissions.View;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerPermissionLevel;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.jetbrains.annotations.Nullable;

/** Apply local edits together on close. Only a server update changes gameplay abilities. */
public final class BedrockPlayerPermissionsScreen extends Screen {

    private static final String PREFIX = "permissions.viafabricplus.";
    private final Screen parent;
    private final Object panel;
    private final UserConnection owner;
    private final List<Button> levels = new ArrayList<>();
    private final List<Button> switches = new ArrayList<>();
    @Nullable
    private volatile View latest;
    @Nullable
    private View original;
    @Nullable
    private BedrockPlayerPermissions selection;
    private int refreshTicks;
    private List<UUID> peers = List.of();
    @Nullable
    private UUID peer;
    @Nullable
    private volatile BedrockWorldSettings latestWorld;
    @Nullable
    private BedrockWorldSettings world;
    private Button done;
    private Button settings;
    private Button previous;
    private Button next;

    private BedrockPlayerPermissionsScreen(final Screen parent, final UserConnection owner, final Object panel) {
        super(Component.translatable(PREFIX + "title"));
        this.parent = parent;
        this.panel = panel;
        this.owner = owner;
    }

    @Nullable
    private static UserConnection connection() {
        final var listener = Minecraft.getInstance().getConnection();
        if (listener == null || !(listener.getConnection() instanceof IConnection connection)) {
            return null;
        }
        return connection.viaFabricPlus$getUserConnection();
    }

    public static void open(final Screen parent, final Object panel) {
        final var user = connection();
        if (user != null) {
            Minecraft.getInstance().gui.setScreen(new BedrockPlayerPermissionsScreen(parent, user, panel));
        }
    }

    @Override
    protected void init() {
        this.settings = this.addRenderableWidget(Button.builder(Component.empty(), _ -> this.confirmSetting())
                .bounds(this.width / 2 + 2, this.height - 26, 150, 20).build());
        this.done = this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, _ -> this.onClose())
                .bounds((this.width - 150) / 2, this.height - 26, 150, 20).build());
        this.levels.clear();
        this.switches.clear();
        final int width = Math.min(320, this.width - 16);
        final int left = (this.width - width) / 2;
        this.previous = this.addRenderableWidget(Button.builder(Component.literal("<"), _ -> this.cycle(-1))
                .bounds(left, 3, 20, 18).build());
        this.next = this.addRenderableWidget(Button.builder(Component.literal(">"), _ -> this.cycle(1))
                .bounds(left + width - 20, 3, 20, 18).build());
        final int cell = width / 4;
        for (final var level : PlayerPermissionLevel.values()) {
            final int x = left + this.levels.size() * cell;
            this.levels.add(this.addRenderableWidget(Button.builder(label(level),
                    _ -> this.change(this.selection.select(level))).bounds(x, 24, cell - 1, 18).build()));
        }
        final int rowHeight = Math.min(24, (this.height - 78) / BedrockPlayerPermissions.ROWS.size());
        int y = (this.height + 16 - rowHeight * BedrockPlayerPermissions.ROWS.size()) / 2;
        for (final var ability : BedrockPlayerPermissions.ROWS) {
            this.switches.add(this.addRenderableWidget(Button.builder(Component.empty(),
                    _ -> this.change(this.selection.toggle(ability))).bounds(left, y, width, rowHeight - 1).build()));
            y += rowHeight;
        }
        this.updateControls();
        this.refreshTicks = 0;
    }

    private static Component label(final Enum<?> key) {
        return Component.translatable(PREFIX + key.name().toLowerCase(Locale.ROOT));
    }

    private void cycle(final int step) {
        final int index = this.peer == null ? 0 : this.peers.indexOf(this.peer) + 1;
        final int target = Math.floorMod(index + step, this.peers.size() + 1);
        this.peer = target == 0 ? null : this.peers.get(target - 1);
        this.updateControls();
    }

    private void refreshRoster() {
        final var listener = this.minecraft.getConnection();
        if (listener == null || this.minecraft.player == null) {
            return;
        }
        final UUID local = this.minecraft.player.getUUID();
        final var roster = listener.getOnlinePlayerIds().stream().filter(id -> !id.equals(local)).sorted().toList();
        if (this.peers.equals(roster)) {
            return;
        }
        this.peers = roster;
        if (this.peer != null && !roster.contains(this.peer)) {
            this.peer = null;
        }
        this.updateControls();
    }

    private void updateControls() {
        this.previous.setVisible(!this.peers.isEmpty());
        this.next.setVisible(!this.peers.isEmpty());
        final boolean local = this.peer == null && this.selection != null;
        final boolean locked = this.world != null && this.world.locked();
        final boolean showSettings = local && this.world != null && (this.world.host() || locked);
        this.settings.setVisible(showSettings);
        this.done.setX(showSettings ? this.width / 2 - 152 : (this.width - 150) / 2);
        if (showSettings) {
            this.settings.active = this.world.host();
            this.settings.setMessage(Component.translatable(PREFIX + this.world.actionLabel()));
            this.settings.setTooltip(locked ? Tooltip.create(this.text("options.unlockTemplateWorldOptions.permissionsWarning")) : null);
        }
        final boolean edit = local && this.world != null && !locked && this.original != null && this.original.editable(this.panel);
        for (int i = 0; i < this.levels.size(); i++) {
            final var button = this.levels.get(i);
            final var level = PlayerPermissionLevel.values()[i];
            button.setVisible(local);
            button.active = edit && this.selection.level() != level;
            button.setMessage(this.selection != null && this.selection.level() == level
                    ? Component.translatable(PREFIX + "selected", label(level)) : label(level));
        }
        for (int i = 0; i < this.switches.size(); i++) {
            final var button = this.switches.get(i);
            button.setVisible(local);
            button.active = edit;
            if (this.selection == null) {
                continue;
            }
            final var ability = BedrockPlayerPermissions.ROWS.get(i);
            final var value = this.selection.enabled().contains(ability) ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            button.setMessage(Component.translatable(PREFIX + "setting", label(ability), value));
        }
    }

    private Component text(final String key) {
        return Component.literal(this.owner.get(ResourcePackStorage.class).getTexts().translate(key));
    }

    private void confirmSetting() {
        final var expected = this.world;
        if (expected == null || !expected.host() || connection() != this.owner) {
            return;
        }
        final boolean unlock = expected.locked();
        final String key = "options.unlockTemplateWorldOptions";
        this.minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
            if (connection() != this.owner) {
                this.minecraft.gui.setScreen(null);
                return;
            }
            if (confirmed) {
                this.owner.getChannel().eventLoop().execute(() -> {
                    if (!this.owner.getChannel().isActive()) {
                        return;
                    }
                    final var packet = PacketWrapper.create(ServerboundBedrockPackets.SIMPLE_EVENT, this.owner);
                    if (expected.writeRequest(packet, this.owner.get(GameSessionStorage.class), this.abilities())) {
                        packet.sendToServer(BedrockProtocol.class);
                    }
                });
            }
            this.minecraft.gui.setScreen(this);
        }, unlock ? this.text(key) : this.settings.getMessage(),
                unlock ? this.text(key + ".message") : expected.commands() ? Component.translatable(PREFIX + "disable_warning")
                        : this.text("options.turnOffAchievements.message"),
                unlock ? this.text(key + ".ok") : CommonComponents.GUI_YES,
                unlock ? this.text(key + ".cancel") : CommonComponents.GUI_CANCEL));
    }

    private void change(final BedrockPlayerPermissions next) {
        if (this.selection.level() == PlayerPermissionLevel.Operator && next.level() != PlayerPermissionLevel.Operator) {
            final var expected = this.original;
            this.minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
                if (connection() != this.owner) {
                    this.minecraft.gui.setScreen(null);
                    return;
                }
                if (confirmed && this.latest == expected) {
                    this.selection = next;
                }
                this.minecraft.gui.setScreen(this);
            }, Component.translatable(PREFIX + "confirm"), Component.translatable(PREFIX + "warning"),
                    Component.translatable(PREFIX + "remove"), CommonComponents.GUI_BACK));
        } else {
            this.selection = next;
            this.updateControls();
        }
    }

    @Override
    public void tick() {
        if (connection() != this.owner || !this.owner.getChannel().isActive()) {
            this.minecraft.gui.setScreen(null);
            return;
        }
        final View snapshot = this.latest;
        final var settings = this.latestWorld;
        if (this.world != settings) {
            this.world = settings;
            if (settings != null && settings.locked()) {
                this.selection = snapshot == null ? null : snapshot.displayed();
            }
            this.updateControls();
        }
        if (this.original != snapshot) {
            this.original = snapshot;
            this.selection = snapshot == null ? null : snapshot.displayed();
            this.updateControls();
        }
        if (this.refreshTicks-- > 0) {
            return;
        }
        this.refreshTicks = 4;
        this.refreshRoster();
        this.owner.getChannel().eventLoop().execute(() -> {
            final var abilities = this.abilities();
            final var session = this.owner.get(GameSessionStorage.class);
            final var settingsSnapshot = BedrockWorldSettings.read(session, abilities);
            if (settingsSnapshot == null || this.latestWorld == null || this.latestWorld.source() != abilities
                    || !this.latestWorld.equals(settingsSnapshot)) {
                this.latestWorld = settingsSnapshot;
            }
            final var pending = this.owner.get(View.class);
            final var view = View.read(session, abilities, pending);
            if (pending != null && pending != view) {
                this.owner.remove(View.class);
            }
            if (view == null || this.latest == null || this.latest.session() != session || this.latest.source() != abilities || !this.latest.equals(view)) {
                this.latest = view;
            }
        });
    }

    // Only the network thread reads the mutable ability layers.
    @Nullable
    private PlayerAbilities abilities() {
        final var tracker = this.owner.get(EntityTracker.class);
        final var player = tracker == null ? null : tracker.getClientPlayer();
        return player == null ? null : player.abilities();
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (this.peer != null) {
            final var listener = this.minecraft.getConnection();
            final var info = listener == null ? null : listener.getPlayerInfo(this.peer);
            if (info != null) {
                final String name = BedrockPlayerNames.visibleName(info.getProfile());
                graphics.centeredText(this.font, this.font.plainSubstrByWidth(name, Math.min(272, this.width - 64)), this.width / 2, 9, -1);
            }
            graphics.centeredText(this.font, Component.translatable(PREFIX + "empty"), this.width / 2, this.height / 2 - 14, -1);
            graphics.centeredText(this.font, Component.translatable(PREFIX + "operators"), this.width / 2, this.height / 2 + 4, -1);
            return;
        }
        graphics.centeredText(this.font, this.title, this.width / 2, 9, -1);
        if (this.selection == null) {
            graphics.centeredText(this.font, Component.translatable(PREFIX + "unavailable"), this.width / 2, 30, -1);
        }
    }

    @Override
    public void onClose() {
        if (connection() != this.owner) {
            this.minecraft.gui.setScreen(null);
            return;
        }
        final var initial = this.original;
        final var edited = this.selection;
        this.selection = null;
        if (initial != null && edited != null && !initial.displayed().equals(edited)) {
            this.owner.getChannel().eventLoop().execute(() -> {
                if (!this.owner.getChannel().isActive() || this.latest != initial) {
                    return;
                }
                final var current = this.abilities();
                final var session = this.owner.get(GameSessionStorage.class);
                if (current == null || session == null) {
                    return;
                }
                final var packet = PacketWrapper.create(ServerboundBedrockPackets.REQUEST_PERMISSIONS, this.owner);
                if (edited.writeChange(packet, initial, session, current, this.panel)) {
                    packet.sendToServer(BedrockProtocol.class);
                    this.owner.put(new View(session, current, initial.server(), edited, this.panel));
                }
            });
        }
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

}
