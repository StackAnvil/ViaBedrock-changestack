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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.Connection;
import net.minecraft.world.entity.LivingEntity;
import net.raphimc.viabedrock.api.model.NativeUiHurtEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

final class BedrockNativeUiHurtTest {

    @Test
    void localHurtTiltsOnlyTheCameraAndExpiresOnTimeoutOrRespawn() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var client = mock(Minecraft.class);
        final var player = mock(LocalPlayer.class);
        client.player = player;
        client.level = mock(ClientLevel.class);
        final var listener = mock(ClientPacketListener.class);
        final var connection = mock(Connection.class);
        when(listener.getConnection()).thenReturn(connection);
        when(connection.isConnected()).thenReturn(true);
        when(client.getConnection()).thenReturn(listener);
        final UUID id = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        when(player.getUUID()).thenReturn(id);
        when(client.getCameraEntity()).thenReturn(player);
        final var camera = new CameraRenderState();
        camera.entityRenderState.isLiving = true;
        camera.cameraEntityPartialTicks = .25F;
        try (var actors = mockStatic(BedrockActorState.class)) {
            actors.when(() -> BedrockActorState.lifetime(id)).thenReturn(lifetime);
            player.tickCount = 100;
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(lifetime, 81, 0), client);
            player.tickCount = 102;
            BedrockNativeUiHurt.applyCameraHurt(client, camera);
            assertEquals(7.75F, camera.entityRenderState.hurtTime);
            assertEquals(10, camera.entityRenderState.hurtDuration);
            assertEquals(0, player.hurtTime);

            camera.entityRenderState.hurtTime = 0;
            player.tickCount = 110;
            BedrockNativeUiHurt.applyCameraHurt(client, camera);
            assertEquals(0F, camera.entityRenderState.hurtTime);
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(lifetime, 81, 0), client);
            actors.when(() -> BedrockActorState.lifetime(id)).thenReturn(UUID.randomUUID());
            BedrockNativeUiHurt.applyCameraHurt(client, camera);
            assertEquals(0F, camera.entityRenderState.hurtTime);
        }
    }

    @Test
    void checksTheSceneAtConsumptionAndRejectsRetiredConnectionsAndActorLifetimes() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var client = mock(Minecraft.class);
        final var player = mock(LocalPlayer.class);
        client.player = player;
        client.level = mock(ClientLevel.class);
        final var listener = mock(ClientPacketListener.class);
        final var connection = mock(Connection.class);
        when(listener.getConnection()).thenReturn(connection);
        when(connection.isConnected()).thenReturn(true);
        when(client.getConnection()).thenReturn(listener);
        final var gui = mock(Gui.class);
        final var guiField = Minecraft.class.getField("gui");
        guiField.setAccessible(true);
        guiField.set(client, gui);
        final UUID playerId = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        when(player.getUUID()).thenReturn(playerId);
        final var screen = mock(Screen.class, withSettings().extraInterfaces(NativeUiScreen.class));
        when(((NativeUiScreen) screen).closeOnPlayerHurt()).thenReturn(true);
        when(gui.screen()).thenReturn(screen);
        try (var actors = mockStatic(BedrockActorState.class)) {
            actors.when(() -> BedrockActorState.lifetime(playerId)).thenReturn(lifetime);
            BedrockNativeUiHurt.apply(mock(Connection.class), new NativeUiHurtEvent(lifetime, 2, 14), client);
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(UUID.randomUUID(), 2, 14), client);
            BedrockNativeUiHurt.tick(client);
            verify(screen, never()).onClose();

            final var mount = mock(LivingEntity.class);
            final UUID mountId = UUID.randomUUID();
            final UUID mountLifetime = UUID.randomUUID();
            when(mount.getUUID()).thenReturn(mountId);
            when(player.getVehicle()).thenReturn(mount);
            actors.when(() -> BedrockActorState.lifetime(mountId)).thenReturn(mountLifetime);
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(mountLifetime, 81, 2), client);
            assertEquals(10, BedrockNativeUiHurt.mountHurtTime(mount));
            assertEquals(0, mount.hurtTime);
            BedrockNativeUiHurt.tick(client);
            verify(screen, never()).onClose();
            mount.tickCount++;
            assertEquals(0, BedrockNativeUiHurt.mountHurtTime(mount));
            // The first HUD draw can follow the tick that processed the packet.
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(mountLifetime, 81, 2), client);
            mount.tickCount++;
            assertEquals(10, BedrockNativeUiHurt.mountHurtTime(mount));
            assertEquals(10, BedrockNativeUiHurt.mountHurtTime(mount));
            mount.tickCount++;
            assertEquals(0, BedrockNativeUiHurt.mountHurtTime(mount));

            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(mountLifetime, 81, 2), client);
            mount.tickCount += 2;
            assertEquals(0, BedrockNativeUiHurt.mountHurtTime(mount));
            actors.when(() -> BedrockActorState.lifetime(mountId)).thenReturn(UUID.randomUUID());
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(mountLifetime, 81, 2), client);
            assertEquals(0, BedrockNativeUiHurt.mountHurtTime(mount));

            // The scene at receipt is not the scene the next player update necessarily evaluates.
            when(gui.screen()).thenReturn(null);
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(lifetime, 2, 14), client);
            when(gui.screen()).thenReturn(screen);
            BedrockNativeUiHurt.tick(client);
            verify(screen).onClose();

            final UUID respawn = UUID.randomUUID();
            actors.when(() -> BedrockActorState.lifetime(playerId)).thenReturn(respawn);
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(lifetime, 2, 14), client);
            BedrockNativeUiHurt.tick(client);
            verify(screen).onClose();
            BedrockNativeUiHurt.apply(connection, new NativeUiHurtEvent(respawn, 81, 2), client);
            BedrockNativeUiHurt.tick(client);
            verify(screen, times(2)).onClose();
        }
    }

}
