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

/** Authoritative state absent from Java's player-position packet, paired with that packet's teleport ID. */
public record PlayerCorrection(int entityId, int teleportId, long tick, boolean onGround) {

    public static final String CHANNEL = "viabedrock:player_correction_v1";
    public static final Type<PlayerCorrection> TYPE = new Type<>(PlayerCorrection.class) {
        @Override
        public PlayerCorrection read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported player correction");
            }
            return new PlayerCorrection(Types.VAR_INT.readPrimitive(buffer), Types.VAR_INT.readPrimitive(buffer),
                    Types.VAR_LONG.readPrimitive(buffer), buffer.readBoolean());
        }

        @Override
        public void write(final ByteBuf buffer, final PlayerCorrection value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, value.entityId());
            Types.VAR_INT.writePrimitive(buffer, value.teleportId());
            Types.VAR_LONG.writePrimitive(buffer, value.tick());
            buffer.writeBoolean(value.onGround());
        }
    };

    public PlayerCorrection {
        if (teleportId == 0 || tick < 0) {
            throw new IllegalArgumentException("Invalid player correction identity");
        }
    }

}
