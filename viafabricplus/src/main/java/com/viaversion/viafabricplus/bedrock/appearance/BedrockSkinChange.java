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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore.Appearance;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.raphimc.viabedrock.api.model.NativeSkinChange;
import net.raphimc.viabedrock.api.model.NativeSkinFragment;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Uses the same negotiated Java transport for direct translation and ViaProxy. */
public final class BedrockSkinChange {

    private static final SkinChangeSession<Connection> SESSION = new SkinChangeSession<>();

    private BedrockSkinChange() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(NativeSkinChangePayload.TYPE, NativeSkinChangePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NativeSkinChangeResultPayload.TYPE, NativeSkinChangeResultPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
                ClientPlayNetworking.registerReceiver(NativeSkinChangeResultPayload.TYPE, (payload, _) -> client.execute(() -> {
                    if (client.getConnection() == listener) {
                        SESSION.complete(listener.getConnection(), payload.result().request(), payload.result().confirmed());
                    }
                })));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> SESSION.disconnect(listener.getConnection()));
    }

    /** True while the current connection accepts live skin change requests. */
    public static boolean available() {
        final Minecraft client = Minecraft.getInstance();
        return client.getConnection() != null && client.player != null && ClientPlayNetworking.canSend(NativeSkinChangePayload.TYPE);
    }

    /** A local preview is immediate. Only a matching native server echo confirms synchronization. */
    public static CompletableFuture<Boolean> request(final Appearance appearance) {
        final Minecraft client = Minecraft.getInstance();
        final var listener = client.getConnection();
        if (listener == null || client.player == null || !ClientPlayNetworking.canSend(NativeSkinChangePayload.TYPE)) {
            return null;
        }
        final Connection owner = listener.getConnection();
        final UUID request = UUID.randomUUID();
        final CompletableFuture<Boolean> confirmation = SESSION.begin(owner, request);
        try {
            // Read the real bundled native geometry without initializing a local translator on proxy connections.
            final var skin = appearance.skinData(appearance.persona() == null ? BedrockVanillaSkins.geometry().toString() : "");
            final byte[] encoded = NativeSkinFragment.encode(skin);
            BedrockPlayerSkins.accept(owner, listener.getLocalGameProfile().id(), skin);
            NativeSkinChange.split(request, encoded, fragment -> ClientPlayNetworking.send(new NativeSkinChangePayload(fragment)));
        } catch (final RuntimeException failure) {
            SESSION.complete(owner, request, false);
            ViaFabricPlusBedrock.impl().logger().warn("Could not request live Bedrock skin", failure);
        }
        return confirmation;
    }

}
