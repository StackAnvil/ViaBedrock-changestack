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

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** World emitters with a shared fallback, initial velocity and billboard scale. */
public record NativeParticleBurstMessage(NativeParticlePlaybackMessage particle, Position3f velocity, float scale, int copies) {

    public static final String CHANNEL = "viabedrock:particle_burst";
    public static final Type<NativeParticleBurstMessage> TYPE = new Type<>(NativeParticleBurstMessage.class) {
        @Override
        public NativeParticleBurstMessage read(final ByteBuf buffer) {
            final int copies = Types.VAR_INT.readPrimitive(buffer);
            final Position3f velocity = BedrockTypes.POSITION_3F.read(buffer);
            final float scale = buffer.readFloat();
            return new NativeParticleBurstMessage(NativeParticlePlaybackMessage.TYPE.read(buffer), velocity, scale, copies);
        }

        @Override
        public void write(final ByteBuf buffer, final NativeParticleBurstMessage value) {
            Types.VAR_INT.writePrimitive(buffer, value.copies);
            BedrockTypes.POSITION_3F.write(buffer, value.velocity);
            buffer.writeFloat(value.scale);
            NativeParticlePlaybackMessage.TYPE.write(buffer, value.particle);
        }
    };

    public NativeParticleBurstMessage {
        if (copies < 1 || copies > 500 || !velocity.isFinite() || !Float.isFinite(scale) || scale <= 0F || particle.actor() != null) {
            throw new IllegalArgumentException("Invalid world particle burst");
        }
    }

}
