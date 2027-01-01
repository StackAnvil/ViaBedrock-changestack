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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.GlobalBlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;

public final class SpawnPositionStorage implements StorableObject {

    private static final BlockPosition UNSET = new BlockPosition(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
    private GlobalBlockPosition worldSpawn;
    private PlayerSpawn playerSpawn;

    public SpawnPositionStorage(final BlockPosition initialSpawn) {
        this.setWorldSpawn(Dimension.OVERWORLD, initialSpawn);
    }

    public PlayerSpawn playerSpawn() {
        return this.playerSpawn;
    }

    public void setPlayerSpawn(final int dimensionId, final BlockPosition position, final BlockPosition block) {
        if (dimensionId == 3 && UNSET.equals(position) && UNSET.equals(block)) {
            this.playerSpawn = null;
            return;
        }
        final Dimension dimension = Dimension.getByValue(dimensionId);
        if (dimension != null && !UNSET.equals(position)) {
            this.playerSpawn = new PlayerSpawn(dimension, position, UNSET.equals(block) ? null : block);
        }
    }

    public boolean setWorldSpawn(final Dimension dimension, final BlockPosition position) {
        // Java packs X and Z into 26 bits and Y into 12. BDS can send an unresolved Y of 32767 on join.
        if (dimension == null || position.x() < -33554432 || position.x() >= 33554432
                || position.z() < -33554432 || position.z() >= 33554432
                || position.y() < -2048 || position.y() >= 2048) {
            return false;
        }
        this.worldSpawn = new GlobalBlockPosition(dimension.getKey(), position.x(), position.y(), position.z());
        return true;
    }

    public void sendWorldSpawn(final UserConnection user) {
        if (this.worldSpawn == null) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.SET_DEFAULT_SPAWN_POSITION, user);
        this.writeWorldSpawn(packet);
        packet.send(BedrockProtocol.class);
    }

    public void writeWorldSpawn(final PacketWrapper packet) {
        packet.write(Types.GLOBAL_POSITION, this.worldSpawn);
        packet.write(Types.FLOAT, 0F); // yaw
        packet.write(Types.FLOAT, 0F); // pitch
    }

    public record PlayerSpawn(Dimension dimension, BlockPosition position, BlockPosition block) {
    }

}
