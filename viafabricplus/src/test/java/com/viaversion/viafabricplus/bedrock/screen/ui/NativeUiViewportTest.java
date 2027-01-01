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

import com.mojang.blaze3d.platform.Window;
import com.viaversion.viafabricplus.api.settings.base.EnumSetting;
import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import com.viaversion.viafabricplus.bedrock.settings.base.NativeUiScale;
import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeUiViewportTest {

    @Test
    void hudUsesJavaGuiDimensionsAndRestoresTheSelectedMenuScale() {
        final var game = mock(Minecraft.class);
        final var window = mock(Window.class);
        final var addon = mock(ViaFabricPlusBedrock.class);
        final var settings = mock(BedrockSettings.class);
        @SuppressWarnings("unchecked")
        final EnumSetting<NativeUiScale> preference =
                mock(EnumSetting.class);
        when(game.getWindow()).thenReturn(window);
        when(addon.settings()).thenReturn(settings);
        when(settings.nativeUiScale()).thenReturn(preference);
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            for (final var dimensions : new int[][] {{854, 480}, {1920, 1013}, {3840, 2134}}) {
                when(window.getWidth()).thenReturn(dimensions[0]);
                when(window.getHeight()).thenReturn(dimensions[1]);
                for (final int javaScale : new int[] {1, 2, 3, 4, 8}) {
                    when(window.getGuiScale()).thenReturn(javaScale);
                    when(window.getGuiScaledWidth()).thenReturn(Math.ceilDiv(dimensions[0], javaScale));
                    when(window.getGuiScaledHeight()).thenReturn(Math.ceilDiv(dimensions[1], javaScale));
                    for (final var value : NativeUiScale.values()) {
                        when(preference.value()).thenReturn(value);
                        final var current = NativeUiViewport.current();
                        if (value == NativeUiScale.DEFAULT) {
                            assertEquals(window.getGuiScaledWidth(), current.width());
                            assertEquals(window.getGuiScaledHeight(), current.height());
                            assertEquals(javaScale, current.scale());
                            assertEquals(1F, current.renderScale());
                            assertEquals(123.5, current.pointerX(123.5));
                            assertEquals(87.25, current.pointerY(87.25));
                        } else {
                            assertEquals(NativeUiViewport.desktop(dimensions[0], dimensions[1], value.offset(), javaScale), current);
                        }
                        NativeUiViewport.hud().run(() -> {
                            final var hud = NativeUiViewport.current();
                            assertEquals(window.getGuiScaledWidth(), hud.width());
                            assertEquals(window.getGuiScaledHeight(), hud.height());
                            assertEquals(javaScale, hud.scale());
                            assertEquals(1F, hud.renderScale());
                        });
                        assertEquals(current, NativeUiViewport.current());
                        assertEquals(javaScale, window.getGuiScale());
                    }
                }
            }
        }
    }

    @Test
    void matchesExecutedTargetDesktopScaleAndOffsetBounds() {
        // Original 1.26.51.1 GuiData 141566fd0, AppPlatform desktop type 0.
        final int[][] nativeCases = {
            {319, 209, 1, 1}, {640, 360, 1, 1}, {1280, 694, 2, 1},
            {1920, 1080, 4, 2}, {2560, 1440, 5, 3}, {3840, 2076, 8, 4},
            {6144, 3318, 8, 4}
        };
        for (final int[] fixture : nativeCases) {
            for (final int javaScale : new int[] {1, 2, 4, 8}) {
                final var preferred = NativeUiViewport.desktop(fixture[0], fixture[1], 0, javaScale);
                assertEquals(fixture[2], preferred.scale());
                assertEquals(fixture[3], NativeUiViewport.desktop(fixture[0], fixture[1], -99, javaScale).scale());
                assertEquals(preferred, NativeUiViewport.desktop(fixture[0], fixture[1], 99, javaScale));
                assertEquals((float) fixture[2] / javaScale, preferred.renderScale());
            }
        }
    }

    @Test
    void boundsScaleByBothViewportAxesAndPreservesEveryDiscreteOffset() {
        for (int maximum = 1; maximum <= 8; maximum++) {
            final int width = 376 * maximum;
            final int height = 250 * maximum;
            final int minimum = (maximum + 1) / 2;
            for (int requested = -10; requested <= 10; requested++) {
                final var viewport = NativeUiViewport.desktop(width, height, requested, 3);
                assertEquals(Math.clamp(maximum + requested, minimum, maximum), viewport.scale());
            }
            if (maximum > 1) {
                assertEquals(maximum - 1, NativeUiViewport.desktop(width - 1, height, 0, 3).scale());
                assertEquals(maximum - 1, NativeUiViewport.desktop(width, height - 1, 0, 3).scale());
            }
        }
    }

}
