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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.particles.ParticleCollision;

import com.google.gson.JsonPrimitive;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeSquidInk;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BedrockSquidInkTest {

    private static final NativeSquidInk BABY = new NativeSquidInk(new Position3f(-3F, 63F, 2F),
            new Position3f(0F, 0F, -0.25F), 0.475F, 0.475F, true, true);

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void inkAppearsAfterActivationAndCannotCrossWorlds() {
        final var level = mock(ClientLevel.class);
        final var particles = mock(ParticleEngine.class);
        final var particle = mock(SingleQuadParticle.class);
        when(particles.createParticle(eq(ParticleTypes.GLOW_SQUID_INK), eq(-3D), eq(63D), eq(2D), anyDouble(),
                doubleThat(dy -> dy > 0D), anyDouble())).thenReturn(particle);
        when(particle.getQuadSize(0F)).thenReturn(0.15F);
        when(level.getGameTime()).thenReturn(109L, 110L);
        BedrockSquidInk.queue(level, 100, BABY, true);
        BedrockSquidInk.tick(level, particles);
        verifyNoInteractions(particles);
        BedrockSquidInk.tick(level, particles);
        verify(particle, times(8)).setLifetime(intThat(ticks -> ticks >= 24 && ticks <= 120));
        verify(particle, times(8)).scale(2F);
        verify(particle, times(8)).setColor(floatThat(r -> r >= 0.2F && r <= 0.25F),
                floatThat(g -> g >= 0.8F && g <= 0.85F), floatThat(b -> b >= 0.6F && b <= 0.65F));

        clearInvocations(particles);
        BedrockSquidInk.queue(level, 110, BABY, true);
        BedrockSquidInk.tick(mock(ClientLevel.class), particles);
        when(level.getGameTime()).thenReturn(121L);
        BedrockSquidInk.tick(level, particles);
        verifyNoInteractions(particles);
    }

    @Test
    void authoredEmitterReadsNestedColorAndMotionValues() throws IOException {
        final var context = BedrockSquidInk.environment(BABY, false);
        assertEquals(0.8F, evaluate(context, "variable.color.g"));
        assertEquals(-0.25F, evaluate(context, "variable.direction_vector.z"));
        assertEquals(0.475F, evaluate(context, "variable.aabb_dimension.x"));
        assertEquals(-3F, evaluate(context, "variable.is_outside_water * -3"));
    }

    @Test
    void underwaterInkSlowsWhileDryInkFallsAndStopsAtTheFloor() {
        final var wet = new BedrockSquidInk.Motion(new BedrockSquidInk.Burst(true), new Vector3f(2, 0, 0));
        final var dry = new BedrockSquidInk.Motion(new BedrockSquidInk.Burst(false), new Vector3f(2, 0, 0));
        final BedrockParticleCollision.Terrain air = (_, _, _) -> List.of();
        Vec3 waterPos = Vec3.ZERO;
        Vec3 airPos = Vec3.ZERO;
        for (int i = 0; i < 20; i++) {
            waterPos = waterPos.add(new Vec3(wet.advance(air, waterPos)));
            airPos = airPos.add(new Vec3(dry.advance(air, airPos)));
        }
        assertEquals(0.9975, waterPos.x, 0.001);
        assertEquals(0, waterPos.y, 0.0001);
        assertEquals(waterPos.x, airPos.x, 0.0001);
        assertEquals(-1.0025, airPos.y, 0.001);

        final BedrockParticleCollision.Terrain floor = (x, y, z) -> y == -1
                ? List.of(new ParticleCollision.Box(x, y, z, x + 1, 0, z + 1)) : List.of();
        final var start = new Vec3(0.5, 0.12, 0.5);
        final var landed = start.add(new Vec3(dry.advance(floor, start)));
        assertEquals(0.1, landed.y, 0.001);
        assertEquals(0, dry.advance(floor, landed).y, 0.001);
    }

    private static float evaluate(final BedrockMolang context, final String expression) throws IOException {
        return context.evaluate(BedrockMolang.Program.parse(new JsonPrimitive(expression), 0), 0);
    }

}
