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
package net.raphimc.viabedrock.protocol.types.model;

import com.viaversion.viaversion.api.type.Type;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** Protocol 2193: byte family, signed VarInt tab, boolean filter, signed VarInt layout. */
public final class FurnaceOptionsType extends Type<FurnaceOptions> {

    public FurnaceOptionsType() {
        super(FurnaceOptions.class);
    }

    @Override
    public FurnaceOptions read(final ByteBuf buffer) {
        return new FurnaceOptions(buffer.readUnsignedByte(), BedrockTypes.VAR_INT.readPrimitive(buffer),
                buffer.readBoolean(), BedrockTypes.VAR_INT.readPrimitive(buffer));
    }

    @Override
    public void write(final ByteBuf buffer, final FurnaceOptions value) {
        buffer.writeByte(value.furnaceType());
        BedrockTypes.VAR_INT.writePrimitive(buffer, value.leftTab());
        buffer.writeBoolean(value.filtering());
        BedrockTypes.VAR_INT.writePrimitive(buffer, value.layout());
    }

}
