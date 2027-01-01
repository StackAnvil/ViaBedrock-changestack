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
package com.viaversion.viafabricplus.bedrock.movement;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** The eight original Bedrock 1.26.60.5 FinalizeMove callback 0x145dd9980 cases. */
final class BedrockGroundStateTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void retainsGroundFinalizationForTheControlledWaterSwimmer() {
        try (var singleton = mockStatic(Minecraft.class);
             var permissions = mockStatic(BedrockInputPermissions.class)) {
            final Minecraft minecraft = mock(Minecraft.class);
            final LocalPlayer player = mock(LocalPlayer.class);
            singleton.when(Minecraft::getInstance).thenReturn(minecraft);
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            when(minecraft.getCameraEntity()).thenReturn(player);
            when(player.isInWater()).thenReturn(true);
            when(player.isSwimming()).thenReturn(true);
            assertTrue(BedrockGroundState.applies(player));

            when(player.isPassenger()).thenReturn(true);
            assertFalse(BedrockGroundState.applies(player));
            when(player.isPassenger()).thenReturn(false);
            when(minecraft.getCameraEntity()).thenReturn(mock(Entity.class));
            assertFalse(BedrockGroundState.applies(player));
            when(minecraft.getCameraEntity()).thenReturn(player);
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(false);
            assertFalse(BedrockGroundState.applies(player));
        }
    }

    @Test
    void keepsPriorGroundOnlyForExactlyZeroVerticalRequests() {
        assertTrue(BedrockGroundState.ground(true, 0F, 0F));
        assertFalse(BedrockGroundState.ground(false, 0F, 0F));
        assertTrue(BedrockGroundState.ground(true, -0F, -0F));
        assertFalse(BedrockGroundState.ground(true, -1E-8F, 0F));
    }

    @Test
    void replacesGroundFromVerticalMovementAndContact() {
        assertFalse(BedrockGroundState.ground(true, 0.02F, 0.02F));
        assertFalse(BedrockGroundState.ground(true, -0.08F, -0.08F));
        assertTrue(BedrockGroundState.ground(false, -0.08F, 0F));
        assertFalse(BedrockGroundState.ground(false, 0.08F, 0F));
    }

}
