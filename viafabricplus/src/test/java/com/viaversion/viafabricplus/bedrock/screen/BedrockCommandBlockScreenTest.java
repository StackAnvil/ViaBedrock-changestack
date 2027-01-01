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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.raphimc.viabedrock.api.model.CommandBlockOpen;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class BedrockCommandBlockScreenTest {

    @Test
    void serverCloseReturnsToTheWorldWithoutTheFrameThatOmitsTheLevel() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var game = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        final var field = Minecraft.class.getField("gui");
        field.setAccessible(true);
        field.set(game, gui);
        game.level = mock(ClientLevel.class);
        when(game.getConnection()).thenReturn(mock(ClientPacketListener.class));
        final var accept = BedrockCommandBlockScreen.class.getDeclaredMethod("accept", Minecraft.class, CommandBlockOpen.class);
        accept.setAccessible(true);
        try (var _ = MinecraftFixture.use(game);
             var permissions = mockStatic(BedrockInputPermissions.class)) {
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            final var constructor = BedrockCommandBlockScreen.class.getDeclaredConstructor(CommandBlockEntity.class, Connection.class, byte.class);
            constructor.setAccessible(true);
            final var screen = constructor.newInstance(mock(CommandBlockEntity.class), mock(Connection.class), (byte) 3);
            when(gui.screen()).thenReturn(screen);
            accept.invoke(null, game, new CommandBlockOpen(false, (byte) 2, null));
            verify(gui, never()).setScreen(any());
            accept.invoke(null, game, new CommandBlockOpen(false, (byte) 3, null));
        }
        verify(gui).setScreen(null);
        // Minecraft.setScreenAndShow draws one frame without the level, which flashed behind the closing screen.
        verify(game, never()).setScreenAndShow(any());
    }

}
