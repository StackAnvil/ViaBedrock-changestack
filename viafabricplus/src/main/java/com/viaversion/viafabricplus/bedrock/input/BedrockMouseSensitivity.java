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

/**
 * Turns the mouse sensitivity setting into Bedrock's camera speed.
 *
 * <p>Java turns {@code (0.6F * s + 0.2F)^3 * 8 * 0.15F} degrees per mouse count. Bedrock reads the same zero to one
 * setting through a different curve that turns faster for most values. Its closed form was not recovered, so the
 * native rate is interpolated between measured settings.</p>
 */
public final class BedrockMouseSensitivity {

    /** Measured settings. */
    private static final double[] SETTINGS = {0.0D, 0.1D, 0.25D, 0.5D, 0.75D, 0.9D, 1.0D};
    /** Native Bedrock 1.26.60.5 degrees per raw mouse count at each setting, from 200-count turns. */
    private static final double[] DEGREES = {
        0.00759369D, 0.04717415D, 0.11434685D, 0.25985122D, 0.44351494D, 0.57072869D, 0.66232414D};
    private static final double[] SLOPES = slopes();
    private static final double JAVA_TURN_SCALE = 8.0D * 0.15F;

    private BedrockMouseSensitivity() {
    }

    /** Degrees the native client turns per raw mouse count, interpolated without overshoot between measurements. */
    public static double degreesPerCount(final double sensitivity) {
        final double s = Math.clamp(sensitivity, 0.0D, 1.0D);
        int i = 0;
        while (i < SETTINGS.length - 2 && s > SETTINGS[i + 1]) {
            i++;
        }
        final double h = SETTINGS[i + 1] - SETTINGS[i];
        final double t = (s - SETTINGS[i]) / h;
        final double t2 = t * t;
        final double t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * DEGREES[i] + (t3 - 2 * t2 + t) * h * SLOPES[i]
                + (-2 * t3 + 3 * t2) * DEGREES[i + 1] + (t3 - t2) * h * SLOPES[i + 1];
    }

    /** Returns the Java sensitivity value whose cubic curve turns at the native rate for {@code sensitivity}. */
    public static double javaSensitivity(final double sensitivity) {
        return (Math.cbrt(degreesPerCount(sensitivity) / JAVA_TURN_SCALE) - 0.2F) / 0.6F;
    }

    /** Fritsch-Carlson tangents keep the interpolated rate rising between the rising measurements. */
    private static double[] slopes() {
        final int n = SETTINGS.length;
        final double[] secants = new double[n - 1];
        for (int i = 0; i < n - 1; i++) {
            secants[i] = (DEGREES[i + 1] - DEGREES[i]) / (SETTINGS[i + 1] - SETTINGS[i]);
        }
        final double[] slopes = new double[n];
        slopes[0] = secants[0];
        slopes[n - 1] = secants[n - 2];
        for (int i = 1; i < n - 1; i++) {
            final double w1 = 2 * (SETTINGS[i + 1] - SETTINGS[i]) + (SETTINGS[i] - SETTINGS[i - 1]);
            final double w2 = (SETTINGS[i + 1] - SETTINGS[i]) + 2 * (SETTINGS[i] - SETTINGS[i - 1]);
            slopes[i] = (w1 + w2) / (w1 / secants[i - 1] + w2 / secants[i]);
        }
        return slopes;
    }

}
