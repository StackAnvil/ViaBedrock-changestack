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
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.concurrent.ThreadLocalRandom;

/** A world-space burst keeps the actor's dimensions and heading at the instant of the attack. */
public record NativeSquidInk(Position3f origin, Position3f behind, float width, float height, boolean glow, boolean baby) {

    public static final String CHANNEL = "viabedrock:squid_ink_v1";
    public static final Type<NativeSquidInk> TYPE = new Type<>(NativeSquidInk.class) {
        @Override
        public NativeSquidInk read(final ByteBuf buffer) {
            if (buffer.readableBytes() != 34) {
                throw new IllegalArgumentException("Invalid squid ink payload length");
            }
            return new NativeSquidInk(BedrockTypes.POSITION_3F.read(buffer), BedrockTypes.POSITION_3F.read(buffer),
                    buffer.readFloat(), buffer.readFloat(), buffer.readBoolean(), buffer.readBoolean());
        }

        @Override
        public void write(final ByteBuf buffer, final NativeSquidInk value) {
            BedrockTypes.POSITION_3F.write(buffer, value.origin);
            BedrockTypes.POSITION_3F.write(buffer, value.behind);
            buffer.writeFloat(value.width).writeFloat(value.height).writeBoolean(value.glow).writeBoolean(value.baby);
        }
    };

    public NativeSquidInk {
        if (!Float.isFinite(origin.x()) || !Float.isFinite(origin.y()) || !Float.isFinite(origin.z())
                || !(behind.distanceTo(Position3f.ZERO) <= 0.251F) || !Float.isFinite(width) || width < 0F || !Float.isFinite(height) || height < 0F) {
            throw new IllegalArgumentException("Invalid squid ink geometry");
        }
    }

    public int count() {
        return this.baby ? 8 : 15;
    }

    public float size() {
        return this.baby ? 0.3F : 0.5F;
    }

    public Position3f velocity(final boolean bubble) {
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        final float x = this.behind.x() + (random.nextFloat() * 2F - 1F) * this.width;
        final float y = this.behind.y() + 0.5F + random.nextFloat() * this.height;
        final float z = this.behind.z() + (random.nextFloat() * 2F - 1F) * this.width;
        final float length = (float) Math.sqrt((double) x * x + (double) y * y + (double) z * z);
        // Bedrock normalizes the bubble direction before adding jitter. Convert blocks per second to Java ticks.
        if (bubble) {
            return new Position3f(bubbleVelocity(x / length, random), bubbleVelocity(y / length, random),
                    bubbleVelocity(z / length, random));
        }
        final float scale = (1F + random.nextFloat() + random.nextFloat()) / (20F * length);
        return new Position3f(x * scale, y * scale, z * scale);
    }

    private static float bubbleVelocity(final float direction, final ThreadLocalRandom random) {
        return (direction * 0.2F + random.nextFloat() * 0.04F - 0.02F) * 0.5F;
    }

}
