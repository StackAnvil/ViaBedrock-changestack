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
package com.viaversion.viafabricplus.bedrock.screen.container;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;

/** Both receivers use the family codec, but Java feel requests only menus that exceed six rows. */
public record NativeContainerFamiliesPayload(NativeContainerMessage message, Type<NativeContainerFamiliesPayload> type)
        implements CustomPacketPayload {

    public static final Type<NativeContainerFamiliesPayload> TYPE =
            new Type<>(Identifier.parse(NativeContainerMessage.FAMILIES_CHANNEL));
    public static final Type<NativeContainerFamiliesPayload> OVERSIZED_TYPE =
            new Type<>(Identifier.parse(NativeContainerMessage.OVERSIZED_CHANNEL));
    public static final StreamCodec<RegistryFriendlyByteBuf, NativeContainerFamiliesPayload> CODEC = codec(TYPE);
    public static final StreamCodec<RegistryFriendlyByteBuf, NativeContainerFamiliesPayload> OVERSIZED_CODEC = codec(OVERSIZED_TYPE);

    public NativeContainerFamiliesPayload(final NativeContainerMessage message) {
        this(message, TYPE);
    }

    private static StreamCodec<RegistryFriendlyByteBuf, NativeContainerFamiliesPayload> codec(final Type<NativeContainerFamiliesPayload> type) {
        return CustomPacketPayload.codec(
                (payload, buffer) -> NativeContainerMessage.FAMILIES_TYPE.write(buffer, payload.message),
                buffer -> new NativeContainerFamiliesPayload(NativeContainerMessage.FAMILIES_TYPE.read(buffer), type));
    }

}
