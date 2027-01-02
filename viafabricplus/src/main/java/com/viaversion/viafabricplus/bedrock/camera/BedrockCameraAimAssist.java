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
package com.viaversion.viafabricplus.bedrock.camera;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.raphimc.viabedrock.api.model.CameraAimAssistActivation;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.HitResult;
import net.raphimc.viabedrock.api.model.CameraAimAssistClientState;
import net.raphimc.viabedrock.api.model.CameraAimAssistFrame.Angles;
import net.raphimc.viabedrock.api.model.CameraAimAssistMessage;
import net.raphimc.viabedrock.api.model.CameraAimAssistView;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.protocol.model.Position3f;

import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;

import java.util.UUID;

/** Connection-scoped catalog, actor bindings and aim selection. */
public final class BedrockCameraAimAssist {

    private static long sentView = -1;
    private static boolean sentAllowed;
    private static boolean sentFront;
    private static final CameraAimAssistClientState STATE = new CameraAimAssistClientState();
    private static final BedrockAimSelection AIM = new BedrockAimSelection();

    private BedrockCameraAimAssist() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(StrafePointerPayload.TYPE, StrafePointerPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(StrafePointerPayload.TYPE,
                (_, _) -> BedrockCameraControls.selectStrafe());
        PayloadTypeRegistry.serverboundPlay().register(CameraAimAssistControlPayload.TYPE, CameraAimAssistControlPayload.CODEC);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            AIM.update(STATE, client.player, client.level);
            final var view = STATE.view();
            if (client.player == null || client.getConnection() == null || view == null) {
                return;
            }
            final var perspective = client.options.getCameraType();
            final boolean allowed = CameraAimAssistActivation.allowed(view.camera(), perspective.isFirstPerson());
            final boolean front = view.camera() == null && perspective == CameraType.THIRD_PERSON_FRONT;
            if (STATE.viewSequence() != sentView || allowed != sentAllowed || front != sentFront) {
                ClientPlayNetworking.send(new CameraAimAssistControlPayload(
                        new CameraAimAssistActivation.Control(STATE.viewSequence(), allowed, front)));
                sentFront = front;
                sentView = STATE.viewSequence();
                sentAllowed = allowed;
            }
        });
    }

    public static void accept(final Connection connection, final CameraAimAssistMessage message) {
        final long generation = STATE.generation();
        Minecraft.getInstance().execute(() -> {
            final var listener = Minecraft.getInstance().getConnection();
            if (STATE.generation() == generation && connection.isConnected()
                    && listener != null && listener.getConnection() == connection) {
                STATE.accept(generation, message);
                AIM.invalidate(STATE);
            }
        });
    }

    public static void extractHighlight(final ParticlesRenderState state, final Camera camera) {
        AIM.extract(Minecraft.getInstance().player, state, camera);
    }

    public static HitResult pick(final LocalPlayer player, final HitResult original) {
        return AIM.pick(player, original);
    }

    static Angles steering(final LocalPlayer player, final CameraAimAssistView view) {
        return view.camera() == null || view.controlScheme() == null ? null
                : AIM.steering(player, view.camera().preset().name(), view.controlScheme());
    }

    public static Position3f assistedTarget(final UserConnection user) {
        return AIM.target(user);
    }

    public static CameraAimAssistView view() {
        return STATE.view();
    }

    public static CameraAimAssistMessage.Binding binding(final UUID actor) {
        return STATE.binding(actor, BedrockActorState::lifetime);
    }

    public static void clear() {
        STATE.clear();
        AIM.clear();
        BedrockCameraControls.resetPointer();
        sentView = -1;
        sentAllowed = false;
        sentFront = false;
    }

}
