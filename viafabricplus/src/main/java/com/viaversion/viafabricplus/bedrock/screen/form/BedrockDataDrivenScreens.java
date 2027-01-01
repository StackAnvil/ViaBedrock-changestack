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
package com.viaversion.viafabricplus.bedrock.screen.form;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.raphimc.viabedrock.api.model.DataDrivenScreenMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.DataDrivenScreenUi;

/**
 * Shows data-driven UI screens with the native OreUI form look. Registering the channel tells ViaBedrock to send screens
 * here instead of Java dialogs. Each edit goes back at once on {@code viabedrock:ddui/<screen>}.
 */
public final class BedrockDataDrivenScreens {

    private BedrockDataDrivenScreens() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(DataDrivenScreenPayload.TYPE, DataDrivenScreenPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
            ClientPlayNetworking.registerReceiver(DataDrivenScreenPayload.TYPE,
                (payload, _) -> client.execute(() -> accept(listener, payload.message()))));
    }

    static void accept(final ClientPacketListener listener, final DataDrivenScreenMessage message) {
        final Minecraft client = Minecraft.getInstance();
        if (!BedrockNativeForms.current(listener)) {
            return;
        }
        final var shown = client.gui.screen() instanceof BedrockDataDrivenScreen screen && screen.owner() == listener ? screen : null;
        if (message.form() == null) {
            if (shown != null && shown.screen() == message.screen()) {
                shown.closeFromBackend();
            }
            return;
        }
        if (shown != null && shown.screen() == message.screen()) {
            shown.update(message);
            return;
        }
        try {
            client.gui.setScreen(new BedrockDataDrivenScreen(listener, message));
        } catch (final RuntimeException error) {
            // The backend keeps the screen open; closing it reports the same cancel as Escape.
            ViaFabricPlusBedrock.impl().logger().warn("Could not show a Bedrock data-driven screen", error);
            send(listener, message.screen(), message.acknowledged() + 1, DataDrivenScreenMessage.CLOSE, null, null);
        }
    }

    static void send(final ClientPacketListener listener, final int screen, final long edit, final String operation,
                     final DataDrivenScreenUi.Binding binding, final Object value) {
        final CompoundTag payload = new CompoundTag();
        payload.putLong(DataDrivenScreenMessage.EDIT, edit);
        payload.putString(DataDrivenScreenMessage.OPERATION, operation);
        if (binding != null) {
            payload.putString("store", binding.dataStore());
            payload.putString("property", binding.property());
            payload.putString("path", binding.path());
        }
        switch (value) {
            case Boolean bool -> payload.putBoolean("value", bool);
            case Number number -> payload.putDouble("value", number.doubleValue());
            case String text -> payload.putString("value", text);
            case null, default -> {
            }
        }
        BedrockNativeForms.respond(listener, "ddui/" + screen, payload);
    }

}
