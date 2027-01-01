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
package com.viaversion.viafabricplus.bedrock.render;

import java.util.List;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.NativeBossBarTints;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class BedrockBossBarTintsTest {

    private static final UUID DRAGON = new UUID(1, 2);
    private static final UUID WITHER = new UUID(3, 4);

    @AfterEach
    void clear() {
        BedrockBossBarTints.clear();
    }

    @Test
    void partialProgressClipsOnlyTheCenterWhileFullProgressIncludesBothCaps() {
        // At scale two the native 75% bar runs from x=459 up to x=728 (exclusive).
        assertEquals(269, BedrockBossBarTints.fillPixels(0.75F, 182, 2));
        assertEquals(130, BedrockBossBarTints.fillPixels(0.35F, 182, 2));
        assertEquals(251, BedrockBossBarTints.fillPixels(0.70F, 182, 2));
        assertEquals(8, BedrockBossBarTints.fillPixels(0.001F, 182, 2));
        assertEquals(355, BedrockBossBarTints.fillPixels(0.999F, 182, 2));
        assertEquals(0, BedrockBossBarTints.fillPixels(0F, 182, 2));
        assertEquals(364, BedrockBossBarTints.fillPixels(1F, 182, 2));
    }

    @Test
    void almostFullBarsStretchTheShadedColumnBeforeTheRightCap() {
        // The tint changes at x=746 for 98.5% and x=745 at full health, measured from x=459.
        assertEquals(287, BedrockBossBarTints.shadeStart(0.985F, 182, 2, 351));
        assertEquals(286, BedrockBossBarTints.shadeStart(1F, 182, 2, 364));
    }

    @Test
    void aSnapshotReplacesBarsTheServerNoLongerShows() {
        BedrockBossBarTints.accept(new NativeBossBarTints(List.of(
            new NativeBossBarTints.Bar(DRAGON, 0xFF00FF), new NativeBossBarTints.Bar(WITHER, 0x663399))));
        BedrockBossBarTints.accept(new NativeBossBarTints(List.of(new NativeBossBarTints.Bar(WITHER, 0x663399))));

        assertNull(BedrockBossBarTints.argb(DRAGON));
        assertEquals(0xFF663399, BedrockBossBarTints.argb(WITHER));
    }

    @Test
    void disconnectReturnsBarsToJavaColors() {
        BedrockBossBarTints.accept(new NativeBossBarTints(List.of(new NativeBossBarTints.Bar(DRAGON, 0xFF00FF))));
        BedrockBossBarTints.clear();

        assertNull(BedrockBossBarTints.argb(DRAGON));
    }

}
