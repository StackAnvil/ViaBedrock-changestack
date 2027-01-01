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

/** Immutable extraction-frame inputs, independent of entity age and shared material caches. */
public final class BedrockActorGlintFrames {

    private static final long STARTED = System.nanoTime();
    private static volatile Frame current;

    private BedrockActorGlintFrames() {
    }

    /** The local render clock continues through menus, resource replacement and world-time corrections. */
    public static Frame begin(final float speed, final float strength) {
        return begin((System.nanoTime() - STARTED) / 1_000_000_000F, speed, strength);
    }

    static Frame begin(final float seconds, final float speed, final float strength) {
        final var frame = new Frame(seconds, speed, strength);
        current = frame;
        return frame;
    }

    public static Frame current() {
        return current;
    }

    public static void clear() {
        current = null;
    }

    public record Frame(float seconds, float speed, float strength) {
        /** Draw lighting is sampled from each vertex's actual lightmap by the frame-glint pipeline. */
        public BedrockActorGlint sample(final boolean nether, final float scaleU, final float scaleV) {
            return BedrockActorGlint.sample(this.seconds, this.speed, this.strength, scaleU, scaleV,
                    1F, 1F, 1F, nether ? -1F : 1F);
        }
    }

}
