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
package com.viaversion.viafabricplus.bedrock.screen.container;

import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Field;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerInventoryAdmissionTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        NativePlayerPresentationTest.bootstrap();
    }

    @Test
    void playerInventoryLeavesGameplayVisibleUntilItsOwnAcknowledgement() throws Exception {
        try (var f = new Fixture()) {
            assertFalse(BedrockPlayerInventory.admit(f.screen));
            assertNull(f.gui.screen());
            verify(f.gui, never()).setScreen(any());
            assertFalse(BedrockPlayerInventory.admit(f.screen));
            assertEquals(2, f.sent.size());
            assertEquals(f.sent.getFirst().request().opening(), f.sent.getLast().request().opening());
            assertTrue(f.sent.getFirst().deferred());
            final long opening = f.sent.getFirst().request().opening();
            BedrockPlayerInventory.ready(f.owner, opening + 1);
            verify(f.gui, never()).setScreen(any());
            BedrockPlayerInventory.ready(f.owner, opening);
            verify(f.gui).setScreen(f.screen);
            BedrockPlayerInventory.ready(f.owner, opening);
            verify(f.gui, times(1)).setScreen(f.screen);
        }
    }

    @Test
    void chatOrPauseCancelsPendingAdmissionWithoutLateScreenReplacement() throws Exception {
        try (var f = new Fixture()) {
            assertFalse(BedrockPlayerInventory.admit(f.screen));
            final long opening = f.sent.getFirst().request().opening();
            final var other = mock(Screen.class);
            assertTrue(BedrockPlayerInventory.admit(other));
            assertEquals(2, f.sent.size());
            assertFalse(f.sent.getLast().request().open());
            assertEquals(opening, f.sent.getLast().request().opening());
            when(f.gui.screen()).thenReturn(other);
            BedrockPlayerInventory.ready(f.owner, opening);
            when(f.gui.screen()).thenReturn(null);
            BedrockPlayerInventory.ready(f.owner, opening);
            verify(f.gui, never()).setScreen(any());
        }
    }

    @Test
    void aLatePreparedInventoryCannotReplaceTheNewerRequest() throws Exception {
        try (var f = new Fixture();
             var nativeInventory = mockStatic(BedrockNativePlayerInventory.class)) {
            final List<Runnable> completions = new ArrayList<>();
            nativeInventory.when(() -> BedrockNativePlayerInventory.prepareOpening(eq(f.owner), anyLong(), any()))
                    .thenAnswer(call -> completions.add(call.getArgument(2)));
            assertFalse(BedrockPlayerInventory.admit(f.screen));
            BedrockPlayerInventory.ready(f.owner, f.sent.getFirst().request().opening());
            verify(f.gui, never()).setScreen(any());
            assertTrue(BedrockPlayerInventory.admit(mock(Screen.class)));
            assertFalse(BedrockPlayerInventory.admit(f.screen));
            BedrockPlayerInventory.ready(f.owner, f.sent.getLast().request().opening());
            completions.getFirst().run();
            verify(f.gui, never()).setScreen(any());
            completions.getLast().run();
            verify(f.gui).setScreen(f.screen);
        }
    }

    @Test
    void initializationRedirectKeepsTheAcknowledgedOpeningInsteadOfClosingAndRequestingAgain() throws Exception {
        try (var f = new Fixture()) {
            final var redirected = mock(AbstractContainerScreen.class);
            doReturn(f.menu).when(redirected).getMenu();
            field(Player.class, "containerMenu").set(f.player, f.menu);
            doAnswer(_ -> {
                when(f.gui.screen()).thenReturn(redirected);
                BedrockPlayerInventory.installed();
                return null;
            }).when(f.gui).setScreen(f.screen);
            assertFalse(BedrockPlayerInventory.admit(f.screen));
            final long opening = f.sent.getFirst().request().opening();
            BedrockPlayerInventory.ready(f.owner, opening);
            assertEquals(1, f.sent.size());
            assertEquals(opening, BedrockPlayerInventory.opening(f.owner, f.menu));
            assertSame(redirected, f.lifecycle.close(f.owner, opening));
        }
    }

    @Test
    void replacementPlayerMenuRetiresPendingAdmissionBeforeItsAcknowledgementCanDisplayTheOldScreen() throws Exception {
        try (var f = new Fixture()) {
            assertFalse(BedrockPlayerInventory.admit(f.screen));
            final long opening = f.sent.getFirst().request().opening();
            field(Player.class, "inventoryMenu").set(f.player, mock(InventoryMenu.class));
            BedrockPlayerInventory.ready(f.owner, opening);
            verify(f.gui, never()).setScreen(any());
            BedrockPlayerInventory.installed();
            assertEquals(2, f.sent.size());
            assertFalse(f.sent.getLast().request().open());
            assertEquals(opening, f.sent.getLast().request().opening());
            assertNull(BedrockPlayerInventory.pendingScreen(f.owner));
        }
    }

    private static Field field(final Class<?> type, final String name) throws Exception {
        final var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static final class Fixture implements AutoCloseable {
        private final Minecraft game = mock(Minecraft.class);
        private final LocalPlayer player = mock(LocalPlayer.class);
        private final InventoryMenu menu = mock(InventoryMenu.class);
        private final ClientPacketListener owner = mock(ClientPacketListener.class);
        private final Gui gui = mock(Gui.class);
        private final AbstractContainerScreen<?> screen = mock(AbstractContainerScreen.class);
        private final List<PlayerInventoryScreenRequestPayload> sent = new ArrayList<>();
        private final MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class);
        private final MockedStatic<ClientPlayNetworking> network = mockStatic(ClientPlayNetworking.class);
        private final PlayerInventoryScreenLifecycle<ClientPacketListener, Screen, InventoryMenu> lifecycle;

        @SuppressWarnings("unchecked")
        private Fixture() throws Exception {
            this.singleton.when(Minecraft::getInstance).thenReturn(this.game);
            when(this.game.getConnection()).thenReturn(this.owner);
            doReturn(this.menu).when(this.screen).getMenu();
            field(Minecraft.class, "player").set(this.game, this.player);
            field(Minecraft.class, "gui").set(this.game, this.gui);
            field(Player.class, "inventoryMenu").set(this.player, this.menu);
            this.lifecycle = (PlayerInventoryScreenLifecycle<ClientPacketListener, Screen, InventoryMenu>) field(BedrockPlayerInventory.class, "SCREENS").get(null);
            this.lifecycle.begin(this.owner);
            this.network.when(() -> ClientPlayNetworking.canSend(PlayerInventoryScreenRequestPayload.TYPE)).thenReturn(true);
            this.network.when(() -> ClientPlayNetworking.canSend(PlayerInventoryScreenRequestPayload.DEFERRED_TYPE)).thenReturn(true);
            this.network.when(() -> ClientPlayNetworking.send(any(PlayerInventoryScreenRequestPayload.class))).thenAnswer(call -> {
                this.sent.add(call.getArgument(0));
                return null;
            });
        }

        @Override
        public void close() {
            this.lifecycle.clear(this.owner);
            this.network.close();
            this.singleton.close();
        }
    }

}
