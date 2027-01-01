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
package com.viaversion.viafabricplus.bedrock.render.shapes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.model.PrimitiveShapesMessage;

public record PrimitiveShapesPayload(PrimitiveShapesMessage message) implements CustomPacketPayload {

    public static final Type<PrimitiveShapesPayload> TYPE = new Type<>(Identifier.parse(PrimitiveShapesMessage.CHANNEL));
    public static final StreamCodec<RegistryFriendlyByteBuf, PrimitiveShapesPayload> CODEC = CustomPacketPayload.codec(
        (payload, buffer) -> PrimitiveShapesMessage.TYPE.write(buffer, payload.message),
        buffer -> new PrimitiveShapesPayload(PrimitiveShapesMessage.TYPE.read(buffer)));

    @Override
    public Type<PrimitiveShapesPayload> type() {
        return TYPE;
    }

}
