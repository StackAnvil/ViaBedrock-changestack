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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockScreenEffectsTest {

    @Test
    void bothPoisonEffectsUseTheSameResourcePackIcon() {
        assertEquals("textures/ui/poison_effect", BedrockScreenEffects.texture("minecraft:poison"));
        assertEquals("textures/ui/poison_effect", BedrockScreenEffects.texture("minecraft:fatal_poison"));
        assertEquals("textures/ui/raid_omen_effect", BedrockScreenEffects.texture("minecraft:raid_omen"));
    }

    @Test
    void laterArrivalsDoNotRestartTheCurrentAnimationOrSkipUnknownEffects() {
        final var effects = new BedrockScreenEffects();
        effects.enqueue(29);
        for (int i = 0; i < 39; i++) {
            effects.tick();
        }
        effects.enqueue(-1);
        effects.enqueue(28);
        assertEquals(29, effects.current());
        effects.tick();
        assertEquals(-1, effects.current());
        for (int i = 0; i < 39; i++) {
            effects.tick();
        }
        assertEquals(-1, effects.current());
        effects.tick();
        assertEquals(28, effects.current());
        effects.tick();
        effects.clear();
        assertNull(effects.current());
        effects.enqueue(36);
        for (int i = 0; i < 39; i++) {
            effects.tick();
        }
        assertEquals(36, effects.current());
        effects.tick();
        assertNull(effects.current());
    }

    @Test
    void iconGrowsFromFiftyGuiUnitsAndTurnsThroughItsBackFace() {
        assertEquals(-50, BedrockScreenEffects.projection(0, 854, 480).m00(), 0.5);
        assertTrue(BedrockScreenEffects.projection(0.025F, 854, 480).determinant() > 0);
        final var face = BedrockScreenEffects.projection(0.5F, 640, 360);
        // The 1280 by 720 native checkerboard spans 345 to 346 pixels vertically near its peak.
        assertTrue(face.m00() < -220);
        assertEquals(345, face.m11() * 2, 2);
        assertEquals(394, face.m21() * 2, 1);
    }

    @Test
    void tiltedIconStaysInsideTheSmallestJavaViewport() {
        for (int i = 0; i <= 160; i++) {
            final var pose = BedrockScreenEffects.projection(i / 160F, 320, 240);
            for (float x : new float[]{-0.5F, 0.5F}) {
                for (float y : new float[]{-0.75F, 0.25F}) {
                    assertTrue(Math.abs(pose.m00() * x + pose.m10() * y) <= 160);
                    final float screenY = pose.m21() + pose.m01() * x + pose.m11() * y;
                    assertTrue(screenY >= 0 && screenY <= 240);
                }
            }
        }
    }

}
