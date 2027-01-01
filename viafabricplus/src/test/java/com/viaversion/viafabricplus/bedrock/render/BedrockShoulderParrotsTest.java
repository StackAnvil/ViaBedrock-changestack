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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

final class BedrockShoulderParrotsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void remainingParrotMovesToTheFirstShoulderWithoutRenderingTwice() {
        final Player player = mock(Player.class);
        final Parrot blue = bird(player, Parrot.Variant.BLUE);
        final Parrot red = bird(player, Parrot.Variant.RED_BLUE);
        when(player.isVehicle()).thenReturn(true);
        when(player.getPassengers()).thenReturn(List.of(blue, red));
        final var addon = mock(ViaFabricPlusBedrock.class);
        final var settings = mock(BedrockSettings.class);
        when(addon.settings()).thenReturn(settings);
        try (var entrypoint = mockStatic(ViaFabricPlusBedrock.class);
             var permissions = mockStatic(BedrockInputPermissions.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            assertFalse(BedrockShoulderParrots.onShoulder(blue));
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            final var both = new AvatarRenderState();
            BedrockShoulderParrots.extract(player, both);
            assertEquals(Parrot.Variant.BLUE, both.parrotOnLeftShoulder);
            assertEquals(Parrot.Variant.RED_BLUE, both.parrotOnRightShoulder);
            assertTrue(BedrockShoulderParrots.onShoulder(blue));
            assertTrue(BedrockShoulderParrots.onShoulder(red));

            when(player.getPassengers()).thenReturn(List.of(red));
            final var single = new AvatarRenderState();
            BedrockShoulderParrots.extract(player, single);
            assertEquals(Parrot.Variant.RED_BLUE, single.parrotOnLeftShoulder);
            assertNull(single.parrotOnRightShoulder);
            assertFalse(BedrockShoulderParrots.onShoulder(blue));

            when(settings.configured(FeelFeature.NATIVE_WORLD_ACTORS)).thenReturn(true);
            assertFalse(BedrockShoulderParrots.onShoulder(red));
            when(settings.configured(FeelFeature.NATIVE_WORLD_ACTORS)).thenReturn(false);
            when(red.hasCustomName()).thenReturn(true);
            final var named = new AvatarRenderState();
            BedrockShoulderParrots.extract(player, named);
            assertNull(named.parrotOnLeftShoulder);
            assertFalse(BedrockShoulderParrots.onShoulder(red));
        }
    }

    private static Parrot bird(final Player owner, final Parrot.Variant variant) {
        final var bird = mock(Parrot.class);
        when(bird.getVehicle()).thenReturn(owner);
        when(bird.getVariant()).thenReturn(variant);
        return bird;
    }

}
