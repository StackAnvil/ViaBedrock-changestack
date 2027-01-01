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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.settings.base.OptionalPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.protocol.storage.StockNotice;

/** Ordinary server notifications have no Java play packet. Recipe unlocks use Java's existing recipe route. */
record JavaToastPayload(String title, String content) implements CustomPacketPayload {

    private static final Type<JavaToastPayload> TYPE = new Type<>(Identifier.parse(StockNotice.TOAST_CHANNEL));
    private static final StreamCodec<RegistryFriendlyByteBuf, JavaToastPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, JavaToastPayload::title, ByteBufCodecs.STRING_UTF8, JavaToastPayload::content, JavaToastPayload::new);
    private static final SystemToast.SystemToastId SERVER_NOTICE = new SystemToast.SystemToastId(3000L);

    static void register() {
        OptionalPayload.register(TYPE, CODEC, JavaToastPayload.class, () -> !FeelFeature.NATIVE_TOASTS.enabled());
        ClientPlayConnectionEvents.INIT.register((listener, client) -> {
            if (FeelFeature.NATIVE_TOASTS.enabled()) {
                return;
            }
            ClientPlayNetworking.registerReceiver(TYPE, (payload, _) -> {
                if (client.getConnection() == listener && listener.getConnection().isConnected()) {
                    payload.show(client);
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) ->
                SystemToast.forceHide(client.gui.toastManager(), SERVER_NOTICE));
    }

    private void show(final Minecraft client) {
        final Component heading = NativeUiText.component(this.title.isEmpty() ? this.content : this.title);
        final Component message = this.title.isEmpty() || this.content.isEmpty() ? null : NativeUiText.component(this.content);
        client.gui.toastManager().addToast(new SystemToast(SERVER_NOTICE, heading, message));
    }

    @Override
    public Type<JavaToastPayload> type() {
        return TYPE;
    }

}
