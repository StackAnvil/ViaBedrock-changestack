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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorGlintFramesTest {

    @AfterEach
    void clear() {
        BedrockActorGlintFrames.clear();
    }

    @Test
    void retainsCapturedTimeAndOptionsForQueuedDrawsAfterReplacementAndDisconnect() {
        final var first = BedrockActorGlintFrames.begin(1.375F, .5F, .75F);
        final var before = first.sample(false, .5F, .5F);
        final var replacement = BedrockActorGlintFrames.begin(9F, 2F, .25F);
        assertSame(replacement, BedrockActorGlintFrames.current());
        assertNotEquals(before, replacement.sample(false, .5F, .5F));
        BedrockActorGlintFrames.clear();
        assertNull(BedrockActorGlintFrames.current());
        assertEquals(before, first.sample(false, .5F, .5F));
        assertEquals(1.375F, first.seconds());
        assertEquals(.5F, first.speed());
        assertEquals(.75F, first.strength());
    }

    @Test
    void keepsDimensionSignOutOfClockAndTextureTransforms() {
        final var frame = BedrockActorGlintFrames.begin(2.345F, .75F, .8F);
        final var overworld = frame.sample(false, .5F, 2F);
        final var nether = frame.sample(true, .5F, 2F);
        assertEquals(overworld.firstOffset(), nether.firstOffset());
        assertEquals(overworld.secondOffset(), nether.secondOffset());
        assertEquals(overworld.firstAngle(), nether.firstAngle());
        assertEquals(overworld.secondAngle(), nether.secondAngle());
        assertEquals(overworld.scaleU(), nether.scaleU());
        assertEquals(overworld.scaleV(), nether.scaleV());
        assertEquals(1F, overworld.tileAlpha());
        assertEquals(-1F, nether.tileAlpha());
    }

}
