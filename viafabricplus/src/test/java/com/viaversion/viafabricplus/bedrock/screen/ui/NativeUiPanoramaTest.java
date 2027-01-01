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

import net.pistonmaster.stackanvil.jsonui.NativeUiImageRegions;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiPanoramaTest {

    @Test
    void clippedPanelMovesItsPanoramaOnceForAllMouseEventsBeforeTheFrame() {
        final var panel = NativeUiScene.parse("""
            {"format":2,"root":{"type":"input_panel","name":"photo","gesture_tracking_button":"button.scroll_map",
             "button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.scroll_map","mapping_type":"pressed"}],
             "children":[{"type":"custom","renderer":"panorama_renderer","gesture_source":"photo","texture":"textures/ui/ribbon",
             "panorama_texture":"textures/ui/ribbon","property_bag":{}}]}}
            """, Set.of()).root();
        final var image = panel.children().getFirst();
        final var view = new NativeUiLayout.Rect(0, 0, 128, 32);
        final var clip = new NativeUiLayout.Rect(32, 0, 64, 32);
        final var child = new NativeUiLayout.Box(image, view, clip, null, null, 1, List.of());
        final var parent = new NativeUiLayout.Box(panel, view, clip, null, null, 0, List.of(child));
        final var draws = List.of(new NativeUiPresentation.Draw(parent, 1, 1, true), new NativeUiPresentation.Draw(child, 1, 1, true));
        assertNull(NativeUiPanorama.press(draws, 10, 10));
        assertSame(panel, NativeUiPanorama.press(draws, 48, 10));
        assertTrue(NativeUiPanorama.move(panel, draws, 0.5F));
        assertTrue(NativeUiPanorama.move(panel, draws, 0.5F));
        final var panorama = new NativeUiPanorama();
        assertEquals(49, panorama.source(image, view, 256, 32).u());
        assertFalse(NativeUiPanorama.move(panel, List.of(), 10));
        assertEquals(49, panorama.source(image, view, 256, 32).u());
    }

    @Test
    void wideImageStartsCenteredAndConsumesEachOffsetOnce() {
        final var node = NativeUiScene.parse("""
            {"format":2,"root":{"type":"custom","renderer":"panorama_renderer","texture":"textures/ui/ribbon",
             "panorama_texture":"textures/ui/ribbon","property_bag":{"#uv_offset_x":24}}}
            """, Set.of()).root();
        final var view = new NativeUiLayout.Rect(0, 0, 128, 32);
        final var panorama = new NativeUiPanorama();
        final var expected = new NativeUiImageRegions.Source(88, 0, 128, 32);
        assertEquals(expected, panorama.source(node, view, 256, 32));
        assertEquals(expected, panorama.source(node, view, 256, 32));

        final var bindings = node.get("property_bag").getAsJsonObject();
        bindings.addProperty("#uv_offset_x", 160);
        assertEquals(128, panorama.source(node, view, 256, 32).u());
        bindings.addProperty("#uv_offset_x", -160);
        assertEquals(0, panorama.source(node, view, 256, 32).u());
    }

    @Test
    void dragMovesOnceWhileReleaseCarriesMomentumAndReversesDirection() {
        final var node = NativeUiScene.parse("""
            {"format":2,"root":{"type":"custom","renderer":"panorama_renderer","texture":"textures/ui/ribbon",
             "panorama_texture":"textures/ui/ribbon","property_bag":{"#gesture_mouse_delta_x":2}}}
            """, Set.of()).root();
        final var view = new NativeUiLayout.Rect(0, 0, 128, 32);
        final var panorama = new NativeUiPanorama();
        assertEquals(34, panorama.source(node, view, 256, 32).u());
        assertEquals(34, panorama.source(node, view, 256, 32).u());
        final var bindings = node.get("property_bag").getAsJsonObject();
        bindings.addProperty("#scroll_button_release", true);
        assertEquals(32.195F, panorama.source(node, view, 256, 32).u(), 0.001F);
        bindings.addProperty("#gesture_mouse_delta_x", -1);
        assertEquals(33.195F, panorama.source(node, view, 256, 32).u(), 0.001F);
    }

}
