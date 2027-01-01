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
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.Objects;

/**
 * Completed local physics for one Java movement frame, admitted through the Java movement gates.
 * {@code serverCrawling} is the CRAWLING actor flag that the client had received from the server when it evaluated the frame.
 * {@code stopGliding} reports that the frame ended a glide locally, before its travel, as native StopGlidingIntentSystem does.
 */
public record PlayerPrediction(long frameId, Position3f position, Position3f motion, PlayerPosture posture, boolean horizontalCollision, boolean verticalCollision, boolean groundJump, boolean inWater, float itemUseScale, boolean serverCrawling, boolean stopGliding, boolean replayed) {

    public static final String CHANNEL = "viabedrock:player_prediction_v9";
    public static final Type<PlayerPrediction> TYPE = new Type<>(PlayerPrediction.class) {
        @Override
        public PlayerPrediction read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 9
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported player prediction");
            }
            final long frameId = Types.VAR_LONG.readPrimitive(buffer);
            final Position3f position = readVector(buffer);
            final Position3f motion = readVector(buffer);
            final int flags = buffer.readUnsignedByte();
            final float itemUseScale = buffer.readFloat();
            final int actions = buffer.readUnsignedByte();
            return new PlayerPrediction(frameId, position, motion, new PlayerPosture((flags & 1) != 0, (flags & 16) != 0, (flags & 32) != 0), (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0, (flags & 64) != 0, itemUseScale, (flags & 128) != 0, (actions & 1) != 0, (actions & 2) != 0);
        }

        @Override
        public void write(final ByteBuf buffer, final PlayerPrediction value) {
            Types.VAR_INT.writePrimitive(buffer, 9);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_LONG.writePrimitive(buffer, value.frameId());
            writeVector(buffer, value.position());
            writeVector(buffer, value.motion());
            buffer.writeByte((value.posture().swimming() ? 1 : 0) | (value.horizontalCollision() ? 2 : 0) | (value.verticalCollision() ? 4 : 0) | (value.groundJump() ? 8 : 0)
                    | (value.posture().crawling() ? 16 : 0) | (value.posture().sneaking() ? 32 : 0) | (value.inWater() ? 64 : 0) | (value.serverCrawling() ? 128 : 0));
            buffer.writeFloat(value.itemUseScale());
            buffer.writeByte((value.stopGliding() ? 1 : 0) | (value.replayed() ? 2 : 0));
        }
    };

    public PlayerPrediction(final long frameId, final Position3f position, final Position3f motion, final PlayerPosture posture,
                            final boolean horizontalCollision, final boolean verticalCollision, final boolean groundJump,
                            final boolean inWater, final float itemUseScale, final boolean serverCrawling, final boolean stopGliding) {
        this(frameId, position, motion, posture, horizontalCollision, verticalCollision, groundJump, inWater, itemUseScale, serverCrawling, stopGliding, false);
    }

    public PlayerPrediction {
        Objects.requireNonNull(posture, "posture");
        if (frameId < 0) {
            throw new IllegalArgumentException("Invalid player prediction frame identity");
        }
        requireFinite(position);
        requireFinite(motion);
        if (!Float.isFinite(itemUseScale) || itemUseScale < 0F) {
            throw new IllegalArgumentException("Invalid item-use movement scale");
        }
    }

    public boolean matches(final Position3f position) {
        return close(this.position.x(), position.x()) && close(this.position.y(), position.y())
                && close(this.position.z(), position.z());
    }

    private static boolean close(final float expected, final float actual) {
        // Java omits moves below 0.0002 blocks; eye-offset conversion also rounds float coordinates.
        return Math.abs(expected - actual) <= Math.max(0.001F, Math.ulp(actual) * 2F);
    }

    private static void requireFinite(final Position3f vector) {
        if (vector == null || !Float.isFinite(vector.x()) || !Float.isFinite(vector.y()) || !Float.isFinite(vector.z())) {
            throw new IllegalArgumentException("Non-finite player prediction");
        }
    }

    private static Position3f readVector(final ByteBuf buffer) {
        return new Position3f(buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
    }

    private static void writeVector(final ByteBuf buffer, final Position3f vector) {
        buffer.writeFloat(vector.x());
        buffer.writeFloat(vector.y());
        buffer.writeFloat(vector.z());
    }

}
