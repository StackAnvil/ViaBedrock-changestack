/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.mcstructs.text.components.TranslationComponent;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.FullContainerName;

public final class HorseContainer extends Container {

    private final int javaEntityId;

    public HorseContainer(final UserConnection user, final byte containerId, final int javaEntityId) {
        super(user, containerId, ContainerType.HORSE,
                new TranslationComponent("container.horse"), null, 2);
        this.javaEntityId = javaEntityId;
    }

    public void writeJavaOpen(final PacketWrapper wrapper) {
        wrapper.setPacketType(ClientboundPackets26_3.MOUNT_SCREEN_OPEN);
        wrapper.write(Types.VAR_INT, Byte.toUnsignedInt(this.containerId));
        wrapper.write(Types.VAR_INT, 0); // Plain horses have no storage columns
        wrapper.write(Types.INT, this.javaEntityId);
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        if (slot < 0 || slot >= this.size()) {
            throw new IllegalArgumentException("Invalid horse equipment slot: " + slot);
        }
        return new FullContainerName(ContainerEnumName.HorseEquipContainer, null);
    }

}
