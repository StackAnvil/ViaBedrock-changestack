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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockGlideStopTest {

    @Test
    void jumpPressStopsTheGlideFromTheEleventhFrameAfterItsStart() {
        // Paired 1.26.60.5 captures: presses 5, 9 and 10 frames after StartGliding kept the glide;
        // presses 11, 20 and 22 frames after it sent StopGliding on the press frame.
        for (final int frames : new int[]{0, 5, 9, 10}) {
            assertFalse(BedrockGlideStop.stopsOnJumpPress(frames), "frame " + frames);
        }
        for (final int frames : new int[]{11, 20, 22}) {
            assertTrue(BedrockGlideStop.stopsOnJumpPress(frames), "frame " + frames);
        }
    }

}
