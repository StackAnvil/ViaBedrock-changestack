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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.type.Type;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.api.model.SoundListenerRange;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** PlaySound positions are signed fixed-point coordinates in eighths of a block. */
public record PlaySound(String name, BlockPosition positionEighths, float volume, float pitch,
                        int loopCount, boolean bypassListenerRange, Long serverHandle, Float playbackPosition, Float startDelay, Long soundOptions) {

    public static final Type<PlaySound> TYPE = new Type<>(PlaySound.class) {
        @Override
        public PlaySound read(final ByteBuf buffer) {
            final String name = BedrockTypes.STRING.read(buffer);
            final BlockPosition position = BedrockTypes.BLOCK_POSITION.read(buffer);
            final float volume = buffer.readFloatLE();
            final float pitch = buffer.readFloatLE();
            final int loops = BedrockTypes.VAR_INT.readPrimitive(buffer);
            final boolean bypassRange = buffer.readBoolean();
            final Long handle = buffer.readBoolean() ? buffer.readLongLE() : null;
            final Float playbackPosition = buffer.readBoolean() ? buffer.readFloatLE() : null;
            final Float startDelay = buffer.readBoolean() ? buffer.readFloatLE() : null;
            final Long soundOptions = buffer.readBoolean() ? BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(buffer) : null;
            return new PlaySound(name, position, volume, pitch, loops, bypassRange, handle, playbackPosition, startDelay, soundOptions);
        }

        @Override
        public void write(final ByteBuf buffer, final PlaySound value) {
            BedrockTypes.STRING.write(buffer, value.name);
            BedrockTypes.BLOCK_POSITION.write(buffer, value.positionEighths);
            buffer.writeFloatLE(value.volume);
            buffer.writeFloatLE(value.pitch);
            BedrockTypes.VAR_INT.writePrimitive(buffer, value.loopCount);
            buffer.writeBoolean(value.bypassListenerRange);
            buffer.writeBoolean(value.serverHandle != null);
            if (value.serverHandle != null) {
                buffer.writeLongLE(value.serverHandle);
            }
            buffer.writeBoolean(value.playbackPosition != null);
            if (value.playbackPosition != null) {
                buffer.writeFloatLE(value.playbackPosition);
            }
            buffer.writeBoolean(value.startDelay != null);
            if (value.startDelay != null) {
                buffer.writeFloatLE(value.startDelay);
            }
            buffer.writeBoolean(value.soundOptions != null);
            if (value.soundOptions != null) {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(buffer, value.soundOptions);
            }
        }
    };

    /** Bedrock 1.26.51.1 admits a request strictly inside its supplied-volume listener radius. */
    public boolean passesListenerRange(final float listenerX, final float listenerY, final float listenerZ) {
        return this.bypassListenerRange || SoundListenerRange.passes(
                new Position3f(this.positionEighths.x() / 8F, this.positionEighths.y() / 8F, this.positionEighths.z() / 8F),
                new Position3f(listenerX, listenerY, listenerZ), this.volume);
    }

}
