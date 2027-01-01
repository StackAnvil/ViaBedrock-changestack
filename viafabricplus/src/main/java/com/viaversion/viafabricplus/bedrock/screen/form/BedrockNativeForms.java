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

import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenUpdates;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.model.NativeFormMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import com.viaversion.viaversion.libs.gson.JsonParser;

public final class BedrockNativeForms {

    private static final ExecutorService RESOLVER = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().daemon().name("Bedrock form resolver").factory());
    /** Counts clear-dialog packets on the client thread, so a form still resolving when one arrives stays closed. */
    private static int clears;

    private BedrockNativeForms() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(NativeFormPayload.TYPE, NativeFormPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NativeFormPayload.Close.TYPE, NativeFormPayload.Close.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) -> {
            ClientPlayNetworking.registerReceiver(NativeFormPayload.TYPE,
                (payload, _) -> accept(listener, payload.message()));
            ClientPlayNetworking.registerReceiver(NativeFormPayload.Close.TYPE,
                (payload, _) -> client.execute(() -> closeForm(listener, payload.token())));
        });
    }

    /**
     * Resolves a server form with the confirmed UI program, exactly as the backend resolved it to choose this path.
     * Without that program, the backend opens the ordinary form controls instead.
     * <p>
     * Resolving expands the form through the JSON UI program, which took about half of the frame that opened the first
     * form. It runs on one worker, so forms keep their arrival order, while the client thread keeps drawing; only the
     * screen opens on the client thread. A clear-dialog packet that arrives first drops the pending form, as it would
     * close the open form without a response.
     */
    static void accept(final ClientPacketListener owner, final NativeFormMessage message) {
        final Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            if (!current(owner)) {
                return;
            }
            if (heldByDeathScreen(owner, client, message)) {
                return;
            }
            final var program = BedrockUiContext.program(message.context());
            if (program == null) {
                fallback(owner, message.formId());
                return;
            }
            final int clearsAtArrival = clears;
            CompletableFuture.supplyAsync(() -> prepare(program, message), RESOLVER).whenComplete((prepared, error) ->
                client.execute(() -> {
                    if (!current(owner) || clears != clearsAtArrival) {
                        return;
                    }
                    // The player can die while the form resolves; the death screen then holds it as before.
                    if (heldByDeathScreen(owner, client, message)) {
                        return;
                    }
                    Throwable failure = error instanceof CompletionException wrapped ? wrapped.getCause() : error;
                    if (failure == null) {
                        try {
                            client.gui.setScreen(new NativeUiSceneScreen(prepared.controller(owner, message.formId())));
                            return;
                        } catch (final RuntimeException opening) {
                            failure = opening;
                        }
                    }
                    ViaFabricPlusBedrock.impl().logger().warn("Could not render native form; requesting its ordinary controls", failure);
                    fallback(owner, message.formId());
                }));
        });
    }

    private static boolean heldByDeathScreen(final ClientPacketListener owner, final Minecraft client, final NativeFormMessage message) {
        return owner instanceof BedrockDeathScreenUpdates.Owner deaths
            && deaths.bedrockDeathScreens().deferForm(client.player, () -> accept(owner, message));
    }

    /** Resolves and parses the form's scene off the client thread. */
    private static Prepared prepare(final JsonUiProgram program, final NativeFormMessage message) {
        final var resolver = new ServerFormUi(program);
        final var form = JsonParser.parseString(message.form()).getAsJsonObject();
        // Expanded scenes are local data, not another network message with the 1 MiB wire bound.
        final boolean custom = "custom_form".equals(form.get("type").getAsString());
        final var action = custom ? null : new BedrockActionFormSource(resolver, form, NativeUiImages::preload);
        final var scene = custom ? resolver.resolve(form) : action.resolve();
        if (scene == null) {
            throw new IllegalArgumentException("Unsupported native form");
        }
        if (custom) {
            final BedrockCustomFormState state = new BedrockCustomFormState(resolver, form, scene);
            return new Prepared(state.scene(), state, null, null);
        }
        final String source = scene.toString();
        return new Prepared(BedrockFormScene.parse(source), null, BedrockActionFormText.parse(source), action);
    }

    /** Called on the client thread after Java processes the server's clear-dialog packet. */
    public static void clearDialog(final ClientPacketListener owner) {
        if (!current(owner)) {
            return;
        }
        clears++;
        final Minecraft client = Minecraft.getInstance();
        final var screen = client.gui.screen();
        if (screen instanceof NativeUiSceneScreen authored) {
            authored.clearDialog();
        } else if (screen instanceof BedrockFallbackFormScreen fallback && fallback.clearDialog(owner)) {
            client.gui.setScreen(null);
        }
    }

    static void closeForm(final ClientPacketListener owner, final int token) {
        if (!current(owner)) {
            return;
        }
        clears++;
        final Runnable done = () -> respond(owner, "form_closed/" + token, new CompoundTag());
        final Minecraft client = Minecraft.getInstance();
        final var screen = client.gui.screen();
        if (screen instanceof NativeUiSceneScreen authored && authored.clearDialog(done)) {
            return;
        }
        if (screen instanceof BedrockFallbackFormScreen fallback && fallback.clearDialog(owner)) {
            client.gui.setScreen(null);
        }
        done.run();
    }

    static void fallback(final ClientPacketListener owner, final int formId) {
        final CompoundTag result = new CompoundTag();
        result.putBoolean("fallback", true);
        respond(owner, formId, result);
    }

    static boolean current(final ClientPacketListener owner) {
        final var listener = Minecraft.getInstance().getConnection();
        return owner != null && listener == owner && owner.getConnection().isConnected();
    }

    static void respond(final ClientPacketListener owner, final int formId, final int button) {
        if (!current(owner)) {
            return;
        }
        final CompoundTag result = new CompoundTag();
        if (button < 0) {
            result.putBoolean("exit", true);
        } else {
            result.putInt("button_id", button);
        }
        respond(owner, formId, result);
    }

    static void respond(final ClientPacketListener owner, final int formId, final CompoundTag result) {
        respond(owner, "form/" + formId, result);
    }

    static void respond(final ClientPacketListener owner, final String path, final CompoundTag result) {
        if (!current(owner)) {
            return;
        }
        owner.send(new ServerboundCustomClickActionPacket(Identifier.fromNamespaceAndPath("viabedrock", path), Optional.of(result)));
    }

    private record Prepared(BedrockFormScene scene, BedrockCustomFormState state, BedrockActionFormText text,
                            BedrockActionFormSource action) {
        BedrockFormController controller(final ClientPacketListener owner, final int formId) {
            return new BedrockFormController(owner, formId, this.scene, this.state, this.text, this.action);
        }
    }

}
