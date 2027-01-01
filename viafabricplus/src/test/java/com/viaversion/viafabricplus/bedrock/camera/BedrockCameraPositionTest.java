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

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import net.minecraft.SharedConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.pistonmaster.stackanvil.camera.CameraEase;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.raphimc.viabedrock.api.model.CameraPositionState;
import net.raphimc.viabedrock.api.model.CameraPositionState.Mode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

final class BedrockCameraPositionTest {

    private static final CameraPose PLAYER = CameraPose.fromDegrees(new CameraPose.Vector(.5F, 71.62F, .5F), 0, 0, 70, Mode.LOCAL.ordinal());
    private static final CameraPose.Vector OLD = new CameraPose.Vector(-7.5F, 74.5F, -3.5F);
    private static final CameraPose.Vector TARGET = new CameraPose.Vector(8.5F, 74.5F, -3.5F);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void clear() {
        BedrockCameraPosition.clear();
    }

    @Test
    void javaDeathViewKeepsThePlayersPerspectiveAndStillFollowsServerCamerasUntilClear() {
        final var game = mock(Minecraft.class);
        final var player = mock(LocalPlayer.class);
        game.player = player;
        when(game.getCameraEntity()).thenReturn(player);
        when(player.getHealth()).thenReturn(0F);
        final var addon = mock(ViaFabricPlusBedrock.class);
        final var settings = mock(BedrockSettings.class);
        when(addon.settings()).thenReturn(settings);
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class);
             var permissions = mockStatic(BedrockInputPermissions.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            BedrockCameraPosition.tickDeath();
            assertFalse(BedrockCameraPosition.usesBedrockCamera());
            assertEquals(CameraType.FIRST_PERSON, BedrockCameraPosition.perspective(CameraType.FIRST_PERSON));
            assertNull(BedrockCameraPosition.frame(PLAYER));

            BedrockCameraPosition.accept(command(1, Mode.FREE, TARGET, 0));
            assertTrue(BedrockCameraPosition.usesBedrockCamera());
            assertEquals(TARGET, BedrockCameraPosition.frame(PLAYER).position());
            BedrockCameraPosition.accept(command(2, Mode.LOCAL, CameraPose.Vector.ZERO, 0));
            assertFalse(BedrockCameraPosition.usesBedrockCamera());
            assertNull(BedrockCameraPosition.frame(PLAYER));

            when(settings.configured(FeelFeature.NATIVE_CAMERA)).thenReturn(true);
            assertEquals(CameraType.THIRD_PERSON_BACK, BedrockCameraPosition.perspective(CameraType.FIRST_PERSON));
        }
    }

    @Test
    void sleepingCameraStartsLookingUpAndSettlesBehindThePillow() {
        final var head = new BlockPos(16, 180, 13);
        final var entry = BedrockCameraPosition.sleepingView(head, Direction.SOUTH, 0);
        assertEquals(-40F, entry.pitch(), 1F);
        assertEquals(181.26, entry.position().y, .03);
        final var entering = BedrockCameraPosition.sleepingView(head, Direction.SOUTH, 30);
        assertEquals(-34F, entering.pitch(), 2F);
        final var settled = BedrockCameraPosition.sleepingView(head, Direction.SOUTH, 125);
        assertEquals(0F, settled.pitch(), .01F);
        assertEquals(181.56, settled.position().y, .01);
        assertEquals(14.30, settled.position().z, .02);
        assertEquals(-180F, settled.yaw(), .01F);
        final var west = BedrockCameraPosition.sleepingView(head, Direction.WEST, 100);
        assertEquals(15.70, west.position().x, .02);
        assertEquals(13.50, west.position().z, .01);
        assertEquals(-90F, west.yaw(), .01F);
    }

    @Test
    void freeCameraIgnoresPlayerZoomUntilClearEvenBeforeTheNextFrame() {
        BedrockCameraPosition.accept(command(1, Mode.FREE, TARGET, 0));
        assertEquals(1F, BedrockCameraPosition.playerFovModifier(1.34F));
        assertEquals(1F, BedrockCameraPosition.playerFovModifier(.9F));
        BedrockCameraPosition.accept(command(2, Mode.LOCAL, CameraPose.Vector.ZERO, 0));
        assertEquals(.9F, BedrockCameraPosition.playerFovModifier(.9F));
    }

    @Test
    void clearBeforeAnotherCommandInTheSameFrameStartsItsBlendAtThePlayerCamera() {
        try (var _ = MinecraftFixture.use(mock(Minecraft.class))) {
            BedrockCameraPosition.accept(command(1, Mode.FREE, OLD, 0));
            assertEquals(OLD, BedrockCameraPosition.frame(PLAYER).position());

            BedrockCameraPosition.accept(command(2, Mode.LOCAL, CameraPose.Vector.ZERO, 0));
            BedrockCameraPosition.accept(command(3, Mode.FREE, TARGET, 2));
            final CameraPose first = BedrockCameraPosition.frame(PLAYER);
            assertEquals(PLAYER.position(), first.position());
        }
    }

    @Test
    void anotherFreeCommandWithoutClearStartsItsBlendAtTheRenderedCamera() {
        try (var _ = MinecraftFixture.use(mock(Minecraft.class))) {
            BedrockCameraPosition.accept(command(1, Mode.FREE, OLD, 0));
            assertEquals(OLD, BedrockCameraPosition.frame(PLAYER).position());

            BedrockCameraPosition.accept(command(2, Mode.FREE, TARGET, 2));
            assertEquals(OLD, BedrockCameraPosition.frame(PLAYER).position());
        }
    }

    private static CameraPositionState command(final long sequence, final Mode mode, final CameraPose.Vector position, final float duration) {
        return new CameraPositionState(sequence, 0, true, mode, position, 0, 0, duration, CameraEase.LINEAR, true, false);
    }

}
