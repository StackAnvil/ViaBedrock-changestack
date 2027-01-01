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
package com.viaversion.viafabricplus.bedrock.screen.npc;

import net.raphimc.viabedrock.api.resourcepack.ui.NpcEditorState;
import net.raphimc.viabedrock.api.resourcepack.ui.NpcDialogueUi;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.raphimc.viabedrock.api.model.NativeNpcDialogueMessage;

/** Bind every scene and queued callback to the listener that received it, on direct and proxy routes. */
public final class BedrockNativeNpcs {

    private static BedrockNpcController active;

    private BedrockNativeNpcs() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(NativeNpcDialoguePayload.TYPE, NativeNpcDialoguePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NativeNpcEditorPayload.TYPE, NativeNpcEditorPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeNpcEditorPayload.TYPE,
                (payload, _) -> accept(listener, payload.message(), true)));
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeNpcDialoguePayload.TYPE,
                (payload, _) -> accept(listener, payload.message(), false)));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> disconnected(listener));
    }

    static boolean current(final BedrockNpcController controller) {
        return active == controller;
    }

    static boolean connected(final ClientPacketListener owner) {
        final var listener = Minecraft.getInstance().getConnection();
        return owner != null && listener == owner && owner.getConnection().isConnected();
    }

    static void disconnected(final ClientPacketListener owner) {
        if (active != null && active.ownedBy(owner)) {
            close(active);
        }
    }

    static void close(final BedrockNpcController controller) {
        if (active != controller) {
            return;
        }
        controller.retire();
        active = null;
        closeOwnedScreen(controller);
    }

    private static void closeOwnedScreen(final BedrockNpcController controller) {
        final var client = Minecraft.getInstance();
        if (controller != null && client.gui.screen() instanceof NativeUiSceneScreen screen && screen.controlledBy(controller)) {
            client.gui.setScreen(null);
        }
    }

    static void accept(final ClientPacketListener owner, final NativeNpcDialogueMessage message, final boolean editor) {
        final var client = Minecraft.getInstance();
        client.execute(() -> {
            if (!connected(owner)) {
                return;
            }
            if (message.inputs() == null) {
                if (active == null || !active.ownedBy(owner) || !active.identifier().equals(message.responseIdentifier())) {
                    return;
                }
                close(active);
                return;
            }
            // A replacement invalidates the old response identity even when the new scene is rejected.
            final var previous = active;
            if (previous != null) {
                previous.retire();
            }
            active = null;
            final BedrockNpcController next;
            try {
                // The client resolves the dialogue or editor inputs with its confirmed UI program.
                final var program = BedrockUiContext.program(message.context());
                if (program == null) {
                    throw new IllegalArgumentException("NPC dialogue belongs to another UI program");
                }
                final var resolver = new NpcDialogueUi(program);
                final var inputs = JsonParser.parseString(message.inputs()).getAsJsonObject();
                final var scene = editor ? resolver.resolve(new NpcEditorState(inputs)) : resolver.resolveDialogue(inputs);
                next = new BedrockNpcController(owner, BedrockNpcScene.parse(message.responseIdentifier(), scene.toString(),
                    editor ? message.inputs() : null), resolver);
            } catch (final RuntimeException error) {
                closeOwnedScreen(previous);
                BedrockNpcController.reject(owner, message.responseIdentifier());
                ViaFabricPlusBedrock.impl().logger().error("Invalid native NPC scene", error);
                return;
            }
            active = next;
            try {
                client.gui.setScreen(new NativeUiSceneScreen(next));
            } catch (final RuntimeException error) {
                next.failed(error);
            }
        });
    }

}
