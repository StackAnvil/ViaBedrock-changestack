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

/** The material of the GPU pipeline being bound, rather than the shared shader program. */
public final class BedrockShaderAlpha {

    public static final float OPAQUE_REFERENCE = -1F;
    private static final ThreadLocal<State> REFERENCE = ThreadLocal.withInitial(State::new);

    private BedrockShaderAlpha() {
    }

    public static float reference(final float fallback) {
        final float value = REFERENCE.get().reference;
        return Float.isNaN(value) ? fallback : value;
    }

    public static void bind(final float reference, final Runnable action) {
        bind(reference, false, action);
    }

    public static boolean masked() {
        return REFERENCE.get().masked;
    }

    public static boolean playerFade() {
        return REFERENCE.get().playerFade;
    }

    public static void bind(final float reference, final boolean masked, final Runnable action) {
        bind(reference, masked, false, action);
    }

    public static void bind(final float reference, final boolean masked, final boolean playerFade, final Runnable action) {
        final State current = REFERENCE.get();
        final float previous = current.reference;
        final boolean previousMask = current.masked;
        final boolean previousFade = current.playerFade;
        current.reference = reference;
        current.masked = masked;
        current.playerFade = playerFade;
        try {
            action.run();
        } finally {
            current.reference = previous;
            current.masked = previousMask;
            current.playerFade = previousFade;
        }
    }

    private static final class State {
        private float reference = Float.NaN;
        private boolean masked;
        private boolean playerFade;
    }

}
