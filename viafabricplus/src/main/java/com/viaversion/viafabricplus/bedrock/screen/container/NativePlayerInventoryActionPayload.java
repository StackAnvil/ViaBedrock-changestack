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
import net.raphimc.viabedrock.api.model.NativePlayerInventoryAction;

public record NativePlayerInventoryActionPayload(NativePlayerInventoryAction action) implements CustomPacketPayload {

    public static final Type<NativePlayerInventoryActionPayload> TYPE = new Type<>(Identifier.parse(NativePlayerInventoryAction.CHANNEL));
    public static final Type<NativePlayerInventoryActionPayload> AUTO_DESTROY_TYPE = new Type<>(Identifier.parse(NativePlayerInventoryAction.AUTO_DESTROY_CHANNEL));
    public static final StreamCodec<RegistryFriendlyByteBuf, NativePlayerInventoryActionPayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> NativePlayerInventoryAction.TYPE.write(buffer, payload.action),
            buffer -> new NativePlayerInventoryActionPayload(NativePlayerInventoryAction.TYPE.read(buffer)));

    @Override
    public Type<NativePlayerInventoryActionPayload> type() {
        return this.action.kind() == NativePlayerInventoryAction.Kind.AUTO_DESTROY ? AUTO_DESTROY_TYPE : TYPE;
    }

}
