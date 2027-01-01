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

import net.pistonmaster.cubeconverter.particle.ParticleComponents;
import org.joml.Vector3f;

/** Attached birth transforms precede initialization and inherited velocity. */
record BedrockParticleSpace(boolean position, boolean rotation, boolean velocity) {

    static BedrockParticleSpace read(final ParticleComponents components) {
        final var space = components.localSpace();
        return new BedrockParticleSpace(space.position(), space.rotation(), space.velocity());
    }

    EventPoint event(final boolean actor, final Vector3f particlePosition, final Vector3f particleVelocity,
                     final Vector3f emitterPosition, final Vector3f emitterVelocity) {
        if (!actor) {
            return new EventPoint(new Vector3f(particlePosition).add(emitterPosition),
                new Vector3f(particleVelocity).add(emitterVelocity));
        }
        if (!this.position && !this.rotation) {
            return new EventPoint(new Vector3f(particlePosition), new Vector3f(particleVelocity));
        }
        return new EventPoint(new Vector3f(emitterPosition), new Vector3f(emitterVelocity));
    }

    void birth(final BedrockParticleAttachment.Matrix matrix, final boolean found,
               final Vector3f position, final Vector3f velocity, final Vector3f facing,
               final Runnable initialize, final Vector3f inherited) {
        if (matrix != null) {
            if (!this.position || found) {
                matrix.position(position);
            }
            if (!this.rotation || found) {
                matrix.direction(velocity);
                matrix.direction(facing);
            }
        }
        initialize.run();
        if (this.velocity) {
            velocity.add(inherited);
        }
    }

    record EventPoint(Vector3f position, Vector3f velocity) {
    }

}
