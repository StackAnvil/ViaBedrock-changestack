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
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.model.ServerSettingsFormMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;

/**
 * Native Bedrock requests the server settings form each time its settings screen opens and shows the form there.
 * The Java options screen takes that role: opening it requests the form, a row opens the form when it arrives, and
 * leaving the form submits it. Leaving a preview unanswered sends no Bedrock reply.
 */
public final class BedrockServerSettings {

    static final Component FALLBACK_TITLE = Component.translatable("screen.viafabricplus.bedrock_server_settings");
    private static Screen settings;
    private static Consumer<Button> addRow;
    private static ClientPacketListener owner;
    private static ServerSettingsFormMessage form;
    private static boolean opening;
    private static boolean answered;

    private BedrockServerSettings() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ServerSettingsFormPayload.TYPE, ServerSettingsFormPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(ServerSettingsFormPayload.TYPE,
                (payload, _) -> accept(listener, payload.message())));
    }

    /** Requests the form once for each settings screen of a Bedrock world. Later layout passes reuse that request. */
    public static void open(final Screen screen, final Consumer<Button> addButton) {
        if (settings == screen) {
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        final ClientPacketListener listener = client.getConnection();
        if (client.level == null || listener == null || !BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        settings = screen;
        addRow = addButton;
        owner = listener;
        form = null;
        opening = false;
        answered = false;
        request(listener);
    }

    private static void request(final ClientPacketListener listener) {
        listener.send(new ServerboundCustomClickActionPacket(Identifier.parse(ServerSettingsFormMessage.REQUEST_IDENTIFIER), Optional.empty()));
    }

    /** Retire the preview so a late reply cannot add a row after the screen closes. */
    public static void close(final Screen screen) {
        if (screen != settings) {
            return;
        }
        if (!answered && BedrockNativeForms.current(owner)) {
            owner.send(new ServerboundCustomClickActionPacket(Identifier.parse(ServerSettingsFormMessage.DISMISS_IDENTIFIER), Optional.empty()));
        }
        settings = null;
        addRow = null;
        owner = null;
        form = null;
    }

    static void accept(final ClientPacketListener listener, final ServerSettingsFormMessage message) {
        final Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            if (listener != owner || settings == null || form != null || !BedrockNativeForms.current(listener)) {
                return;
            }
            form = message;
            final Screen screen = settings;
            if (opening) {
                opening = false;
                if (client.gui.screen() == screen) {
                    show(screen);
                }
                return;
            }
            addRow.accept(Button.builder(title(message), _ -> select(screen)).width(310).build());
        });
    }

    static void select(final Screen screen) {
        if (screen != settings || !BedrockNativeForms.current(owner)) {
            return;
        }
        // The Server page gets its own request on each visit. Leave the row usable if the server stays silent.
        opening = true;
        answered = false;
        form = null;
        request(owner);
    }

    static void show(final Screen screen) {
        if (screen != settings || form == null || answered) {
            return;
        }
        answered = true;
        final Minecraft client = Minecraft.getInstance();
        final var program = BedrockUiContext.program(form.context());
        if (program != null) {
            try {
                final var resolver = new ServerFormUi(program);
                final JsonObject source = JsonParser.parseString(form.form()).getAsJsonObject();
                final var scene = resolver.resolve(source);
                if (scene != null) {
                    final var state = new BedrockCustomFormState(resolver, source, scene);
                    client.gui.setScreen(new NativeUiSceneScreen(
                        BedrockFormController.serverSettings(owner, form.formId(), state, screen)));
                    return;
                }
            } catch (final RuntimeException error) {
                ViaFabricPlusBedrock.impl().logger().warn("Could not render native server settings; requesting its ordinary controls", error);
            }
        }
        fallback(owner, form.formId());
    }

    static String path(final int formId) {
        return "server_settings/" + formId;
    }

    static void respond(final ClientPacketListener listener, final int formId, final CompoundTag result) {
        BedrockNativeForms.respond(listener, path(formId), result);
    }

    static void fallback(final ClientPacketListener listener, final int formId) {
        final CompoundTag result = new CompoundTag();
        result.putBoolean("fallback", true);
        respond(listener, formId, result);
    }

    private static Component title(final ServerSettingsFormMessage message) {
        try {
            final var title = JsonParser.parseString(message.form()).getAsJsonObject().get("title");
            if (title != null && title.isJsonPrimitive() && !title.getAsString().isBlank()) {
                return Component.literal(title.getAsString());
            }
        } catch (final RuntimeException _) {
            // The backend validated this form; an unreadable title keeps the generic label.
        }
        return FALLBACK_TITLE;
    }

}
