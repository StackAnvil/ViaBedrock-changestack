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

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;

import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

final class NativeUiHotbarTest {

    @Test
    void nestedSlotUsesCollectionDetailsAndUnboundControlsNeverReadTheFirstStack() {
        final var root = NativeUiScene.parse("""
            {"format":2,"root":{"type":"panel","children":[
              {"type":"custom","renderer":"hotbar_slots_renderer","size":[0,22]},
              {"type":"custom","renderer":"hotbar_renderer","collection_index":3},
              {"type":"custom","renderer":"hotbar_cooldown_renderer","collection_index":3,"property_bag":{"#collection_index":7}},
              {"type":"custom","renderer":"hotbar_cooldown_renderer"},
              {"type":"custom","renderer":"hotbar_cooldown_renderer","collection_index":9},
              {"type":"custom","renderer":"hotbar_cooldown_renderer","collection_index":1.5}]}}
            """, Set.of()).root();
        assertEquals(3, NativeUiHotbar.index(root.children().get(1)));
        assertEquals(7, NativeUiHotbar.index(root.children().get(2)));
        for (int i = 3; i < 6; i++) {
            assertEquals(-1, NativeUiHotbar.index(root.children().get(i)));
        }
    }

    @Test
    void zeroWidthStripDrawsThroughTheLastSlotWithoutExpandingTheClickTarget() {
        final var strip = NativeUiScene.parse("""
            {"format":2,"root":{"type":"custom","renderer":"hotbar_slots_renderer","size":[0,22]}}
            """, Set.of()).root();
        final var bounds = new NativeUiLayout.Rect(10, 20, 0, 22);
        for (int x : new int[]{189, 190}) {
            final var clip = new NativeUiLayout.Rect(x, 20, 1, 22);
            final var box = new NativeUiLayout.Box(strip, bounds, clip, null, null, 0, List.of());
            assertEquals(x == 189, NativeUiRenderer.visible(new NativeUiPresentation.Draw(box, 1, 1, true)));
            assertEquals(0F, box.visibleBounds().width());
        }
    }

    @Test
    void cooldownShrinksFromTheTopAndClearsAtExpiry() {
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var bounds = new NativeUiLayout.Rect(10.75F, 13.5F, 20, 22);
        NativeUiHotbar.overlay(graphics, bounds, 1F, 1F);
        NativeUiHotbar.overlay(graphics, bounds, 1F, .5F);
        NativeUiHotbar.overlay(graphics, bounds, 1F, .01F);
        NativeUiHotbar.overlay(graphics, bounds, 1F, 0F);
        verify(graphics).fill(12, 16, 28, 33, 0x7FFFFFFF);
        verify(graphics).fill(12, 25, 28, 33, 0x7FFFFFFF);
        verifyNoMoreInteractions(graphics);
    }

}
