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
package com.viaversion.viafabricplus.bedrock.render.light;

import java.util.ArrayDeque;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockEndFlashTest {

    @Test
    void flashesWithTheNativeSineCurveThenPausesForTheDrawnLength() {
        final BedrockEndFlash flash = new BedrockEndFlash(() -> 0.5);
        // A midpoint draw gives a 3 s flash and a 6.5 s pause.
        for (int tick = 1; tick <= 15; tick++) {
            flash.tick();
        }
        assertEquals(0.70710677F, flash.intensity(false), 1.0E-6F);
        for (int tick = 16; tick <= 30; tick++) {
            flash.tick();
        }
        assertEquals(1F, flash.intensity(false), 1.0E-6F);
        assertEquals(1F / 3F, flash.intensity(true), 1.0E-6F);
        for (int tick = 31; tick <= 60; tick++) {
            flash.tick();
        }
        assertEquals(0F, flash.intensity(false));
        for (int tick = 61; tick <= 189; tick++) {
            flash.tick();
            assertEquals(0F, flash.intensity(false));
        }
        flash.tick();
        assertEquals((float) Math.sin(Math.PI / 60.0), flash.intensity(false), 1.0E-6F);
    }

    @Test
    void drawsThePauseBeforeTheFlashAndUsesTheNativeBounds() {
        final var draws = new ArrayDeque<>(List.of(0.0, 1.0, 0.0, 0.5, 0.5, 1.0));
        final BedrockEndFlash flash = new BedrockEndFlash(draws::removeFirst);
        int flashTicks = 0;
        for (flash.tick(); flash.intensity(false) > 0F; flash.tick()) {
            flashTicks++;
        }
        // The final flash tick resets the intensity, so a 5 s flash shows 99 lit ticks.
        assertEquals(99, flashTicks);
        // The 3 s pause counts the dark final flash tick, so the next flash lights 60 ticks after it.
        int ticksUntilLit = 0;
        do {
            flash.tick();
            ticksUntilLit++;
        } while (flash.intensity(false) == 0F);
        assertEquals(60, ticksUntilLit);
    }

    @Test
    void playsTheSoundOnEachFirstLitTickAtTheNativeOffset() {
        // Pause 3 s and flash 1 s, then the next flash length, the yaw and pitch draws, and the next pause.
        final var draws = new ArrayDeque<>(List.of(0.0, 0.0, 0.0, 0.75, 0.5, 0.0));
        final BedrockEndFlash flash = new BedrockEndFlash(draws::removeFirst);
        flash.tick();
        assertTrue(flash.soundThisTick());
        // The angles start at 0, so the first sound plays straight above the player.
        assertArrayEquals(new double[]{0, 50, 0}, flash.soundOffset(), 1.0E-9);
        int ticks = 1;
        do {
            flash.tick();
            ticks++;
            if (flash.soundThisTick()) {
                break;
            }
        } while (ticks < 200);
        // The 1 s flash ends on tick 20, and the next flash lights 60 ticks later.
        assertEquals(80, ticks);
        assertTrue(flash.intensity(false) > 0F);
        // A yaw of pi/4 turns by 45 degrees plus 0.785, which separates native from a plain radian conversion.
        assertArrayEquals(new double[]{-35.836644, 34.867391, 0}, flash.soundOffset(), 1.0E-5);
        flash.tick();
        assertFalse(flash.soundThisTick());
    }

}
