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

import net.pistonmaster.stackanvil.particles.EmitterClock;

import net.pistonmaster.cubeconverter.particle.ParticleComponents;

import java.io.IOException;

/** Native emitter activation, cycle scheduling, and permanent expiration. */
record BedrockParticleLifetime(EmitterClock.Kind kind, BedrockMolang.Program activeTime, BedrockMolang.Program sleepTime,
                               BedrockMolang.Program activation, BedrockMolang.Program expiration) {

    static BedrockParticleLifetime read(final ParticleComponents components) throws IOException {
        final ParticleComponents.EmitterLifetime lifetime;
        try {
            lifetime = components.emitterLifetime();
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid particle lifetime", invalid);
        }
        return new BedrockParticleLifetime(EmitterClock.Kind.valueOf(lifetime.kind().name()),
                AnimationInput.compile(lifetime.activeTime(), 0),
                AnimationInput.compile(lifetime.sleepTime(), 0),
                !lifetime.hasExpression() ? null : AnimationInput.compile(lifetime.activation(), 1),
                !lifetime.hasExpression() ? null : AnimationInput.compile(lifetime.expiration(), 0));
    }

    EmitterClock clock(final BedrockMolang environment) {
        environment.variable(BedrockMolang.EMITTER_AGE, 0);
        return new EmitterClock(this.kind,
                () -> environment.evaluate(this.activeTime, 0),
                () -> environment.evaluate(this.sleepTime, 0),
                this.activation == null ? null : () -> environment.evaluate(this.activation, 1) != 0,
                this.expiration == null ? null : () -> environment.evaluate(this.expiration, 0) != 0,
                (age, lifetime, delta) -> {
                    environment.variable(BedrockMolang.EMITTER_AGE, age);
                    environment.variable(BedrockMolang.EMITTER_LIFETIME, lifetime);
                    environment.clock(age, age, delta);
                });
    }

}
