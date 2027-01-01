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
 * @param legacyEffectColors whether the world's base game version selects the older native effect colors, used by
 *                           {@link Kind#POTION}
 */
public record CauldronLiquidMessage(BlockPosition position, Kind kind, int argb, String potion, boolean legacyEffectColors) {

    public static final String CHANNEL = "viabedrock:cauldron_liquid_v2";
    public static final Type<CauldronLiquidMessage> TYPE = new Type<>(CauldronLiquidMessage.class) {
        @Override
        public CauldronLiquidMessage read(final ByteBuf buffer) {
            final BlockPosition position = Types.BLOCK_POSITION1_14.read(buffer);
            final int kind = buffer.readUnsignedByte();
            final CauldronLiquidMessage message = switch (kind) {
                case 0 -> water(position);
                case 1 -> dye(position, buffer.readInt());
                case 2 -> potion(position, Types.STRING.read(buffer), buffer.readBoolean());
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
                case POTION -> {
                    Types.STRING.write(buffer, message.potion);
                    buffer.writeBoolean(message.legacyEffectColors);
                }
                case WATER -> {
                }
            }
        }
    };

    public static CauldronLiquidMessage water(final BlockPosition position) {
        return new CauldronLiquidMessage(position, Kind.WATER, 0, null, false);
    }

    public static CauldronLiquidMessage dye(final BlockPosition position, final int argb) {
        return new CauldronLiquidMessage(position, Kind.DYE, argb, null, false);
    }

    public static CauldronLiquidMessage potion(final BlockPosition position, final String potion, final boolean legacyEffectColors) {
        return new CauldronLiquidMessage(position, Kind.POTION, 0, potion, legacyEffectColors);
    }

    public enum Kind {
        WATER, DYE, POTION
    }

}
