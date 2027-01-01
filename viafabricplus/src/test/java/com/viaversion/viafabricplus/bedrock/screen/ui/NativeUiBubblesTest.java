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

import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiBubblesTest {

    @Test
    void theLastAirTickSkipsThePopWhenEachBubbleLastsAtMostOneTick() {
        assertEquals(new NativeUiRenderer.BubbleRow(0, false), NativeUiRenderer.BubbleRow.layout(1, 10, false));
        assertEquals(new NativeUiRenderer.BubbleRow(0, true), NativeUiRenderer.BubbleRow.layout(1, 11, false));
    }

    @Test
    void nestedAirControlPopsOnlyWhileLosingAirAndHidesOnceRefilled() {
        final var root = NativeUiScene.parse("""
            {"format":2,"root":{"type":"panel","children":[{"type":"custom","renderer":"bubbles_renderer","size":[1,1]}]}}
            """, Set.of()).root();
        assertEquals(1, root.children().size());
        assertEquals(new NativeUiRenderer.BubbleRow(6, false), NativeUiRenderer.BubbleRow.layout(303, 600, false));
        assertEquals(new NativeUiRenderer.BubbleRow(5, true), NativeUiRenderer.BubbleRow.layout(302, 600, false));
        assertEquals(new NativeUiRenderer.BubbleRow(5, false), NativeUiRenderer.BubbleRow.layout(301, 600, true));
        assertEquals(new NativeUiRenderer.BubbleRow(5, false), NativeUiRenderer.BubbleRow.layout(300, 600, false));
        assertEquals(new NativeUiRenderer.BubbleRow(0, false), NativeUiRenderer.BubbleRow.layout(-1, 600, false));
        assertEquals(new NativeUiRenderer.BubbleRow(10, false), NativeUiRenderer.BubbleRow.layout(600, 600, false));
        assertNull(NativeUiRenderer.BubbleRow.layout(600, 600, true));
        assertNull(NativeUiRenderer.BubbleRow.layout(1, 0, false));
    }

}
