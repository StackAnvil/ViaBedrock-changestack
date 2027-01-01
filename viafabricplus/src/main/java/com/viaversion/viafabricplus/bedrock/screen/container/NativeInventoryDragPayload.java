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
import net.raphimc.viabedrock.api.model.container.Container;

/** Capability marker. Input uses the ordered Java quick-craft phases. */
public record NativeInventoryDragPayload() implements CustomPacketPayload {

    public static final Type<NativeInventoryDragPayload> TYPE = new Type<>(Identifier.parse(Container.INCREMENTAL_DRAG_CHANNEL));
    public static final StreamCodec<RegistryFriendlyByteBuf, NativeInventoryDragPayload> CODEC = CustomPacketPayload.codec(
            (_, _) -> {
            }, buffer -> {
                if (buffer.isReadable()) {
                    throw new IllegalArgumentException("Unexpected incremental drag fields");
                }
                return new NativeInventoryDragPayload();
            });

    @Override
    public Type<NativeInventoryDragPayload> type() {
        return TYPE;
    }

}
