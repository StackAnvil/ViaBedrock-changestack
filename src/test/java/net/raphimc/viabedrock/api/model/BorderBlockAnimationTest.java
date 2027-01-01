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
package net.raphimc.viabedrock.api.model;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorderBlockAnimationTest {

    @Test
    void borderBlockAddsRisingDustInItsTopAndFallingDustOneBlockLower() {
        final List<BorderBlockAnimation.Particle> particles = new ArrayList<>();
        BorderBlockAnimation.animate(3, -5, 7, new Random(1), particles);

        final int pairs = particles.size() / 2;
        assertTrue(pairs >= 1 && pairs <= 5, "pairs " + pairs);
        for (int i = 0; i < particles.size(); i += 2) {
            final BorderBlockAnimation.Particle rising = particles.get(i);
            final BorderBlockAnimation.Particle falling = particles.get(i + 1);
            assertEquals(ParticleType.RisingBorderDust, rising.type());
            assertEquals(ParticleType.FallingBorderDust, falling.type());
            final Position3f position = rising.position();
            assertTrue(position.x() >= 3.4F && position.x() <= 3.6F, "x " + position.x());
            assertTrue(position.y() >= -4.3F && position.y() <= -4F, "y " + position.y());
            assertTrue(position.z() >= 7.4F && position.z() <= 7.6F, "z " + position.z());
            assertEquals(new Position3f(position.x(), position.y() - 1F, position.z()), falling.position());
        }
    }

    @Test
    void tickSamplesOneHundredBlocksWithinFifteenOfThePlayer() {
        final List<int[]> samples = new ArrayList<>();
        final List<BorderBlockAnimation.Particle> particles = BorderBlockAnimation.tick(new Position3f(10.5F, 64.62F, -20.5F), new Random(7), (x, y, z) -> {
            samples.add(new int[]{x, y, z});
            return false;
        });

        assertTrue(particles.isEmpty());
        assertEquals(BorderBlockAnimation.SAMPLES, samples.size());
        for (int[] sample : samples) {
            // Truncation keeps -20.5 + offset toward zero, so z spans -35 to -5.
            assertTrue(sample[0] >= -4 && sample[0] <= 25, "x " + sample[0]);
            assertTrue(sample[1] >= 49 && sample[1] <= 79, "y " + sample[1]);
            assertTrue(sample[2] >= -35 && sample[2] <= -5, "z " + sample[2]);
        }
    }

}
