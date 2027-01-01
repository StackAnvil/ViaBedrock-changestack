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
package com.viaversion.viafabricplus.bedrock.settings.base;

import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;

/** Fabric's codec registry is global, even for channels we never advertise on this connection. */
public final class OptionalPayload {

    private OptionalPayload() {
    }

    public static <T extends CustomPacketPayload> void register(final CustomPacketPayload.Type<T> type,
            final StreamCodec<RegistryFriendlyByteBuf, T> codec, final Class<T> payload, final BooleanSupplier enabled) {
        PayloadTypeRegistry.clientboundPlay().register(new CustomPacketPayload.Type<>(type.id()), guarded(type, codec, payload, enabled));
    }

    static <T extends CustomPacketPayload> StreamCodec<RegistryFriendlyByteBuf, CustomPacketPayload> guarded(
            final CustomPacketPayload.Type<T> type, final StreamCodec<RegistryFriendlyByteBuf, T> codec,
            final Class<T> payload, final BooleanSupplier enabled) {
        return StreamCodec.of((buffer, value) -> codec.encode(buffer, payload.cast(value)), buffer -> {
            if (enabled.getAsBoolean()) {
                return codec.decode(buffer);
            }
            buffer.skipBytes(buffer.readableBytes());
            return new DiscardedPayload(type.id());
        });
    }

}
