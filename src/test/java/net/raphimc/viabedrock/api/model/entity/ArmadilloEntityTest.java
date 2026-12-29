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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ArmadilloEntityTest {

    @BeforeAll
    static void initializeTypes() throws ClassNotFoundException {
        // Bootstrap item component keys before the versioned codecs, matching ViaVersion.
        Class.forName(StructuredDataKey.class.getName());
    }

    @Test
    void publishesScaredStateAfterRollingAndPeeksOncePerTransition() throws Exception {
        final UserConnection user = mock(UserConnection.class);
        final PacketWrapper packet = mock(PacketWrapper.class);
        final ArmadilloEntity armadillo = new ArmadilloEntity(user, 1, 1, "minecraft:armadillo", 2, UUID.randomUUID());
        final List<EntityData> data = new ArrayList<>();
        try (var mappings = new MappingOverrides();
             var packets = mockStatic(PacketWrapper.class);
             var events = mockStatic(PacketFactory.class)) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.ARMADILLO, List.of(EntityDataFields.ARMADILLO_STATE)));
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, user)).thenReturn(packet);
            armadillo.translateState("unrolled", data);
            assertEquals(Integer.valueOf(0), data.removeFirst().getValue());
            armadillo.translateState("rolled_up", data);
            assertEquals(Integer.valueOf(1), data.removeFirst().getValue());
            for (int tick = 0; tick < 9; tick++) {
                armadillo.tick();
            }
            verifyNoInteractions(packet);
            armadillo.tick();
            verify(packet).write(eq(VersionedTypes.V26_4.entityDataList), argThat(metadata ->
                    metadata != null && metadata.size() == 1
                            && metadata.getFirst().id() == 0
                            && metadata.getFirst().dataType() == VersionedTypes.V26_4.entityDataTypes().armadilloState
                            && Integer.valueOf(2).equals(metadata.getFirst().getValue())));
            armadillo.translateState("rolled_up_peeking", data);
            armadillo.tick();
            armadillo.translateState("rolled_up_peeking", data);
            armadillo.tick();
            assertTrue(data.isEmpty());
            events.verify(() -> PacketFactory.sendJavaEntityEvent(user, armadillo, EntityEvent.ARMADILLO_PEEK), times(1));
            armadillo.translateState("rolled_up_relaxing", data);
            armadillo.translateState("rolled_up_peeking", data);
            armadillo.translateState("rolled_up_relaxing", data);
            armadillo.tick();
            events.verify(() -> PacketFactory.sendJavaEntityEvent(user, armadillo, EntityEvent.ARMADILLO_PEEK), times(2));

            armadillo.translateState("rolled_up_peeking", data);
            armadillo.translateState("rolled_up_unrolling", data);
            armadillo.tick();
            events.verify(() -> PacketFactory.sendJavaEntityEvent(user, armadillo, EntityEvent.ARMADILLO_PEEK), times(2));
            assertEquals(Integer.valueOf(3), data.removeFirst().getValue());
        }
    }

}
