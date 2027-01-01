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
package com.viaversion.viafabricplus.bedrock.input;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockMouseSensitivityTest {

    /** Native Bedrock 1.26.60.5 yaw per raw mouse count, from 200-count turns in PlayerAuthInput recordings. */
    @ParameterizedTest
    @CsvSource({"0.0, 0.00759369", "0.1, 0.04717415", "0.25, 0.11434685", "0.5, 0.25985122",
        "0.75, 0.44351494", "0.9, 0.57072869", "1.0, 0.66232414"})
    void javaTurnMatchesMeasuredNativeTurn(final double sensitivity, final double nativeDegreesPerCount) {
        assertEquals(nativeDegreesPerCount, javaDegreesPerCount(sensitivity), 0.0000001D);
    }

    @Test
    void turnRateRisesBetweenMeasurements() {
        double previous = javaDegreesPerCount(0.0D);
        for (int step = 1; step <= 100; step++) {
            final double current = javaDegreesPerCount(step / 100.0D);
            assertTrue(current > previous, "rate at " + step / 100.0D);
            previous = current;
        }
    }

    /** Java's MouseHandler and Entity.turn arithmetic for a sensitivity option value. */
    private static double javaDegreesPerCount(final double sensitivity) {
        final double f = BedrockMouseSensitivity.javaSensitivity(sensitivity) * 0.6F + 0.2F;
        return f * f * f * 8.0D * 0.15F;
    }

}
