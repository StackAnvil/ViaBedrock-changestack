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

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeContainerOpeningFrameTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        NativePlayerPresentationTest.bootstrap();
    }

    @Test
    void presentationSwapDrawsNoFrameWithoutTheLevel() throws Exception {
        final var game = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        final var player = mock(LocalPlayer.class);
        final var menu = mock(AbstractContainerMenu.class);
        final var screen = mock(AbstractContainerScreen.class);
        when(screen.getMenu()).thenReturn(menu);
        set(Minecraft.class, game, "gui", gui);
        set(Minecraft.class, game, "player", player);
        set(Player.class, player, "containerMenu", menu);
        try (var _ = MinecraftFixture.use(game)) {
            BedrockNativeContainers.replace(screen);
        }
        // Minecraft.setScreenAndShow renders a frame without the level, which showed black behind the opening scene.
        verify(game, never()).setScreenAndShow(any());
        verify(gui).setScreen(screen);
    }

    @Test
    void ordinaryWorkbenchStaysUndrawnOnlyForItsBoundedWait() {
        final var wait = new NativeWorkbenchWait<Object>(10);
        final Object first = new Object();
        assertTrue(wait.hides(first, 100));
        assertTrue(wait.hides(first, 109));
        assertFalse(wait.hides(first, 110), "A presentation that never arrives must restore the ordinary screen");
        final Object reopened = new Object();
        assertTrue(wait.hides(reopened, 111), "Another opening starts its own wait");
        assertFalse(wait.hides(reopened, 121));
    }

    private static void set(final Class<?> type, final Object owner, final String name, final Object value) throws Exception {
        final var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(owner, value);
    }

}
