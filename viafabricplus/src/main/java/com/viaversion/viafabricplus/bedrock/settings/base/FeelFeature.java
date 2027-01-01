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
package com.viaversion.viafabricplus.bedrock.settings.base;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.util.EnumSet;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** A receiver advertises its channel to ViaBedrock. Keep the corresponding renderer in sync until disconnect. */
public enum FeelFeature {

    NATIVE_HOTBAR(false),
    NATIVE_PAPER_DOLL(false),
    NATIVE_STATUS_EFFECTS(false),
    NATIVE_LOCATOR,
    NATIVE_TITLES,
    NATIVE_TOASTS,
    NATIVE_ACTIONBAR,
    NATIVE_CHAT,
    NATIVE_SIDEBAR,
    NATIVE_BOSS_BARS,
    NATIVE_STATUS_LINES(false),
    NATIVE_DEATH_SCREEN,
    NATIVE_INVENTORY_SCREENS,
    NATIVE_CUSTOM_ENTITIES,
    NATIVE_WORLD_ACTORS(false),
    NATIVE_PLAYER_SKINS,
    NATIVE_ATTACHABLES(false),
    NATIVE_PLAYER_ANIMATIONS(false),
    NATIVE_ANIMATIONS,
    NATIVE_EMOTES,
    NATIVE_SOUNDS,
    NATIVE_PARTICLES,
    NATIVE_FOG,
    NATIVE_CAMERA(false),
    NATIVE_SLEEP_CONTROLS(false),
    NATIVE_USE_CONTROLS(false);

    public static final Session SESSION = new Session();
    private final boolean reconnect;

    FeelFeature() {
        this(true);
    }

    FeelFeature(final boolean reconnect) {
        this.reconnect = reconnect;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean reconnect() {
        return this.reconnect;
    }

    public boolean enabled() {
        final var addon = ViaFabricPlusBedrock.impl();
        if (addon == null || addon.settings() == null) {
            return true;
        }
        final var settings = addon.settings();
        return SESSION.enabled(this, settings::configured);
    }

    public void onInit(final BiConsumer<ClientPacketListener, Minecraft> register) {
        ClientPlayConnectionEvents.INIT.register((listener, client) -> {
            if (this.enabled()) {
                register.accept(listener, client);
            }
        });
    }

    public static final class Session {
        private volatile Snapshot active;

        public void begin(final Object connection, final Predicate<FeelFeature> configured) {
            if (this.active != null && this.active.connection == connection) {
                return;
            }
            final var selected = EnumSet.noneOf(FeelFeature.class);
            for (final var feature : values()) {
                if (feature.reconnect && configured.test(feature)) {
                    selected.add(feature);
                }
            }
            this.active = new Snapshot(connection, selected);
        }

        public void end(final Object connection) {
            if (this.active != null && this.active.connection == connection) {
                this.active = null;
            }
        }

        public boolean enabled(final FeelFeature feature, final Predicate<FeelFeature> configured) {
            final var current = this.active;
            return feature.reconnect && current != null ? current.selected.contains(feature) : configured.test(feature);
        }

        public boolean pending(final Predicate<FeelFeature> configured) {
            for (final var feature : values()) {
                if (feature.reconnect && this.enabled(feature, configured) != configured.test(feature)) {
                    return true;
                }
            }
            return false;
        }

        private record Snapshot(Object connection, EnumSet<FeelFeature> selected) {
        }
    }

}
