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
package com.viaversion.viafabricplus.bedrock.screen.form;

import com.viaversion.viafabricplus.bedrock.screen.form.BedrockFallbackFormScreen.Thumb;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockFallbackFormScreenTest {

    @Test
    void scrollThumbStaysInsideItsTrackAndDisappearsWithoutOne() {
        // A window shorter than the form header leaves no track, including one whose size cancels the scroll range.
        assertNull(BedrockFallbackFormScreen.thumb(0, 40, 0));
        assertNull(BedrockFallbackFormScreen.thumb(-40, 40, 0));
        assertNull(BedrockFallbackFormScreen.thumb(100, 0, 0));
        // A track shorter than the minimum thumb no longer pushes the thumb above the panel.
        assertEquals(new Thumb(0, 10), BedrockFallbackFormScreen.thumb(10, 100, 100));
        assertEquals(new Thumb(50, 50), BedrockFallbackFormScreen.thumb(100, 100, 100));
    }

}
