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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.hud.ToastQueue.Phase;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeHudPayload.Kind;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.protocol.packet.MatchmakingPackets;

/**
 * Exits the matchmaking queue from the native popup. Its keyboard hint shows F4, so F4 is the default key. F3+F4 stays
 * Java's game mode switcher.
 */
public final class NativeMatchmakingExit {

    public static final KeyMapping KEY = new KeyMapping("key.viafabricplus-bedrock.matchmaking_exit", InputConstants.KEY_F4,
            KeyMapping.Category.MULTIPLAYER);

    private static final SystemToast.SystemToastId QUEUE = new SystemToast.SystemToastId();
    private static boolean javaQueue;

    private NativeMatchmakingExit() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Payload.TYPE, Payload.CODEC);
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> hide(client));
    }

    /** Share Java's toast slots so the queue timer cannot cover a recipe or server notice. */
    static void update(final Minecraft client, final NativeHudInputs message) {
        if (message.inputs().isEmpty()) {
            hide(client);
            return;
        }
        final var data = JsonParser.parseString(message.inputs()).getAsJsonObject();
        if (!Phase.IN.name().equals(data.get("phase").getAsString())) {
            hide(client);
            return;
        }
        final var title = NativeUiText.component(data.get("title").getAsString());
        final var detail = Component.literal(data.get("timer").getAsString());
        if (!KEY.isUnbound()) {
            detail.append("  ").append(KEY.getTranslatedKeyMessage()).append(" ")
                    .append(Component.translatable("key.viafabricplus-bedrock.matchmaking_exit"));
        }
        SystemToast.addOrUpdate(client.gui.toastManager(), QUEUE, title, detail);
        javaQueue = true;
    }

    private static void hide(final Minecraft client) {
        if (javaQueue) {
            SystemToast.forceHide(client.gui.toastManager(), QUEUE);
        }
        javaQueue = false;
    }

    static void tick() {
        while (KEY.consumeClick()) {
            if ((javaQueue || BedrockHudOverlays.shown(Kind.MATCHMAKING)) && !InputConstants.isKeyDown(InputConstants.KEY_F3)
                    && ClientPlayNetworking.canSend(Payload.TYPE)) {
                ClientPlayNetworking.send(Payload.INSTANCE);
            }
        }
    }

    public record Payload() implements CustomPacketPayload {
        static final Payload INSTANCE = new Payload();
        public static final Type<Payload> TYPE = new Type<>(Identifier.parse(MatchmakingPackets.EXIT_CHANNEL));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Payload> type() {
            return TYPE;
        }
    }

}
