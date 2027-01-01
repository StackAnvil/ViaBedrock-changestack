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
package net.raphimc.viabedrock.protocol.packet;

import net.raphimc.viabedrock.api.model.MolangVariables;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTableReactionType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.SpawnParticleEffect;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class LabTableParticlesTest {

    @Test
    void largeSmokeDrawsItsOwnMotionAndSizeAfterSamplingThePosition() {
        final Random random = mock(Random.class);
        when(random.nextFloat()).thenReturn(0F, 0.75F, 0.5F, 0.25F, 0.5F, 0F);
        when(random.nextInt(100, 300)).thenReturn(275);
        final var smoke = LabTableParticles.Smoke.sample(Position3f.ZERO, true, random);
        assertEquals(new Position3f(-0.75F, 0.125F, 0F), smoke.position());
        assertEquals(0.05F, smoke.velocity().x(), 0.00001F);
        assertEquals(0.025F, smoke.velocity().y());
        assertEquals(-0.1F, smoke.velocity().z());
        assertEquals(2.75F, smoke.scale());
    }

    @Test
    void fertilizerSnapsToTheCellAboveTheTableWithoutExtraSpread() throws IOException {
        final var effect = LabTableParticles.fertilizer(new Position3f(-12.5F, -2F, 5.5F), 0);
        assertEquals(new Position3f(-12.5F, -1.5F, 5.5F), effect.position());
        final var entries = MolangVariables.parse(effect.molangVariables()).entries();
        assertEquals(new MolangVariables.Member("variable.emitter_intensity", new MolangVariables.Scalar(1F)), entries.get(1));
        assertEquals(new MolangVariables.Member("variable.emitter_radius", new MolangVariables.Scalar(0F)), entries.get(3));
    }

    @Test
    void heatBlockDustUsesIndependentPositionAndDirectionAndRisesAboveTheTable() throws IOException {
        final Random random = mock(Random.class);
        when(random.nextFloat()).thenReturn(0F, 0.75F, 0.5F, 0.25F, 0.5F, 0F);
        final var effects = new ArrayList<SpawnParticleEffect>();
        LabTableParticles.emit(LabTableReactionType.HeatBlock, new Position3f(0.5F, 64F, -0.5F), 1, random, effects::add);
        assertEquals(150, effects.size());
        assertEquals("minecraft:lab_table_heatblock_dust_particle", effects.get(99).identifier());
        assertEquals("minecraft:basic_smoke_particle", effects.get(100).identifier());
        assertNull(effects.get(100).molangVariables());
        final SpawnParticleEffect first = effects.getFirst();
        assertEquals("minecraft:lab_table_heatblock_dust_particle", first.identifier());
        assertEquals(SpawnParticleEffect.WORLD, first.actorUniqueId());
        assertEquals(1, first.dimension());
        assertEquals(0.1F, first.position().x(), 0.00001F);
        assertEquals(64.125F, first.position().y());
        assertEquals(-0.5F, first.position().z());
        final var direction = MolangVariables.parse(first.molangVariables()).entries().getFirst();
        assertEquals("variable.direction", direction.name());
        final var axes = ((MolangVariables.Members) direction.value()).entries();
        assertEquals(new MolangVariables.Member("x", new MolangVariables.Scalar(1F)), axes.get(0));
        assertEquals(new MolangVariables.Member("y", new MolangVariables.Scalar(0.5F)), axes.get(1));
        assertEquals(new MolangVariables.Member("z", new MolangVariables.Scalar(-2F)), axes.get(2));
    }

}
