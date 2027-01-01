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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.viaversion.viafabricplus.bedrock.settings.base.OptionalPayload;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;

/** Keeps native tab, filter and layout choices independent of Java's recipe-book projection. */
public final class BedrockFurnacePreferences {

    private static final NativeFurnacePreferenceState<ClientPacketListener> STATE = new NativeFurnacePreferenceState<>();

    private BedrockFurnacePreferences() {
    }

    public static void register() {
        OptionalPayload.register(NativeFurnaceOptionsPayload.TYPE, NativeFurnaceOptionsPayload.CODEC,
                NativeFurnaceOptionsPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        PayloadTypeRegistry.serverboundPlay().register(NativeFurnaceOptionsPayload.TYPE, NativeFurnaceOptionsPayload.CODEC);
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit((listener, client) -> {
            STATE.begin(listener);
            ClientPlayNetworking.registerReceiver(NativeFurnaceOptionsPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (client.getConnection() == listener) {
                    STATE.accept(listener, payload.options());
                }
            }));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> STATE.clear(listener));
    }

    public static FurnaceOptions options(final Connection owner, final int family) {
        return STATE.options(currentListener(owner), family);
    }

    public static long revision(final Connection owner) {
        return STATE.revision(currentListener(owner));
    }

    public static boolean change(final Connection owner, final FurnaceOptions options) {
        final var listener = currentListener(owner);
        if (!available(owner)) {
            return false;
        }
        ClientPlayNetworking.send(new NativeFurnaceOptionsPayload(options));
        STATE.accept(listener, options);
        return true;
    }

    static boolean available(final Connection owner) {
        final var listener = currentListener(owner);
        return listener != null && STATE.revision(listener) >= 0
                && ClientPlayNetworking.canSend(NativeFurnaceOptionsPayload.TYPE);
    }

    private static ClientPacketListener currentListener(final Connection owner) {
        final var listener = Minecraft.getInstance().getConnection();
        return owner != null && listener != null && listener.getConnection() == owner ? listener : null;
    }

}
