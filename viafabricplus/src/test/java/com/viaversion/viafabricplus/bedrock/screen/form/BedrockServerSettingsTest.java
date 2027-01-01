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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.model.ServerSettingsFormMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

final class BedrockServerSettingsTest {

    private static final String FORM = "{\"type\":\"custom_form\",\"title\":\"Realm Rules\",\"content\":[]}";

    @Test
    void leavingOptionsDiscardsThePreviewWithoutAnsweringItsForm() throws Exception {
        final var screen = mock(Screen.class);
        final var rows = new ArrayDeque<Button>();
        try (var fixture = new Fixture();
             var _ = MinecraftFixture.use(fixture.game)) {
            BedrockServerSettings.open(screen, rows::add);
            BedrockServerSettings.open(screen, rows::add);
            assertEquals("viabedrock:server_settings", fixture.sent().getFirst().id().toString());
            assertTrue(rows.isEmpty());

            BedrockServerSettings.accept(fixture.owner, new ServerSettingsFormMessage(0, 7, FORM));
            BedrockServerSettings.accept(fixture.owner, new ServerSettingsFormMessage(0, 8, FORM));
            while (!fixture.queue.isEmpty()) {
                fixture.queue.removeFirst().run();
            }
            assertEquals(1, rows.size());
            assertEquals("Realm Rules", rows.removeFirst().getMessage().getString());

            BedrockServerSettings.close(screen);
            final var answers = fixture.sent();
            assertEquals(1, answers.size());
            assertEquals("viabedrock:server_settings/dismiss", answers.getFirst().id().toString());
            assertTrue(answers.getFirst().payload().isEmpty());
            BedrockServerSettings.accept(fixture.owner, new ServerSettingsFormMessage(0, 9, FORM));
            while (!fixture.queue.isEmpty()) {
                fixture.queue.removeFirst().run();
            }
            assertTrue(rows.isEmpty());
        } finally {
            BedrockServerSettings.close(screen);
        }
    }

    @Test
    void selectingServerRequestsFreshValuesOnEachVisitWithoutAddingAnotherRow() throws Exception {
        final var screen = mock(Screen.class);
        final var rows = new ArrayDeque<Button>();
        try (var fixture = new Fixture();
             var _ = MinecraftFixture.use(fixture.game)) {
            when(fixture.game.gui.screen()).thenReturn(screen);
            BedrockServerSettings.open(screen, rows::add);
            fixture.sent();
            BedrockServerSettings.accept(fixture.owner, new ServerSettingsFormMessage(0, 7, FORM));
            fixture.queue.removeFirst().run();
            for (int id : new int[]{8, 9}) {
                BedrockServerSettings.select(screen);
                assertEquals("viabedrock:server_settings", fixture.sent().getFirst().id().toString());
                BedrockServerSettings.accept(fixture.owner, new ServerSettingsFormMessage(0, id, FORM));
                fixture.queue.removeFirst().run();
                assertEquals("viabedrock:server_settings/" + id, fixture.sent().getFirst().id().toString());
                assertEquals(1, rows.size());
            }
        } finally {
            BedrockServerSettings.close(screen);
        }
    }

    @Test
    void leavingTheSettingsFormSubmitsItsValuesOnceAndReturnsToTheSettingsScreen() throws Exception {
        final var settings = mock(Screen.class);
        final var state = mock(BedrockCustomFormState.class);
        final var values = new CompoundTag();
        values.putBoolean("0", true);
        when(state.scene()).thenReturn(mock(BedrockFormScene.class));
        when(state.response()).thenReturn(values);
        try (var fixture = new Fixture();
             var _ = MinecraftFixture.use(fixture.game)) {
            final var controller = BedrockFormController.serverSettings(fixture.owner, 7, state, settings);
            assertEquals(NativeUiController.Activation.REPLACED, controller.dismiss());
            assertEquals(NativeUiController.Activation.REPLACED, controller.dismiss());
            verify(fixture.game.gui, times(2)).setScreen(settings);
            // Minecraft.setScreenAndShow draws one frame without the level, which flashed black behind the settings screen.
            verify(fixture.game, never()).setScreenAndShow(any());
            final var answers = fixture.sent();
            assertEquals(1, answers.size());
            assertEquals("viabedrock:server_settings/7", answers.getFirst().id().toString());
            assertEquals(values, answers.getFirst().payload().orElseThrow());
        }
    }

    private static final class Fixture implements AutoCloseable {
        final Minecraft game = mock(Minecraft.class);
        final ClientPacketListener owner = mock(ClientPacketListener.class);
        final ArrayDeque<Runnable> queue = new ArrayDeque<>();

        Fixture() throws Exception {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            MinecraftFixture.attachGui(this.game, mock(Gui.class));
            this.game.level = mock(ClientLevel.class);
            final var transport = mock(Connection.class);
            when(transport.isConnected()).thenReturn(true);
            when(this.owner.getConnection()).thenReturn(transport);
            when(this.game.getConnection()).thenReturn(this.owner);
            doAnswer(call -> {
                this.queue.add(call.getArgument(0));
                return null;
            }).when(this.game).execute(any(Runnable.class));
            final var active = BedrockInputPermissions.class.getDeclaredField("active");
            active.setAccessible(true);
            active.setBoolean(null, true);
        }

        @Override
        public void close() {
            BedrockInputPermissions.clear();
        }

        List<ServerboundCustomClickActionPacket> sent() {
            final var packets = ArgumentCaptor.forClass(ServerboundCustomClickActionPacket.class);
            verify(this.owner, atLeast(0)).send(packets.capture());
            clearInvocations(this.owner);
            return packets.getAllValues();
        }
    }

}
