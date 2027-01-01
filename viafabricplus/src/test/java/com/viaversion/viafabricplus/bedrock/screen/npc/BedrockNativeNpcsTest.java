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

import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.model.NativeNpcDialogueMessage;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockNativeNpcsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void ignoresDelayedClosesAndCallbacksFromReplacedConversations() throws Exception {
        try (var harness = new Harness()) {
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(1, 177), false);
            harness.run();
            final var first = (NativeUiSceneScreen) harness.screen.get();
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(2, 255), false);
            harness.run();
            final var second = harness.screen.get();
            assertNotSame(first, second);
            first.onClose();
            assertSame(second, harness.screen.get());
            verify(harness.owner, never()).send(any());
            BedrockNativeNpcs.accept(harness.listener, new NativeNpcDialogueMessage(1, "viabedrock:npc/1", null), false);
            harness.run();
            assertSame(second, harness.screen.get());
            BedrockNativeNpcs.accept(harness.listener, new NativeNpcDialogueMessage(1, "viabedrock:npc/2", null), false);
            harness.run();
            assertNull(harness.screen.get());
            verify(harness.owner, never()).send(any());
        }
    }

    @Test
    void doesNotCloseAnUnrelatedScreenAndDropsOldConnectionCallbacks() throws Exception {
        try (var harness = new Harness()) {
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(1, 177), false);
            harness.run();
            final var unrelated = mock(Screen.class);
            harness.screen.set(unrelated);
            BedrockNativeNpcs.accept(harness.listener, new NativeNpcDialogueMessage(1, "viabedrock:npc/1", null), false);
            harness.run();
            assertSame(unrelated, harness.screen.get());
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(2, 255), false);
            final var reconfigured = mock(ClientPacketListener.class);
            when(reconfigured.getConnection()).thenReturn(harness.owner);
            when(harness.game.getConnection()).thenReturn(reconfigured);
            harness.run();
            assertSame(unrelated, harness.screen.get());
            verify(harness.owner, never()).send(any());
            BedrockNativeNpcs.accept(reconfigured, BedrockNpcConversationTest.message(2, 255), false);
            harness.run();
            final var current = harness.screen.get();
            assertNotSame(unrelated, current);
            BedrockNativeNpcs.disconnected(harness.listener);
            assertSame(current, harness.screen.get());
            BedrockNativeNpcs.disconnected(reconfigured);
            assertNull(harness.screen.get());
            verify(harness.owner, never()).send(any());
        }
    }

    @Test
    void sendsOneExitForUserCancellationAndDoesNotSendOneForServerClose() throws Exception {
        try (var harness = new Harness()) {
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(1, 177), false);
            harness.run();
            final var screen = (NativeUiSceneScreen) harness.screen.get();
            screen.onClose();
            screen.onClose();
            final var response = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(harness.owner).send(response.capture());
            assertEquals("viabedrock:npc/1", response.getValue().id().toString());
            assertTrue(((CompoundTag) response.getValue().payload().orElseThrow()).getBooleanOr("exit", false));
            assertNull(harness.screen.get());
        }
    }

    @Test
    void rejectedReplacementRetiresOldCallbacksAndAllowsTheNextValidScene() throws Exception {
        try (var harness = new Harness()) {
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(1, 177), false);
            harness.run();
            final var first = (NativeUiSceneScreen) harness.screen.get();
            final var invalid = BedrockNpcConversationTest.message(2, 256);
            BedrockNativeNpcs.accept(harness.listener, invalid, false);
            harness.run();
            assertNull(harness.screen.get());
            first.onClose();
            final var response = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(harness.owner).send(response.capture());
            assertEquals(invalid.responseIdentifier(), response.getValue().id().toString());
            assertTrue(((CompoundTag) response.getValue().payload().orElseThrow()).getBooleanOr("exit", false));
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(3, 255), false);
            harness.run();
            final var next = harness.screen.get();
            first.onClose();
            BedrockNativeNpcs.accept(harness.listener, new NativeNpcDialogueMessage(invalid.context(), invalid.responseIdentifier(), null), false);
            harness.run();
            assertSame(next, harness.screen.get());
            verify(harness.owner).send(any());
        }
    }

    @Test
    void rejectionAndDisconnectOnlyCloseTheScreenTheyOwn() throws Exception {
        try (var harness = new Harness()) {
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(1, 177), false);
            harness.run();
            final var first = (NativeUiSceneScreen) harness.screen.get();
            final var unrelated = mock(Screen.class);
            harness.screen.set(unrelated);
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(2, -2), false);
            harness.run();
            assertSame(unrelated, harness.screen.get());
            first.onClose();
            final var response = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(harness.owner).send(response.capture());
            assertEquals(BedrockNpcConversationTest.message(2).responseIdentifier(), response.getValue().id().toString());

            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(3, 255), false);
            harness.run();
            final var next = (NativeUiSceneScreen) harness.screen.get();
            BedrockNativeNpcs.disconnected(mock(ClientPacketListener.class));
            assertSame(next, harness.screen.get());
            BedrockNativeNpcs.disconnected(harness.listener);
            assertNull(harness.screen.get());
            next.onClose();
            verify(harness.owner).send(any());
        }
    }

    @Test
    void screenInitializationFailureDoesNotCloseAnUnrelatedScreen() throws Exception {
        try (var harness = new Harness()) {
            final var unrelated = mock(Screen.class);
            harness.screen.set(unrelated);
            doThrow(new IllegalStateException()).when(harness.game.gui).setScreen(any(NativeUiSceneScreen.class));
            BedrockNativeNpcs.accept(harness.listener, BedrockNpcConversationTest.message(1, 177), false);
            harness.run();
            assertSame(unrelated, harness.screen.get());
            final var response = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(harness.owner).send(response.capture());
            assertTrue(((CompoundTag) response.getValue().payload().orElseThrow()).getBooleanOr("exit", false));
            BedrockNativeNpcs.disconnected(harness.listener);
            assertSame(unrelated, harness.screen.get());
            verify(harness.owner).send(any());
        }
    }

    @Test
    void editorUpdatesUseTypedResponsesAndNestedDismissPreservesTheSession() throws Exception {
        try (var harness = new Harness()) {
            BedrockNativeNpcs.accept(harness.listener, editorMessage(), true);
            harness.run();
            final var controller = activeController();
            assertTrue(controller.setText(1, "first\nsecond"));
            controller.activate(command(controller.root(), "button.dialog_button"));
            controller.refresh();
            assertEquals(NativeUiController.Activation.STAY, controller.dismiss());
            controller.refresh();
            assertTrue(controller.current());
            controller.activate(command(controller.root(), "button.advanced_settings"));
            controller.refresh();
            assertTrue(controller.setText(2, "say first\nsay second"));
            assertEquals(NativeUiController.Activation.STAY, controller.dismiss());
            controller.refresh();
            assertEquals(NativeUiController.Activation.CLOSE, controller.dismiss());
            controller.dismiss();
            final var packets = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(harness.owner, times(4)).send(packets.capture());
            final var responses = packets.getAllValues().stream()
                    .map(packet -> (CompoundTag) packet.payload().orElseThrow()).toList();
            assertEquals(5, responses.get(0).getIntOr("edit_type", -1));
            assertEquals("first\nsecond", responses.get(0).getStringOr("data", ""));
            final var actions = JsonParser.parseString(responses.get(1).getStringOr("data", "")).getAsJsonArray();
            assertEquals("say first\nsay second\n", actions.get(0).getAsJsonObject().get("text").getAsString());
            assertEquals(2, actions.get(0).getAsJsonObject().getAsJsonArray("data").size());
            assertTrue(responses.get(3).getBooleanOr("exit", false));
            assertFalse(controller.current());
        }
    }

    @Test
    void editorRejectsOldSceneControlsAndRetiresWithoutSavingOnServerClose() throws Exception {
        try (var harness = new Harness()) {
            BedrockNativeNpcs.accept(harness.listener, editorMessage(), true);
            harness.run();
            final var controller = activeController();
            controller.activate(command(controller.root(), "button.advanced_settings"));
            controller.refresh();
            final var oldDelete = command(controller.root(), "button.delete_action");
            controller.activate(command(controller.root(), "button.add_command"));
            controller.refresh();
            controller.activate(oldDelete);
            assertDoesNotThrow(() -> controller.setText(2, "retained first action"));
            BedrockNativeNpcs.accept(harness.listener, new NativeNpcDialogueMessage(1, controller.identifier(), null), true);
            harness.run();
            controller.cancel();
            assertEquals(NativeUiController.Activation.STAY, controller.dismiss());
            assertFalse(controller.setText(0, "late"));
            verify(harness.owner, never()).send(any());
            assertNull(harness.screen.get());
        }
    }

    private static BedrockNpcController activeController() throws Exception {
        final var field = BedrockNativeNpcs.class.getDeclaredField("active");
        field.setAccessible(true);
        return (BedrockNpcController) field.get(null);
    }

    private static NativeUiScene.Node command(final NativeUiScene.Node root, final String name) {
        if (name.equals(root.string("command", "")) && root.interactive()) {
            return root;
        }
        for (final var child : root.children()) {
            final var result = findCommand(child, name);
            if (result != null) {
                return result;
            }
        }
        throw new AssertionError("Missing editor command " + name);
    }

    private static NativeUiScene.Node findCommand(final NativeUiScene.Node root, final String name) {
        if (name.equals(root.string("command", "")) && root.interactive()) {
            return root;
        }
        for (final var child : root.children()) {
            final var result = findCommand(child, name);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    private static NativeNpcDialogueMessage editorMessage() {
        final var source = JsonParser.parseString("""
                {"response_id":"viabedrock:npc/42","unique_id":-23,"name":"Editor","dialogue":"text",
                 "skin_index":0,"commands_enabled":true,"education":false,
                 "actor_data":{"skin_list":[{"variant":0}]},
                 "actions":[{"button_name":"Choice","type":1,"mode":0,"text":"say initial","data":[]}]}
                """).getAsJsonObject();
        // The client resolves the editor source with its confirmed default program.
        return new NativeNpcDialogueMessage(UiProgramFixtures.defaultContext(), source.get("response_id").getAsString(), source.toString());
    }

    private static final class Harness implements AutoCloseable {
        private final Minecraft game = mock(Minecraft.class);
        private final Connection owner = mock(Connection.class);
        private final ClientPacketListener listener = mock(ClientPacketListener.class);
        private final AtomicReference<Screen> screen = new AtomicReference<>();
        private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
        private final MockedStatic<Minecraft> singleton;
        private final MockedStatic<ViaFabricPlusBedrock> addon;

        private Harness() throws Exception {
            when(this.game.getConnection()).thenReturn(this.listener);
            when(this.listener.getConnection()).thenReturn(this.owner);
            doAnswer(call -> {
                this.owner.send(call.getArgument(0));
                return null;
            })
                    .when(this.listener).send(any());
            when(this.owner.isConnected()).thenReturn(true);
            final var gui = mock(Gui.class);
            final var field = Minecraft.class.getField("gui");
            field.setAccessible(true);
            field.set(this.game, gui);
            when(gui.screen()).thenAnswer(_ -> this.screen.get());
            doAnswer(call -> {
                this.queue.add(call.getArgument(0));
                return null;
            }).when(this.game).execute(any(Runnable.class));
            doAnswer(call -> {
                this.screen.set(call.getArgument(0));
                return null;
            }).when(gui).setScreen(any());
            this.singleton = mockStatic(Minecraft.class);
            this.singleton.when(Minecraft::getInstance).thenReturn(this.game);
            this.addon = mockStatic(ViaFabricPlusBedrock.class);
            final var implementation = mock(ViaFabricPlusBedrock.class);
            when(implementation.logger()).thenReturn(mock(Logger.class));
            this.addon.when(ViaFabricPlusBedrock::impl).thenReturn(implementation);
        }

        private void run() {
            this.queue.removeFirst().run();
        }

        @Override
        public void close() {
            BedrockNativeNpcs.disconnected(this.listener);
            while (!this.queue.isEmpty()) {
                this.run();
            }
            this.addon.close();
            this.singleton.close();
            // Minecraft.setScreenAndShow draws one frame without the level, which flashed black behind NPC scenes.
            verify(this.game, never()).setScreenAndShow(any());
        }
    }

}
