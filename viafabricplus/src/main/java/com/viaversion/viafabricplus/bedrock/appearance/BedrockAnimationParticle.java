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

import net.pistonmaster.cubeconverter.animation.AnimationEvents;
import java.util.List;
import java.io.IOException;
import java.util.ArrayList;

/** Particle declarations in stable timeline or controller entry order. */
public record BedrockAnimationParticle(float time, String effect, String locator, boolean attached,
                                      BedrockMolang.Program initialization) {

    static List<BedrockAnimationParticle> from(final AnimationEvents events) throws IOException {
        final List<BedrockAnimationParticle> result = new ArrayList<>();
        for (final var particle : events.particles()) {
            result.add(new BedrockAnimationParticle(particle.time(), particle.effect(), particle.locator(),
                    particle.attached(), AnimationInput.compile(particle.initialization())));
        }
        return List.copyOf(result);
    }

    public static final class Cue {
        final BedrockAnimationParticle declaration;
        final BedrockMolang environment;

        Cue(final BedrockAnimationParticle declaration, final BedrockMolang environment) {
            this.declaration = declaration;
            this.environment = environment;
        }

        public BedrockAnimationParticle declaration() {
            return this.declaration;
        }
    }

}
