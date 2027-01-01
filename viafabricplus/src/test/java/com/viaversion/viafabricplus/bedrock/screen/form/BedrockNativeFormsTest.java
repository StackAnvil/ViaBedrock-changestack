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

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.render.MixinNativeHudOverlays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.model.NativeFormMessage;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

final class BedrockNativeFormsTest {

    private static final String BUTTON_FORM = """
            {"type":"form","title":"","content":"","elements":[{"type":"button","text":"Open"}]}
            """;

    @Test
    void largeActionFormsCrossTheWireAsTheFormAndResolveTheBackendSceneLocally() {
        final String ui = """
                {"namespace":"server_form","third_party_server_screen":{"$screen_content":"server_form.main_screen_content"},
                 "main_screen_content":{"type":"grid","collection_name":"form_buttons","grid_item_template":"server_form.row"},
                 "row":{"type":"button","size":[100,20],"$pressed_button_name":"button.form_button_click","controls":[
                   {"caption":{"type":"label","text":"#form_button_text"}},
                   {"decoration":{"type":"label","visible":false,"text":"DECORATION"}}]}}
                """.replace("DECORATION", "x".repeat(8192));
        final var form = JsonParser.parseString("""
                {"type":"form","title":"Results","content":"","elements":[]}
                """).getAsJsonObject();
        for (int index = 0; index < 160; index++) {
            final var button = new JsonObject();
            button.addProperty("type", "button");
            button.addProperty("text", "Choice " + index);
            form.getAsJsonArray("elements").add(button);
        }
        final var backend = new ServerFormUi(new JsonUiProgram(List.of(Map.of(
            "ui/server_form.json", ui.getBytes(StandardCharsets.UTF_8)))));
        final var scene = backend.resolve(form);
        assertNotNull(scene);
        // The resolved scene exceeds the wire bound; the message carries only the form.
        assertTrue(scene.toString().getBytes(StandardCharsets.UTF_8).length > NativeFormMessage.MAX_PAYLOAD_BYTES);
        final int context = UiProgramFixtures.publish(new JsonUiProgram(List.of(Map.of(
            "ui/server_form.json", ui.getBytes(StandardCharsets.UTF_8)))));
        final var message = new NativeFormMessage(context, 7, form.toString());
        final var local = new ServerFormUi(BedrockUiContext.program(message.context()))
            .resolve(JsonParser.parseString(message.form()).getAsJsonObject());
        assertEquals(scene, local);
        final var rebuilt = BedrockFormScene.parse(local.toString());
        assertEquals(159, rebuilt.root().children().get(159).action());
        assertEquals("Choice 159", rebuilt.fallback().buttons().getLast().caption());
        assertThrows(IllegalArgumentException.class, () -> new NativeFormMessage(0, 7, form.toString()));
    }

    @Test
    void emptySelectionKeepsTheOverlayButLostResponseControlsTriggerFallback() {
        final String ui = """
                {"namespace":"server_form","third_party_server_screen":{"$screen_content":"server_form.body"},
                 "body":{"type":"collection_panel","collection_name":"form_buttons",
                   "property_bag":{"#none":[],"#collection_length":"#none"},
                   "factory":{"name":"rows","control_ids":{"button":"server_form.choice"}}},
                 "choice":{"type":"button","$pressed_button_name":"button.form_button_click"}}
                """;
        final var request = JsonParser.parseString("""
                {"type":"form","title":"Selection","content":"","elements":[{"type":"button","text":"Select"}]}
                """).getAsJsonObject();
        final var resolver = new ServerFormUi(List.of(Map.of("ui/server_form.json", ui.getBytes(StandardCharsets.UTF_8))));
        final var resolved = resolver.resolve(request);
        final var scene = BedrockFormScene.parse(resolved.toString());
        assertEquals(1, scene.fallback().sourceButtonCount());
        new BedrockFormController(null, 7, scene, null).validateResponseControls(List.of());

        final String active = ui.replace("[]", "[\"button\"]");
        final var other = new ServerFormUi(List.of(Map.of("ui/server_form.json", active.getBytes(StandardCharsets.UTF_8))));
        final var shown = BedrockFormScene.parse(other.resolve(request).toString());
        final var controller = new BedrockFormController(null, 8, shown, null);
        assertThrows(IllegalArgumentException.class, () -> controller.validateResponseControls(List.of()));
    }

    @Test
    void resolvedHostPolicyControlsTheHudForAuthoredAndFallbackForms() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var form = JsonParser.parseString("""
                {"type":"form","title":"Options","content":"","elements":[{"type":"button","text":"Open"}]}
                """).getAsJsonObject();
        final var game = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        MinecraftFixture.attachGui(game, gui);
        final var hud = new MixinNativeHudOverlays() {
        };
        final var extract = MixinNativeHudOverlays.class.getDeclaredMethod("underlyingHud",
                GuiGraphicsExtractor.class, CallbackInfo.class);
        extract.setAccessible(true);
        try (var _ = MinecraftFixture.use(game)) {
            for (final boolean renderBelow : List.of(false, true)) {
                final String ui = """
                        {"namespace":"server_form","third_party_server_screen":{
                          "$screen_content":"server_form.body","force_render_below":RENDER_BELOW},
                         "body":{"type":"button","size":[100,20],"collection_index":0,
                           "$pressed_button_name":"button.form_button_click"}}
                        """.replace("RENDER_BELOW", Boolean.toString(renderBelow));
                final var payload = new ServerFormUi(List.of(Map.of("ui/server_form.json", ui.getBytes(StandardCharsets.UTF_8))))
                        .resolve(form);
                assertNotNull(payload);
                final var scene = BedrockFormScene.parse(payload.toString());
                final var controller = new BedrockFormController(null, 7, scene, null);
                final var authored = new NativeUiSceneScreen(controller);
                when(gui.screen()).thenReturn(authored);
                final var authoredRender = new CallbackInfo("extractRenderState", true);
                extract.invoke(hud, null, authoredRender);
                assertEquals(!renderBelow, authoredRender.isCancelled());
                // Even a rejected renderer keeps the same screen policy in its usable fallback.
                payload.getAsJsonObject("root").addProperty("type", "unsupported_control");
                assertThrows(IllegalArgumentException.class, () -> BedrockFormScene.parse(payload.toString()));
                final var fallback = new BedrockFallbackFormScreen(null, 7, BedrockFormScene.fallback(payload.toString()));
                when(gui.screen()).thenReturn(fallback);
                final var fallbackRender = new CallbackInfo("extractRenderState", true);
                extract.invoke(hud, null, fallbackRender);
                assertEquals(!renderBelow, fallbackRender.isCancelled());
            }
            when(gui.screen()).thenReturn(mock(Screen.class));
            final var ordinaryRender = new CallbackInfo("extractRenderState", true);
            extract.invoke(hud, null, ordinaryRender);
            assertFalse(ordinaryRender.isCancelled());
        }
    }

    @Test
    void closeAcknowledgementUsesTheNegotiatedIdentifierEvenWhenTheFormNeverOpened() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var game = mock(Minecraft.class);
        MinecraftFixture.attachGui(game, mock(Gui.class));
        final var owner = mock(ClientPacketListener.class);
        final var transport = mock(Connection.class);
        when(owner.getConnection()).thenReturn(transport);
        when(transport.isConnected()).thenReturn(true);
        when(game.getConnection()).thenReturn(owner);
        try (var _ = MinecraftFixture.use(game)) {
            BedrockNativeForms.closeForm(owner, 17);
            final var response = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(owner).send(response.capture());
            assertEquals(NativeFormMessage.CLOSE_PREFIX + 17, response.getValue().id().toString());
        }
    }

    @Test
    void disconnectDuringExitDropsThePendingCloseAcknowledgement() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var game = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        MinecraftFixture.attachGui(game, gui);
        final var owner = mock(ClientPacketListener.class);
        final var transport = mock(Connection.class);
        when(owner.getConnection()).thenReturn(transport);
        when(transport.isConnected()).thenReturn(true);
        when(game.getConnection()).thenReturn(owner);
        final var screen = mock(NativeUiSceneScreen.class);
        when(gui.screen()).thenReturn(screen);
        final var removed = ArgumentCaptor.forClass(Runnable.class);
        when(screen.clearDialog(removed.capture())).thenReturn(true);
        try (var _ = MinecraftFixture.use(game)) {
            BedrockNativeForms.closeForm(owner, 17);
            when(transport.isConnected()).thenReturn(false);
            removed.getValue().run();
            verify(owner, never()).send(any());
        }
    }

    @Test
    void serverClearReachesAuthoredFormsAndRetiresFallbacksOnlyOnTheCurrentConnection() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var game = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        MinecraftFixture.attachGui(game, gui);
        final var owner = mock(ClientPacketListener.class);
        final var stale = mock(ClientPacketListener.class);
        final var transport = mock(Connection.class);
        when(owner.getConnection()).thenReturn(transport);
        when(transport.isConnected()).thenReturn(true);
        when(game.getConnection()).thenReturn(owner);
        final var authored = mock(NativeUiSceneScreen.class);
        when(gui.screen()).thenReturn(authored);
        try (var _ = MinecraftFixture.use(game)) {
            BedrockNativeForms.clearDialog(stale);
            verify(authored, never()).clearDialog();
            BedrockNativeForms.clearDialog(owner);
            verify(authored).clearDialog();
            when(gui.screen()).thenReturn(mock(Screen.class));
            BedrockNativeForms.clearDialog(owner);
            verify(gui, never()).setScreen(any());
            final var fallback = new BedrockFallbackFormScreen(owner, 7,
                new BedrockFormScene.Fallback("Options", "", 0, List.of()));
            assertFalse(fallback.clearDialog(stale));
            when(gui.screen()).thenReturn(fallback);
            BedrockNativeForms.clearDialog(owner);
            verify(gui).setScreen(null);
            verify(game, never()).setScreenAndShow(any());
            fallback.onClose();
            verify(owner, never()).send(any());
        }
    }

    @Test
    void cancellationIsSentOnceAfterExitUnlessTheServerAlreadyClosedTheForm() {
        try (var forms = mockStatic(BedrockNativeForms.class)) {
            final var dismissed = new BedrockFormController(null, 7, mock(BedrockFormScene.class), null);
            dismissed.cancel();
            forms.verifyNoInteractions();
            dismissed.finishExit();
            dismissed.finishExit();
            forms.verify(() -> BedrockNativeForms.respond(null, 7, -1));

            final var cleared = new BedrockFormController(null, 8, mock(BedrockFormScene.class), null);
            cleared.cancel();
            assertTrue(cleared.clearDialog());
            cleared.finishExit();
            forms.verifyNoMoreInteractions();
        }
    }

    @Test
    void serverClearedFormIgnoresLaterCancelAndActionWithoutSendingAnotherResponse() {
        final var owner = mock(ClientPacketListener.class);
        final var controller = new BedrockFormController(owner, 7, mock(BedrockFormScene.class), null);
        assertTrue(controller.clearDialog());
        controller.cancel();
        assertEquals(NativeUiController.Activation.STAY, controller.activate(mock(NativeUiScene.Node.class)));
        verify(owner, never()).send(any());
    }

    @Test
    void reconfigurationDropsQueuedFormsAndResponsesOnTheSameConnectedTransport() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var game = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        MinecraftFixture.attachGui(game, gui);
        final var transport = mock(Connection.class);
        final var oldSession = mock(ClientPacketListener.class);
        final var newSession = mock(ClientPacketListener.class);
        when(transport.isConnected()).thenReturn(true);
        when(oldSession.getConnection()).thenReturn(transport);
        when(newSession.getConnection()).thenReturn(transport);
        when(game.getConnection()).thenReturn(oldSession);
        final var queue = new LinkedBlockingDeque<Runnable>();
        doAnswer(call -> {
            queue.add(call.getArgument(0));
            return null;
        })
                .when(game).execute(any(Runnable.class));
        final var message = new NativeFormMessage(buttonFormProgram(), 7, BUTTON_FORM);
        try (var _ = MinecraftFixture.use(game)) {
            BedrockNativeForms.accept(oldSession, message);
            queue.removeFirst().run();
            // The form resolves on a worker and returns to the client thread to open.
            queue.poll(10, TimeUnit.SECONDS).run();
            verify(gui).setScreen(any(NativeUiSceneScreen.class));
            // Minecraft.setScreenAndShow draws one frame without the level, which flashed black behind the opening form.
            verify(game, never()).setScreenAndShow(any());
            clearInvocations(gui);
            BedrockNativeForms.accept(oldSession, message);
            BedrockNativeForms.accept(oldSession, new NativeFormMessage(message.context(), 7, "{}"));
            when(game.getConnection()).thenReturn(newSession);
            while (!queue.isEmpty()) {
                queue.removeFirst().run();
            }
            verify(gui, never()).setScreen(any());
            assertFalse(BedrockNativeForms.current(oldSession));
            assertTrue(BedrockNativeForms.current(newSession));
            BedrockNativeForms.respond(oldSession, 7, 0);
            BedrockNativeForms.fallback(oldSession, 7);
            verify(oldSession, never()).send(any());
            verify(newSession, never()).send(any());
            BedrockNativeForms.respond(newSession, 7, 1);
            final var response = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(newSession).send(response.capture());
            assertEquals(1, ((CompoundTag)
                    response.getValue().payload().orElseThrow()).getIntOr("button_id", -1));
        }
    }

    @Test
    void serverClearArrivingWhileTheFormResolvesKeepsThatFormClosedWithoutTheResponse() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var game = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        MinecraftFixture.attachGui(game, gui);
        final var owner = mock(ClientPacketListener.class);
        final var transport = mock(Connection.class);
        when(owner.getConnection()).thenReturn(transport);
        when(transport.isConnected()).thenReturn(true);
        when(game.getConnection()).thenReturn(owner);
        when(gui.screen()).thenReturn(mock(Screen.class));
        final var queue = new LinkedBlockingDeque<Runnable>();
        doAnswer(call -> {
            queue.add(call.getArgument(0));
            return null;
        })
                .when(game).execute(any(Runnable.class));
        final var message = new NativeFormMessage(buttonFormProgram(), 7, BUTTON_FORM);
        try (var _ = MinecraftFixture.use(game)) {
            BedrockNativeForms.accept(owner, message);
            queue.removeFirst().run();
            BedrockNativeForms.clearDialog(owner);
            queue.poll(10, TimeUnit.SECONDS).run();
            verify(gui, never()).setScreen(any());
            verify(owner, never()).send(any());

            // A form that arrives after the clear opens as usual.
            BedrockNativeForms.accept(owner, message);
            queue.removeFirst().run();
            queue.poll(10, TimeUnit.SECONDS).run();
            verify(gui).setScreen(any(NativeUiSceneScreen.class));
        }
    }

    private static int buttonFormProgram() {
        return UiProgramFixtures.publish(new JsonUiProgram(List.of(Map.of("ui/server_form.json", """
                {"namespace":"server_form","main_screen_content":{"type":"button","size":[100,100],"collection_index":0,
                 "$pressed_button_name":"button.form_button_click"}}
                """.getBytes(StandardCharsets.UTF_8)))));
    }

}
