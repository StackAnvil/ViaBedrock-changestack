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
package com.viaversion.viafabricplus.bedrock.inventory;

import com.viaversion.viaversion.api.minecraft.GlobalBlockPosition;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.raphimc.viabedrock.api.model.LastDeathLocation;

/** Updates the recovery compass target between Java respawn packets. */
public record LastDeathLocationPayload(LastDeathLocation location) implements CustomPacketPayload {

    public static final Type<LastDeathLocationPayload> TYPE = new Type<>(Identifier.parse(LastDeathLocation.CHANNEL));
    public static final StreamCodec<RegistryFriendlyByteBuf, LastDeathLocationPayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> LastDeathLocation.TYPE.write(buffer, payload.location),
            buffer -> new LastDeathLocationPayload(LastDeathLocation.TYPE.read(buffer)));

    public Optional<GlobalPos> javaLocation() {
        final GlobalBlockPosition position = this.location.position();
        if (position == null) {
            return Optional.empty();
        }
        return Optional.of(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, Identifier.parse(position.dimension())),
            new BlockPos(position.x(), position.y(), position.z())));
    }

    @Override
    public Type<LastDeathLocationPayload> type() {
        return TYPE;
    }

}
