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
package com.viaversion.viafabricplus.bedrock.screen.death;

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockDeathScreenViewTest {

    @Test
    void freeHeightIsSplitThreeFiveTwoAroundTheMessageAndActions() {
        final var reason = List.of(new BedrockDeathScreenText.Line(List.of(new BedrockDeathScreenText.Span("x", 0, 0)), 5));
        // A 427x240 GUI: a 20px title, one 10px reason line and 56px of actions leave 154px.
        final var layout = BedrockDeathScreenView.layout(427, 240, reason);
        assertEquals(133.5F, layout.mainX());
        assertEquals(46.2F, layout.titleTop(), 1e-4);
        assertEquals(66.2F, layout.reasonTop(), 1e-4);
        assertEquals(153.2F, layout.primaryTop(), 1e-4);
        assertEquals(179.2F, layout.secondaryTop(), 1e-4);
        assertEquals(186F, layout.progressImageTop());
        assertEquals(198F, layout.progressTextTop());
        assertTrue(layout.inPrimary(214, 153.2F + 23));
        assertFalse(layout.inPrimary(214, 153.2F + 24));
        assertTrue(layout.inSecondary(133.5F, 179.2F));
    }

    @Test
    void a720pWindowUsesTheNativeScaleTwoViewportInsteadOfJavaScaleThree() {
        final var reason = List.of(new BedrockDeathScreenText.Line(List.of(new BedrockDeathScreenText.Span("x", 0, 0)), 5));
        // Java picks GUI scale 3 for 1280x720; native GuiData uses scale 2, a 640x360 viewport.
        final var viewport = NativeUiViewport.desktop(1280, 720, 0, 3);
        final var layout = BedrockDeathScreenView.layout(viewport, reason);
        // 274px of free height: the title starts 82.2 units down and Respawn at 249.2 units, 498.4 window pixels.
        assertEquals(240F, layout.mainX());
        assertEquals(82.2F, layout.titleTop(), 1e-4);
        assertEquals(498.4F, layout.primaryTop() * viewport.scale(), 1e-3);
        // A click at the Java-scaled center of Respawn lands inside the native button.
        final double x = viewport.pointerX(640 / 3D);
        final double y = viewport.pointerY((249.2 + 12) * 2 / 3);
        assertTrue(layout.inPrimary(x, y));
    }

    @Test
    void radialBackgroundGoesFromDimBlackToDarkRed() {
        assertEquals(0x66000000, BedrockDeathScreenView.Gradient.color(200, 100, 400, 200, 1, 1));
        assertEquals(0xCC2D0404, BedrockDeathScreenView.Gradient.color(400, 100, 400, 200, 1, 1));
        assertEquals(0xCC2D0404, BedrockDeathScreenView.Gradient.color(0, 0, 400, 200, 1, 1));
        // At three times the screen, the screen edge is a third of the way out.
        final int edge = BedrockDeathScreenView.Gradient.color(400, 100, 400, 200, 3, 1);
        assertEquals(0x88, edge >>> 24);
        // Premultiplied interpolation halfway out: rgba(30, 2.67, 2.67, 0.6).
        assertEquals(0x991E0303, BedrockDeathScreenView.Gradient.color(300, 100, 400, 200, 1, 1));
        assertEquals(0x33000000, BedrockDeathScreenView.Gradient.color(200, 100, 400, 200, 1, .5F));
    }

}
