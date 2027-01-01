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
package com.viaversion.viafabricplus.bedrock.screen.death;

import com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen.DeathScreenAccess;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Util;

/** One connection's death reason updates do not re-enter its screen or undo a pending respawn. */
public final class BedrockDeathScreenUpdates {

    private final LongSupplier clock;
    private ClientPacketListener owner;
    private LocalPlayer player;
    private DeathScreen screen;
    private boolean respawning;
    private boolean loading;
    private long deadline;
    private Runnable form;

    public BedrockDeathScreenUpdates() {
        this(Util::getMillis);
    }

    BedrockDeathScreenUpdates(final LongSupplier clock) {
        this.clock = clock;
    }

    /** The command and automatic GUI paths share one pending attempt per local death. */
    public static boolean requestRespawn(final LocalPlayer player, final DeathScreen screen) {
        final var client = Minecraft.getInstance();
        if (!BedrockInputPermissions.isBedrockConnection() || !(client.getConnection() instanceof Owner owner)) {
            return false;
        }
        if (player == client.player) {
            owner.bedrockDeathScreens().respawn(client.getConnection(), client.getConnection(), player, screen);
        }
        return true;
    }

    public static boolean respawning(final DeathScreen screen) {
        final var client = Minecraft.getInstance();
        return client.getConnection() instanceof Owner owner
                && owner.bedrockDeathScreens().pending(client.getConnection(), client.player, screen);
    }

    /** True after the pending request's initial wait, when native shows its progress line. */
    public static boolean loading(final DeathScreen screen) {
        final var client = Minecraft.getInstance();
        return client.getConnection() instanceof Owner owner && owner.bedrockDeathScreens().loading
                && owner.bedrockDeathScreens().pending(client.getConnection(), client.player, screen);
    }

    /** True if the screen's game menu action may open the game menu now. */
    public static boolean openGameMenu(final DeathScreen screen) {
        final var client = Minecraft.getInstance();
        return client.getConnection() instanceof Owner owner
                && owner.bedrockDeathScreens().gameMenu(client.getConnection(), client.player, screen);
    }

    /** True consumes an update; false admits the supplied screen through the ordinary screen path. */
    public boolean receive(final ClientPacketListener source, final ClientPacketListener current,
                           final LocalPlayer player, final Screen foreground, final DeathScreen incoming) {
        this.tick(current, player);
        if (source != current || source == null || !source.getConnection().isConnected()) {
            return true;
        }
        if (player == null || !player.isDeadOrDying() || !(incoming instanceof DeathScreenAccess next)
                || next.bedrockDeathPlayer() != player) {
            return false;
        }

        // Prefer the actual foreground if Java or another screen path replaced the retained instance.
        if (foreground instanceof DeathScreen existing && existing instanceof DeathScreenAccess previous
                && previous.bedrockDeathPlayer() == player
                && previous.bedrockDeathHardcore() == next.bedrockDeathHardcore()) {
            this.owner = source;
            this.player = player;
            this.screen = existing;
        }
        if (this.screen == null || this.owner != source || this.player != player
                || ((DeathScreenAccess) this.screen).bedrockDeathHardcore() != next.bedrockDeathHardcore()) {
            this.owner = source;
            this.player = player;
            this.screen = incoming;
            return false;
        }
        ((DeathScreenAccess) this.screen).bedrockDeathReason(next.bedrockDeathReason());
        return true;
    }

    public void tick(final ClientPacketListener current, final LocalPlayer player) {
        if (this.owner != null && (this.owner != current || this.player != player
                || player == null || !player.isDeadOrDying() || !this.owner.getConnection().isConnected())) {
            this.owner = null;
            this.player = null;
            this.screen = null;
            this.respawning = false;
        }
    }

    public void tick(final ClientPacketListener current, final LocalPlayer player, final Screen foreground) {
        this.tick(current, player);
        if (this.form != null && player != null && !player.isDeadOrDying() && !(foreground instanceof LevelLoadingScreen)) {
            final Runnable open = this.form;
            this.form = null;
            open.run();
        }
        if (!this.respawning) {
            return;
        }
        // Leaving the active native route disposes its timer, including while a modal is visible.
        if (foreground != this.screen) {
            this.respawning = false;
            return;
        }
        final long now = this.clock.getAsLong();
        if (now < this.deadline) {
            return;
        }
        if (!this.loading) {
            this.loading = true;
        } else {
            this.player.respawn();
        }
        // Native setTimeout schedules from callback delivery. A stalled client must not catch up requests.
        this.deadline = now + 1000;
    }

    public void respawn(final ClientPacketListener source, final ClientPacketListener current,
                        final LocalPlayer player, final DeathScreen screen) {
        this.tick(current, player);
        if (source != current || source == null || !source.getConnection().isConnected()
                || player == null || !player.isDeadOrDying() || this.respawning) {
            return;
        }
        if (screen != null && (!(screen instanceof DeathScreenAccess access) || access.bedrockDeathPlayer() != player)) {
            return;
        }
        this.owner = source;
        this.player = player;
        this.screen = screen;
        this.respawning = true;
        this.loading = false;
        this.deadline = this.clock.getAsLong() + 500;
        player.respawn();
    }

    /**
     * Native keeps the death route behind the game menu and returns to it with its controls enabled. Retain the
     * screen so Java's automatic re-entry restores it with its reason and stage.
     */
    public boolean gameMenu(final ClientPacketListener current, final LocalPlayer player, final DeathScreen screen) {
        this.tick(current, player);
        if (current == null || !current.getConnection().isConnected() || player == null || !player.isDeadOrDying()
                || this.respawning || !(screen instanceof DeathScreenAccess access) || access.bedrockDeathPlayer() != player
                || !BedrockDeathScreenStages.buttonsShown(screen, false)) {
            return false;
        }
        this.owner = current;
        this.player = player;
        this.screen = screen;
        return true;
    }

    /** Java's null-screen path must not replace the retained screen, its reason, stage or pending respawn. */
    public DeathScreen automaticScreen(final ClientPacketListener current, final LocalPlayer player, final DeathScreen incoming) {
        this.tick(current, player);
        if (this.screen != null && incoming instanceof DeathScreenAccess next && next.bedrockDeathPlayer() == player
                && next.bedrockDeathHardcore() == ((DeathScreenAccess) this.screen).bedrockDeathHardcore()) {
            return this.screen;
        }
        return incoming;
    }

    private boolean pending(final ClientPacketListener current, final LocalPlayer player, final DeathScreen screen) {
        return this.respawning && this.owner == current && this.player == player && this.screen == screen;
    }

    /**
     * Native routes a dead player to the death screen before any data-driven form. Hold a form that arrives
     * meanwhile and open it once the player is alive. A newer request replaces the held one.
     */
    public boolean deferForm(final LocalPlayer player, final Runnable open) {
        if (player == null || !player.isDeadOrDying()) {
            return false;
        }
        this.form = open;
        return true;
    }

    /** The server's close-form request also closes a form held behind the death screen. */
    public void clearForm() {
        this.form = null;
    }

    public interface Owner {
        BedrockDeathScreenUpdates bedrockDeathScreens();
    }

}
