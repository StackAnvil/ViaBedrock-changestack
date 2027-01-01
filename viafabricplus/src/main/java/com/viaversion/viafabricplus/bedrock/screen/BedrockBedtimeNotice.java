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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.pistonmaster.stackanvil.oreui.OreUiAssets;
import net.raphimc.viabedrock.protocol.packet.WorldEffectPackets;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

public final class BedrockBedtimeNotice {

    private static final String GUEST = "hbui.Bedtime.sleepingNotPossibleNotWorldOwner";
    private static final String OWNER = "hbui.Bedtime.sleepingNotPossibleWorldOwner";
    private static volatile OreUiAssets labels;

    private BedrockBedtimeNotice() {
    }

    public static void prepare(final String language) {
        if (!FeelFeature.NATIVE_SLEEP_CONTROLS.enabled()) {
            return;
        }
        // Loading the archive while processing the sleep packet stalls movement input.
        CompletableFuture.runAsync(() -> {
            try {
                final var assets = OreUiAssets.bundled();
                if (!GUEST.equals(assets.text(language, GUEST)) && !OWNER.equals(assets.text(language, OWNER))) {
                    labels = assets;
                }
            } catch (final IOException _) {
                // Keep the translator's action bar when the bundled notice is unavailable.
            }
        }, Util.backgroundExecutor());
    }

    public static boolean enabled() {
        return labels != null && FeelFeature.NATIVE_SLEEP_CONTROLS.enabled();
    }

    public static void draw(final Minecraft client, final GuiGraphicsExtractor graphics, final int width, final int height) {
        final var listener = client.getConnection();
        if (listener == null || !(listener.getConnection() instanceof IConnection connection)) {
            return;
        }
        final var user = connection.viaFabricPlus$getUserConnection();
        if (user == null || !WorldEffectPackets.sleepDisabled(user) || !enabled()) {
            return;
        }

        final var tracker = user.get(EntityTracker.class);
        final var player = tracker == null ? null : tracker.getClientPlayer();
        if (player == null || !player.inBed()) {
            return;
        }
        final var settings = BedrockWorldSettings.read(user.get(GameSessionStorage.class), player.abilities());
        final String key = settings != null && settings.host() ? OWNER : GUEST;
        final var message = Component.literal(labels.text(client.options.languageCode, key));
        final var lines = client.font.split(message, Math.clamp(width - 24, 1, 180));
        int y = Math.max(4, height / 3 - lines.size() * client.font.lineHeight / 2);
        for (final var line : lines) {
            graphics.centeredText(client.font, line, width / 2, y, -1);
            y += client.font.lineHeight;
        }
    }

}
