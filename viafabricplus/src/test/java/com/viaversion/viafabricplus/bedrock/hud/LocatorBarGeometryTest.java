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
package com.viaversion.viafabricplus.bedrock.hud;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import java.util.List;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import org.junit.jupiter.api.Test;

import net.pistonmaster.stackanvil.jsonui.NativeUiImageRegions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LocatorBarGeometryTest {

    @Test
    void siblingLocatorsKeepIndependentOpacityAndClipping() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"00000000-0000-0000-0000-000000000001",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","size":[200,30],"controls":[
                {"first":{"type":"custom","renderer":"locator_bar","size":[120,5]}},
                {"mask":{"type":"panel","alpha":0.5,"clips_children":true,"size":[64,5],"controls":[
                {"second":{"type":"custom","renderer":"locator_bar","size":[160,5],"alpha":0.8}}]}},
                {"hidden":{"type":"custom","renderer":"locator_bar","size":[100,5],"visible":false}}]}}
                """);
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var bars = new LocatorBarGeometry().geometry(program, false, 320, 180).locators();
        assertEquals(2, bars.size());
        assertEquals(120, bars.getFirst().bounds().width());
        assertEquals(1F, bars.getFirst().alpha());
        assertEquals(160, bars.getLast().bounds().width());
        assertEquals(.4F, bars.getLast().alpha(), .0001F);
        assertEquals(127, bars.getLast().scissor(2, 320, 180).pixels().width());
    }

    @Test
    void nestedDashClipPreservesTheFullChargeRange() {
        checkDashClip("64,5", 127, 9);
        checkDashClip("49.25,5.125", 98, 10);
        checkDashClip("65.5,3.25", 130, 6);
        checkDashClip("48.125,5", 96, 9);
        checkDashClip("96.125,5", 191, 9);
    }

    private static void checkDashClip(final String size, final int width, final int height) {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"00000000-0000-0000-0000-000000000001",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","size":[200,30],
                "anchor_from":"bottom_middle","anchor_to":"bottom_middle","controls":[
                {"mask":{"type":"panel","clips_children":true,"size":[%s],
                "anchor_from":"top_left","anchor_to":"top_left","offset":[58,-92],"controls":[
                {"bar":{"type":"custom","renderer":"dash_renderer","size":[160,5],
                "anchor_from":"top_left","anchor_to":"top_left","offset":[-38,0]}}]}}]}}
                """.formatted(size));
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var bar = new LocatorBarGeometry().geometry(program, false, 640, 360).riding().getFirst().bar();
        assertEquals(160, bar.bounds().width());
        final var clip = bar.scissor(2, 640, 360).pixels();
        assertEquals(76, clip.left() - bar.bounds().x() * 2);
        assertEquals(width, clip.width());
        assertEquals(height - 2, clip.bottom() - bar.bounds().y() * 2);
    }

    @Test
    void acceptedHudControlsMoveResizeAndHideTheLocator() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"00000000-0000-0000-0000-000000000001",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","size":[200,30],
                "anchor_from":"bottom_middle","anchor_to":"bottom_middle","controls":[
                {"ride":{"type":"panel","alpha":0.5,"bindings":[{"binding_name":"#hotbar_with_xp_bar","binding_name_override":"#visible"}],
                "controls":[{"jump":{"type":"custom","renderer":"horse_jump_renderer","size":[123,5],"alpha":0.8,"replaced_while_inactive":true}}]}},
                {"locator_bar":{"type":"custom","renderer":"locator_bar","size":[150,6],
                "anchor_from":"top_left","anchor_to":"top_left","offset":[10,3],"alpha":0.35,
                "bindings":[{"binding_name":"#is_spectator_mode","binding_name_override":"#visible"}]}}]}}
                """);
        pack.putString("textures/ui/locator_bg.json", "{\"nineslice_size\":[3,2,4,1],\"base_size\":[160,12]}");
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var geometry = new LocatorBarGeometry();
        final var visible = geometry.geometry(program, true, 320, 180);
        assertEquals(new NativeUiLayout.Rect(70.5F, 141, 150, 6), visible.locators().getFirst().bounds());
        assertEquals(0.35F, visible.locators().getFirst().alpha(), 0.0001F);
        assertEquals(new LocatorBarGeometry.Borders(3, 2, 4, 1, 160, 12), visible.borders());
        assertEquals(0, geometry.geometry(program, false, 320, 180).locators().size());
        assertTrue(visible.riding().isEmpty());
        // The pack binds the control to spectator mode alone, even without the stock locator slot.
        final var unbound = geometry.geometry(program, true, 320, 180, false, false);
        assertTrue(unbound.visible());
        assertTrue(unbound.hotbars().isEmpty());
        assertFalse(geometry.geometry(program, false, 320, 180, false, false).visible());
        assertFalse(geometry.geometry(null, true, 320, 180, false, false).visible());
        final var riding = geometry.geometry(program, false, 320, 180, false, false).riding().getFirst();
        assertEquals(123, riding.bar().bounds().width());
        assertEquals(.4F, riding.bar().alpha(), .0001F);
        assertTrue(riding.replaced());
        assertTrue(geometry.geometry(program, false, 320, 180, false, true).riding().isEmpty());
        final var fallback = geometry.geometry(null, false, 320, 180);
        assertEquals(new NativeUiLayout.Rect(69.5F, 150, 182, 5), fallback.locators().getFirst().bounds());
        assertEquals(1F, fallback.locators().getFirst().alpha(), 0F);
        assertEquals(new LocatorBarGeometry.Borders(5, 1, 5, 1, 0, 0), fallback.borders());
    }

    @Test
    void spectatorNarrowsTheDefaultLocatorWithoutMovingItsCenter() {
        final var geometry = new LocatorBarGeometry();
        final var survival = geometry.geometry(null, false, 640, 360).locators().getFirst().bounds();
        final var spectator = geometry.geometry(null, true, 640, 360).locators().getFirst().bounds();
        assertEquals(2F, survival.width() - spectator.width());
        assertEquals(survival.x() + survival.width() / 2, spectator.x() + spectator.width() / 2);
    }

    @Test
    void vitalRowsCanReplaceBothHotbarAndLocator() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"vitals","uuid":"00000000-0000-0000-0000-000000000004",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","controls":[
                  {"health":{"type":"custom","renderer":"heart_renderer","size":[1,1]}}
                ]}}
                """);
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var geometry = new LocatorBarGeometry();
        assertTrue(geometry.geometry(program, false, 640, 360, false, false).hotbars().isEmpty());
        assertTrue(geometry.geometry(program, false, 640, 360, false, true).hotbars().isEmpty());
    }

    @Test
    void aPackCanKeepTheExperienceBarOrItsLevelIndependently() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"experience","uuid":"00000000-0000-0000-0000-000000000008",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","controls":[
                  {"meter":{"type":"image","texture":"textures/ui/experiencebarempty","size":[182,5],
                    "bindings":[{"binding_name":"#hotbar_with_xp_bar","binding_name_override":"#visible"}]}},
                  {"progress_text_label":{"type":"label","text":"#level_number",
                    "bindings":[{"binding_name":"#hotbar_no_xp_bar","binding_name_override":"#visible"}]}}
                ]}}
                """);
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var geometry = new LocatorBarGeometry();
        final var survival = geometry.geometry(program, false, 640, 360, false, false);
        assertTrue(survival.experience());
        assertFalse(survival.level());
        final var creative = geometry.geometry(program, false, 640, 360, false, true);
        assertFalse(creative.experience());
        assertTrue(creative.level());
        final var locator = geometry.geometry(program, false, 640, 360, true, false);
        assertFalse(locator.experience());
        assertFalse(locator.level());
    }

    @Test
    void classicLevelReturnsAboveTheBarAfterCreative() {
        final var geometry = new LocatorBarGeometry();
        final var survival = geometry.geometry(null, false, 640, 360, false, false, 0, 12, 12);
        final var bounds = survival.label().box().bounds();
        assertEquals(314F, bounds.x());
        assertEquals(320F, bounds.y());
        assertNull(geometry.geometry(null, false, 640, 360, false, true, 0, 15, 12).label());
        assertEquals(bounds, geometry.geometry(null, false, 640, 360, false, false, 0, 18, 12).label().box().bounds());
    }

    @Test
    void classicExperienceFillsInsideTheEndCapsAndClearsAfterLevelUp() {
        final var geometry = new LocatorBarGeometry();
        final int[] edges = {0, 53, 105, 156, 207, 259, 310, 0};
        for (int points = 0; points < edges.length; points++) {
            final var layout = geometry.geometry(null, false, 640, 360, false, false, points % 7 / 7F, points / 7, 6);
            final var fill = layout.layers().get(1);
            final float left = fill.box().bounds().x();
            final double edge = fill.regions(13, 5).stream().mapToDouble(NativeUiImageRegions.Region::x1).max().orElse(left);
            assertEquals(edges[points], (int) Math.ceil((edge - left) * 2 - 0.5D), "XP points " + points);
        }
    }

    @Test
    void aClippedChooserKeepsItsItemsWhenTheSlotFrameOriginFallsOutside() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"clip","uuid":"00000000-0000-0000-0000-000000000010",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","size":[200,30],"offset":[-12,-18],
                "anchor_from":"bottom_middle","anchor_to":"bottom_middle","controls":[
                  {"mask":{"type":"panel","clips_children":true,"size":[126,30],"controls":[
                    {"hotbar@hud.hotbar_chooser":{"anchor_from":"bottom_middle","anchor_to":"bottom_middle","offset":[28,-12]}}]}},
                  {"shift":{"type":"panel","clips_children":true,"size":[126,30],"offset":[-12,0],"controls":[
                    {"hotbar@hud.hotbar_chooser":{"anchor_from":"bottom_middle","anchor_to":"bottom_middle","offset":[40,-12]}}]}}
                ]}}
                """);
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var rows = new LocatorBarGeometry().geometry(program, false, 640, 360, false, false).hotbars();
        assertEquals(2, rows.size());
        assertFalse(rows.getFirst().showsFrame(640));
        assertTrue(rows.getLast().showsFrame(640));
        assertEquals(rows.getFirst().x(), rows.getLast().x());
        assertEquals(622, rows.getFirst().scissor(2, 640, 360).pixels().top());
    }

    @Test
    void onlyTheModeBoundHotbarMovesWhenTwoChoosersAreVisible() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"offset","uuid":"00000000-0000-0000-0000-000000000009",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","size":[200,30],"offset":[-12,-18],
                "anchor_from":"bottom_middle","anchor_to":"bottom_middle","controls":[
                  {"survival":{"type":"panel","bindings":[{"binding_name":"#hotbar_with_xp_bar","binding_name_override":"#visible"}],
                    "controls":[{"hotbar@hud.hotbar_chooser":{"anchor_from":"bottom_middle","anchor_to":"bottom_middle","offset":[28,-12]}}]}},
                  {"creative":{"type":"panel","bindings":[{"binding_name":"#hotbar_no_xp_bar","binding_name_override":"#visible"}],
                    "controls":[{"hotbar@hud.hotbar_chooser":{"anchor_from":"bottom_middle","anchor_to":"bottom_middle","offset":[-32,-40]}}]}},
                  {"second":{"type":"panel","controls":[
                    {"hotbar@hud.hotbar_chooser":{"anchor_from":"bottom_middle","anchor_to":"bottom_middle","offset":[4,-88]}}]}}
                ]}}
                """);
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var geometry = new LocatorBarGeometry();
        final var survival = geometry.geometry(program, false, 640, 360, false, false);
        final var creative = geometry.geometry(program, false, 640, 360, false, true);
        final var stock = geometry.geometry(null, false, 640, 360, false, false);
        assertEquals(List.of(new LocatorBarGeometry.Hotbar(0, -1.5F)), stock.hotbars());
        final var fixed = new LocatorBarGeometry.Hotbar(-12, -106);
        assertEquals(List.of(new LocatorBarGeometry.Hotbar(12, -30), fixed), survival.hotbars());
        assertEquals(List.of(new LocatorBarGeometry.Hotbar(-48, -58), fixed), creative.hotbars());
        assertEquals(survival, geometry.geometry(program, false, 640, 360, false, false));
    }

    @Test
    void emptyHotbarKeepsItsSpaceButCreativeSlotsStillDraw() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"00000000-0000-0000-0000-000000000003",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","hotbar_chooser":{"controls":[{"space":{"type":"panel","size":[182,22]}}]},
                "exp_progress_bar_and_hotbar":{"modifications":[{"array_name":"controls","operation":"insert_back",
                "value":{"creative":{"type":"panel","bindings":[{"binding_name":"#hotbar_no_xp_bar","binding_name_override":"#visible"}],
                "controls":[{"hotbar@hud.hotbar_panel":{}}]}}}]}}
                """);
        final var program = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        final var geometry = new LocatorBarGeometry();
        assertTrue(geometry.geometry(program, false, 640, 360, false, false).hotbars().isEmpty());
        assertTrue(geometry.geometry(program, false, 640, 360, true, false).hotbars().isEmpty());
        assertFalse(geometry.geometry(program, false, 640, 360, false, true).hotbars().isEmpty());
        assertFalse(geometry.geometry(null, false, 640, 360).hotbars().isEmpty());
    }

    @Test
    void metadataNumberAndInvalidSlicesKeepNativeBorders() {
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"00000000-0000-0000-0000-000000000002",
                "version":[1,0,0]}}
                """);
        pack.putString("textures/ui/locator_bg.json", "{\"nineslice_size\":4}");
        final var uniform = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        assertEquals(new LocatorBarGeometry.Borders(4, 4, 4, 4, 0, 0), LocatorBarGeometry.borders(uniform));
        pack.putString("textures/ui/locator_bg.json", "{\"nineslice_size\":[1,2,3]}");
        final var invalid = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        assertEquals(new LocatorBarGeometry.Borders(5, 1, 5, 1, 0, 0), LocatorBarGeometry.borders(invalid));
        final var absent = new InMemoryContent();
        absent.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"00000000-0000-0000-0000-000000000003",
                "version":[1,0,0]}}
                """);
        // The bundled native metadata keeps the 12x5 locator background and its [5, 1, 5, 1] borders.
        assertEquals(new LocatorBarGeometry.Borders(5, 1, 5, 1, 12, 5),
                LocatorBarGeometry.borders(new JsonUiProgram(List.of(new ResourcePack(absent)), _ -> true, key -> key)));
    }

}
