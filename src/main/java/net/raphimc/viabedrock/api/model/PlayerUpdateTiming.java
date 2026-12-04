/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import java.util.Objects;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/** The server tick of the local player's next Java attribute or mob effect update, bound to retained input frames. */
public record PlayerUpdateTiming(int entityId, UUID uuid, UUID lifetime, PlayerModeTiming timing) {

    public static final String CHANNEL = "viabedrock:player_update_timing_v1";
    public static final Type<PlayerUpdateTiming> TYPE = new Type<>(PlayerUpdateTiming.class) {
        @Override
        public PlayerUpdateTiming read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported player update timing");
            }
            final var value = new PlayerUpdateTiming(Types.VAR_INT.readPrimitive(buffer), Types.UUID.read(buffer), Types.UUID.read(buffer),
                    new PlayerModeTiming(Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer),
                            Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer), Types.VAR_LONG.readPrimitive(buffer)));
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Trailing player update timing data");
            }
            return value;
        }

        @Override
        public void write(final ByteBuf buffer, final PlayerUpdateTiming value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, value.entityId);
            Types.UUID.write(buffer, value.uuid);
            Types.UUID.write(buffer, value.lifetime);
            Types.VAR_LONG.writePrimitive(buffer, value.timing.tick());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.inputTick());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.inputFrame());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.historyStartTick());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.sourceFrame());
            Types.VAR_LONG.writePrimitive(buffer, value.timing.followingFrame());
        }
    };

    public PlayerUpdateTiming {
        Objects.requireNonNull(uuid);
        Objects.requireNonNull(lifetime);
        Objects.requireNonNull(timing);
    }

}
