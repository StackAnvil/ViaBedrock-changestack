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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.*;

class HorseMountStateTest {

    @ParameterizedTest
    @EnumSource(value = EntityTypes26_4.class, names = {"PIG", "NAUTILUS", "ZOMBIE_NAUTILUS"})
    void removingSaddleSendsOneEquipmentUpdateEvenWhenFlagsRepeat(final EntityTypes26_4 type) throws Exception {
        final UserConnection user = mock(UserConnection.class);
        final Entity mount = new Entity(user, 1, 1, type.identifier(), 1, UUID.randomUUID(), type) {
            @Override
            protected boolean translateEntityData(final ActorDataIds id, final EntityData data, final List<EntityData> output) {
                return true;
            }

            @Override
            protected void onEntityDataChanged() {
            }
        };
        mount.entityData().put(ActorDataIds.RESERVED_0, new EntityData(0, EntityDataTypesBedrock.LONG, 1L << ActorFlags.SADDLED.getValue()));
        final EntityData[] removed = {new EntityData(0, EntityDataTypesBedrock.LONG, 0L)};
        try (var mappings = new MappingOverrides();
             var packets = mockStatic(PacketWrapper.class)) {
            mappings.set("bedrockEntityDataTypes", Map.of());
            final PacketWrapper equipment = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_EQUIPMENT, user)).thenReturn(equipment);
            mount.updateEntityData(removed, new ArrayList<>());
            mount.updateEntityData(removed, new ArrayList<>());
            verify(equipment).send(BedrockProtocol.class);
        }
    }

}
