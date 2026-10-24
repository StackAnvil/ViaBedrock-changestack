/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.Objects;
import java.util.UUID;

/** Exact native correction, paired with a Java player or controlled-vehicle position packet. */
public record PlayerCorrection(int entityId, UUID uuid, UUID lifetime, int teleportId, long vehicleEpoch,
                               MovementCorrectionTiming timing, Position3f position, Position3f motion,
                               Position2f rotation, Float angularVelocity, float originOffset, float yawOffset, boolean onGround) {

    public static final String CHANNEL = "viabedrock:player_correction_v2";
    public static final Type<PlayerCorrection> TYPE = new Type<>(PlayerCorrection.class) {
        @Override
        public PlayerCorrection read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 2
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported player correction");
            }
            final PlayerCorrection correction = new PlayerCorrection(Types.VAR_INT.readPrimitive(buffer), Types.UUID.read(buffer),
                    Types.UUID.read(buffer), Types.VAR_INT.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer),
                    new MovementCorrectionTiming(Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer),
                            Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer)),
                    readVector(buffer), readVector(buffer), new Position2f(buffer.readFloat(), buffer.readFloat()),
                    buffer.readBoolean() ? buffer.readFloat() : null, buffer.readFloat(), buffer.readFloat(), buffer.readBoolean());
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected player correction fields");
            }
            return correction;
        }

        @Override
        public void write(final ByteBuf buffer, final PlayerCorrection value) {
            Types.VAR_INT.writePrimitive(buffer, 2);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, value.entityId);
            Types.UUID.write(buffer, value.uuid);
            Types.UUID.write(buffer, value.lifetime);
            Types.VAR_INT.writePrimitive(buffer, value.teleportId);
            Types.VAR_LONG.writePrimitive(buffer, value.vehicleEpoch);
            Types.VAR_LONG.writePrimitive(buffer, value.timing.serverTick());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.inputTick());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.inputFrame());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.historyStartTick());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.followingFrame());
            writeVector(buffer, value.position);
            writeVector(buffer, value.motion);
            buffer.writeFloat(value.rotation.x());
            buffer.writeFloat(value.rotation.y());
            buffer.writeBoolean(value.angularVelocity != null);
            if (value.angularVelocity != null) {
                buffer.writeFloat(value.angularVelocity);
            }
            buffer.writeFloat(value.originOffset);
            buffer.writeFloat(value.yawOffset);
            buffer.writeBoolean(value.onGround);
        }
    };

    public PlayerCorrection {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(lifetime, "lifetime");
        Objects.requireNonNull(timing, "timing");
        if (entityId < 0 || (teleportId == 0 ? vehicleEpoch < 0 : vehicleEpoch != -1)) {
            throw new IllegalArgumentException("Invalid player correction identity");
        }
        requireFinite(position);
        requireFinite(motion);
        if (rotation == null || !Float.isFinite(rotation.x()) || !Float.isFinite(rotation.y())
                || angularVelocity != null && !Float.isFinite(angularVelocity)
                || !Float.isFinite(originOffset) || !Float.isFinite(yawOffset)) {
            throw new IllegalArgumentException("Non-finite player correction");
        }
    }

    public boolean vehicle() {
        return this.teleportId == 0;
    }

    public Position3f javaPosition() {
        return this.position.subtract(0F, this.originOffset, 0F);
    }

    public float javaYaw() {
        return this.rotation.y() - this.yawOffset;
    }

    /** Match native float subtraction, multiplication and addition order, without wrapped-angle heuristics. */
    public boolean differs(final Position3f javaPosition, final Position3f velocity, final boolean ground,
                           final Position2f javaRotation, final Float angular) {
        final Position3f nativePosition = javaPosition.add(0F, this.originOffset, 0F);
        return this.onGround != ground || squaredDifference(this.position, nativePosition) > 0.00001F
                || squaredDifference(this.motion, velocity) > 0.00001F
                || this.vehicle() && (squaredDifference(this.rotation, new Position2f(javaRotation.x(), javaRotation.y() + this.yawOffset)) > 0.00001F
                || this.angularVelocity != null && angular != null && Math.abs(angular - this.angularVelocity) > 0.0001F);
    }

    private static float squaredDifference(final Position3f a, final Position3f b) {
        final float x = a.x() - b.x();
        final float y = a.y() - b.y();
        final float z = a.z() - b.z();
        return (y * y + x * x) + z * z;
    }

    private static float squaredDifference(final Position2f a, final Position2f b) {
        final float x = a.x() - b.x();
        final float y = a.y() - b.y();
        return y * y + x * x;
    }

    private static void requireFinite(final Position3f value) {
        if (value == null || !Float.isFinite(value.x()) || !Float.isFinite(value.y()) || !Float.isFinite(value.z())) {
            throw new IllegalArgumentException("Non-finite player correction");
        }
    }

    private static Position3f readVector(final ByteBuf buffer) {
        return new Position3f(buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
    }

    private static void writeVector(final ByteBuf buffer, final Position3f value) {
        buffer.writeFloat(value.x());
        buffer.writeFloat(value.y());
        buffer.writeFloat(value.z());
    }

}
