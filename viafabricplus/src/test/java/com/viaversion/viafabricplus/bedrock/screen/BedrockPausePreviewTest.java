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
package com.viaversion.viafabricplus.bedrock.screen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockPausePreviewTest {

    @Test
    void narrowMenusKeepTheirButtonsFreeOfTheDraggableModel() {
        assertNull(BedrockPausePreview.layout(320, 240));
        assertNull(BedrockPausePreview.layout(480, 140));
        for (final int width : new int[]{364, 427, 640}) {
            final var model = BedrockPausePreview.layout(width, 240);
            assertNotNull(model);
            assertTrue(model.left() > width / 2 + 102);
            assertTrue(model.left() + model.width() <= width);
            assertTrue(model.top() - 13 > 24);
            assertTrue(model.top() + model.height() <= 240);
        }
    }

}
