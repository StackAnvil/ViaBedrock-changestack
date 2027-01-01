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

import net.pistonmaster.stackanvil.particles.ParticlePopulation;

import java.util.Map;

/** Live registration counts and particle populations published after a complete manager batch. */
final class BedrockParticleCounts extends ParticlePopulation {

    private static final BedrockActorAnimation.Query ZERO = _ -> 0F;
    static final Map<String, Object> UNBOUND = Map.of(
            "effect_emitter_count", ZERO, "effect_particle_count", ZERO,
            "total_emitter_count", ZERO, "total_particle_count", ZERO);

    Map<String, Object> queries(final String effect) {
        return Map.of(
                "effect_emitter_count", (BedrockActorAnimation.Query) _ -> asFloat(emitters(effect)),
                "effect_particle_count", (BedrockActorAnimation.Query) _ -> asFloat(particles(effect)),
                "total_emitter_count", (BedrockActorAnimation.Query) _ -> asFloat(totalEmitters()),
                "total_particle_count", (BedrockActorAnimation.Query) _ -> asFloat(totalParticles()));
    }

}
