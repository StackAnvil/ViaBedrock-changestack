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
package com.viaversion.viafabricplus.bedrock.screen.container;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class NativeContainerScrollTest {

    @Test
    void wheelAndThumbCaptureSurviveMenuReresolutionAndClampAfterResize() {
        final var scroll = new NativeContainerScroll();
        var root = layout(scroll, 100);
        assertFalse(scroll.wheel(root, 125, 10, 0, -1));
        assertNull(scroll.animationTarget());
        assertTrue(scroll.wheel(root, 10, 10, 0, -2));
        assertSame(root.node(), scroll.animationTarget());
        root = layout(scroll, 100);
        assertSame(root.node(), scroll.animationTarget());
        assertEquals(-36, root.children().getFirst().children().getFirst().bounds().y());
        assertTrue(scroll.press(root, 115, 90));
        root = layout(scroll, 100);
        assertTrue(scroll.drag(root, 115, 1000));
        root = layout(scroll, 100);
        assertEquals(-200, root.children().getFirst().children().getFirst().bounds().y());
        root = layout(scroll, 150);
        assertEquals(-150, root.children().getFirst().children().getFirst().bounds().y());
        assertTrue(scroll.release());
        assertFalse(scroll.drag(root, 115, 10));
        assertFalse(scroll.release());
        assertTrue(scroll.wheel(root, 10, 10, 0, 1));
        root = layout(scroll, 150);
        assertEquals(-132, root.children().getFirst().children().getFirst().bounds().y());
    }

    @Test
    void releasePlacesTheThumbAndContentEvenWithoutAnIntermediateDragFrame() {
        final var scroll = new NativeContainerScroll();
        var root = layout(scroll, 100);
        assertTrue(scroll.press(root, 115, 10));
        assertTrue(scroll.release(root, 135, 60));
        root = layout(scroll, 100);
        assertEquals(-150F, root.children().getFirst().children().getFirst().bounds().y(), .001F);
        assertEquals(50F, root.children().getLast().children().getFirst().bounds().y(), .001F);
        assertFalse(scroll.drag(root, 115, 80));
        assertFalse(scroll.release(root, 115, 10));
    }

    private static NativeUiLayout.Box layout(final NativeContainerScroll scroll, final int height) {
        final var scene = NativeUiScene.parse("""
            {"format":1,"root":{"name":"view","type":"scroll_view","size":[120,"100%"],
             "anchor_from":"top_left","anchor_to":"top_left","scroll_content":"items","scroll_view_port":"viewport",
             "scrollbar_track":"track","scrollbar_box":"thumb","children":[
              {"name":"viewport","type":"panel","size":[110,"100%"],"anchor_from":"top_left","anchor_to":"top_left","children":[
               {"name":"items","type":"panel","size":[110,300],"anchor_from":"top_left","anchor_to":"top_left","children":[]}]},
              {"name":"track","type":"scroll_track","size":[10,"100%"],"offset":[110,0],"anchor_from":"top_left","anchor_to":"top_left","children":[
               {"name":"thumb","type":"scrollbar_box","size":[10,"100%"],"min_size":[0,12],"draggable":"vertical",
                "anchor_from":"top_left","anchor_to":"top_left","children":[]}]}]}}
            """, Set.of());
        return new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(scene.root(), 120, height, scroll.offsets(scene.root()));
    }

}
