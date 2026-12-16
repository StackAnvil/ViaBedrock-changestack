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

/** Held target admission and successful one-hit survival breaks. */
public record PlayerMiningInput(boolean continuing, boolean instantBreak) {

    public static final String CHANNEL = "viabedrock:mining_input";
    public static final Type<PlayerMiningInput> TYPE = new Type<>(PlayerMiningInput.class) {
        @Override
        public PlayerMiningInput read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported mining input");
            }
            // Keep the original false/true encodings for release and held attack.
            final int flags = buffer.readUnsignedByte();
            return new PlayerMiningInput((flags & 1) != 0, (flags & 2) != 0);
        }

        @Override
        public void write(final ByteBuf buffer, final PlayerMiningInput value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            buffer.writeByte((value.continuing() ? 1 : 0) | (value.instantBreak() ? 2 : 0));
        }
    };

    public PlayerMiningInput(final boolean continuing) {
        this(continuing, false);
    }

}
