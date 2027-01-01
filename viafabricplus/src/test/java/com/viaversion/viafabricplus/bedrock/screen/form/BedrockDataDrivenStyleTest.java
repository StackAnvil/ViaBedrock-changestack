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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockDataDrivenStyleTest {

    @Test
    void sliderTextUsesToFixedOrJavaScriptNumberFormatting() {
        assertEquals("5", BedrockDataDrivenStyle.sliderText(5, -1));
        assertEquals("0.30000000000000004", BedrockDataDrivenStyle.sliderText(.1 + .2, -1));
        assertEquals("1e-7", BedrockDataDrivenStyle.sliderText(1e-7, -1));
        assertEquals("2.50", BedrockDataDrivenStyle.sliderText(2.5, 2));
        // toFixed rounds the exact binary value: 1.005 is stored below 1.005.
        assertEquals("1.00", BedrockDataDrivenStyle.sliderText(1.005, 2));
        assertEquals("-3", BedrockDataDrivenStyle.sliderText(-2.5, 0));
    }

    @Test
    void sliderUsesTheLowerStopForAnEquidistantServerValue() {
        assertEquals(4, BedrockDataDrivenStyle.nearestStop(45, 0, 10, 11));
        assertEquals(5, BedrockDataDrivenStyle.nearestStop(Math.nextUp(45D), 0, 10, 11));
        assertEquals(1, BedrockDataDrivenStyle.nearestStop(-1.25, -5, 2.5, 5));
    }

    @Test
    void sliderStopsStartAtTheMinimumAndDefaultTheZeroStepToOne() {
        assertEquals(5, BedrockDataDrivenStyle.stops(0, 10, 2.5));
        assertEquals(11, BedrockDataDrivenStyle.stops(0, 10, 0));
        assertEquals(3, BedrockDataDrivenStyle.nearestStop(7.4, 0, 2.5, 5));
    }

    @Test
    void textShadowsTakeTheColorOfTheThemeValue() {
        // The modal form theme gives text a 0.2rem shadow in 40% black.
        assertEquals(0x66000000, BedrockDataDrivenStyle.shadow("0.2rem 0.2rem rgba(0,0,0,0.4)"));
        assertEquals(0, BedrockDataDrivenStyle.shadow("none"));
    }

    @Test
    void aFormAtItsHeightLimitTakesEightyPercentOfTheExactWindowHeight() {
        // Native custom forms at the limit are 278, 209 and 225 units high in 694, 1047 and 1407 pixel windows. The
        // viewport rounded up to whole units (262 at 1080p) gave 210.
        assertEquals(278, BedrockDataDrivenScreen.panelHeight(1000, BedrockDataDrivenScreen.pageHeight(694, 2)), 1e-6);
        assertEquals(209, BedrockDataDrivenScreen.panelHeight(1000, BedrockDataDrivenScreen.pageHeight(1047, 4)), 1e-6);
        assertEquals(225, BedrockDataDrivenScreen.panelHeight(1000, BedrockDataDrivenScreen.pageHeight(1407, 5)), 1e-6);
        // A shorter form keeps its natural height.
        assertEquals(40.5F, BedrockDataDrivenScreen.panelHeight(40.5F, BedrockDataDrivenScreen.pageHeight(694, 2)), 1e-6);
    }

    @Test
    void imagesFollowTheOreUiPackRule() {
        assertTrue(BedrockDataDrivenStyle.packImage("textures/ui/icon", "pack"));
        assertFalse(BedrockDataDrivenStyle.packImage("https://example.com/a.png", "pack"));
        assertFalse(BedrockDataDrivenStyle.packImage("textures/ui/icon", "0575c61f-a5da-4b7f-9961-ffda2908861e"));
    }

    @Test
    void theSwitchThumbStepsThroughItsKeyframesThenRests() {
        assertArrayEquals(new float[] {13, 16}, BedrockDataDrivenScreen.switchFrame(true, 0, 1000));
        assertArrayEquals(new float[] {-1, 16}, BedrockDataDrivenScreen.switchFrame(false, 0, 1000));
        assertArrayEquals(new float[] {3, 20}, BedrockDataDrivenScreen.switchFrame(true, 1000, 1070));
        assertArrayEquals(new float[] {13, 16}, BedrockDataDrivenScreen.switchFrame(true, 1000, 1300));
    }

}
