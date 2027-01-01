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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoatGrowthTest {

    @Test
    void growthRestoresBothHornsOnceAndAcceptsLaterHornLoss() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var user = mock(UserConnection.class);
        final var tracker = new EntityTracker(user);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        final var goat = tracker.addEntity(7, 7, "minecraft:goat", EntityTypes26_4.GOAT);
        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl grow() throws Exception {
                final var input = Unpooled.wrappedBuffer(new byte[]{7, 76, 0, 0});
                try {
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ENTITY_EVENT, input, user);
                    final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                    mapping.applyType(packet);
                    mapping.handler().handle(packet);
                    assertEquals(0, input.readableBytes());
                    return packet;
                } finally {
                    input.release();
                }
            }
        };
        EntityPackets.register(protocol);
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockEntityDataTypes", Map.of());
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.GOAT, List.of(EntityDataFields.HAS_LEFT_HORN, EntityDataFields.HAS_RIGHT_HORN)));
            assertTrue(protocol.grow().isCancelled());
            goat.updateEntityData(new EntityData[]{new EntityData(122, EntityDataTypesBedrock.INT, 0)}, new ArrayList<>());
            final var packet = protocol.grow();
            assertEquals(ClientboundPackets26_4.SET_ENTITY_DATA, packet.getPacketType());
            assertEquals(List.of(true, true), packet.get(VersionedTypes.V26_4.entityDataList, 0).stream().map(EntityData::value).toList());
            assertEquals(2, goat.nativeActorSnapshot().integerMetadata().get(ActorDataIds.GOAT_HORN_COUNT));
            assertTrue(protocol.grow().isCancelled());
            final var changes = new ArrayList<EntityData>();
            goat.updateEntityData(new EntityData[]{new EntityData(122, EntityDataTypesBedrock.INT, 1)}, changes);
            assertEquals(List.of(true, false), changes.stream().map(EntityData::value).toList());
        }
    }

}
