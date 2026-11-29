/*
 * This file is part of ViaBedrock - https://github.com/ViaVersionAddons/ViaBedrock
 * Copyright (C) 2026 ViaVersion and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;

/**
 * The native liquid color of one water cauldron. Java water cauldrons have no block entity, so a client that
 * colors them keeps this state per position. {@link Kind#WATER} restores the ordinary water color.
 *
 * @param argb  dye color in ARGB order, used by {@link Kind#DYE}
 * @param potion Java potion identifier whose effect colors Bedrock mixes, used by {@link Kind#POTION}
 */
public record CauldronLiquidMessage(BlockPosition position, Kind kind, int argb, String potion) {

    public static final String CHANNEL = "viabedrock:cauldron_liquid_v1";
    public static final Type<CauldronLiquidMessage> TYPE = new Type<>(CauldronLiquidMessage.class) {
        @Override
        public CauldronLiquidMessage read(final ByteBuf buffer) {
            final BlockPosition position = Types.BLOCK_POSITION1_14.read(buffer);
            final int kind = buffer.readUnsignedByte();
            final CauldronLiquidMessage message = switch (kind) {
                case 0 -> water(position);
                case 1 -> new CauldronLiquidMessage(position, Kind.DYE, buffer.readInt(), null);
                case 2 -> new CauldronLiquidMessage(position, Kind.POTION, 0, Types.STRING.read(buffer));
                default -> throw new IllegalArgumentException("Unknown cauldron liquid " + kind);
            };
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected cauldron liquid fields");
            }
            return message;
        }

        @Override
        public void write(final ByteBuf buffer, final CauldronLiquidMessage message) {
            Types.BLOCK_POSITION1_14.write(buffer, message.position);
            buffer.writeByte(message.kind.ordinal());
            switch (message.kind) {
                case DYE -> buffer.writeInt(message.argb);
                case POTION -> Types.STRING.write(buffer, message.potion);
                case WATER -> {
                }
            }
        }
    };

    public static CauldronLiquidMessage water(final BlockPosition position) {
        return new CauldronLiquidMessage(position, Kind.WATER, 0, null);
    }

    public enum Kind {
        WATER, DYE, POTION
    }

}
