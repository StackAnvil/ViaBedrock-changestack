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

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.packet.JoinPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class ActorIdentifierTest {

    @Test
    void firstRegistrationSelectsTheBaseWithoutReplacingBuiltinsOrLeakingBetweenWorlds() throws Exception {
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockEntities", HashBiMap.create(Map.of("minecraft:boat", 90, "minecraft:creeper", 33)));
            mappings.set("bedrockToJavaEntities", Map.of("minecraft:boat", EntityTypes26_4.OAK_BOAT,
                    "minecraft:creeper", EntityTypes26_4.CREEPER, "minecraft:player", EntityTypes26_4.PLAYER));
            final var session = new GameSessionStorage(mock(UserConnection.class));
            session.addEntityIdentifiers(identifiers("test:ride", "minecraft:boat"));
            session.addEntityIdentifiers(identifiers("test:ride", "minecraft:creeper"));
            session.addEntityIdentifiers(identifiers("minecraft:boat", "minecraft:creeper"));
            session.addEntityIdentifiers(identifiers("test:mob", "minecraft:creeper"));
            session.addEntityIdentifiers(identifiers("test:unmapped", "test:missing"));
            session.addEntityIdentifiers(identifiers("test:profile", "minecraft:player"));

            assertEquals(EntityTypes26_4.OAK_BOAT, session.getEntityBaseType("test:ride"));
            assertEquals(EntityTypes26_4.CREEPER, session.getEntityBaseType("test:mob"));
            assertNull(session.getEntityBaseType("minecraft:boat"));
            assertTrue(session.getAvailableEntityIdentifiers().contains("test:unmapped"));
            assertNull(session.getEntityBaseType("test:unmapped"));
            assertNull(session.getEntityBaseType("test:profile"));
            assertNull(new GameSessionStorage(mock(UserConnection.class)).getEntityBaseType("test:ride"));
        }
    }

    @Test
    void onlyCompletePlayPacketsReserveActorNames() throws Exception {
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockEntities", HashBiMap.create());
            mappings.set("bedrockToJavaEntities", Map.of("minecraft:creeper", EntityTypes26_4.CREEPER));
            final var user = mock(UserConnection.class);
            final var session = new GameSessionStorage(user);
            final var info = mock(ProtocolInfo.class);
            when(user.getProtocolInfo()).thenReturn(info);
            when(info.protocolVersion()).thenReturn(ProtocolConstants.JAVA_VERSION);
            when(info.serverProtocolVersion()).thenReturn(ProtocolConstants.JAVA_VERSION);
            when(user.get(GameSessionStorage.class)).thenReturn(session);
            final var protocol = new TestProtocol();
            final var invalid = identifiers("test:mob", "test:missing");
            when(info.getServerState()).thenReturn(State.CONFIGURATION);
            protocol.receive(user, invalid, 0);
            when(info.getServerState()).thenReturn(State.PLAY);
            protocol.receive(user, invalid, 1);
            protocol.receive(user, invalid, -1);
            protocol.receive(user, new CompoundTag(), 0);
            final var wrongList = new CompoundTag();
            wrongList.putString("idlist", "invalid");
            protocol.receive(user, wrongList, 0);
            protocol.receive(user, identifiers("test:mob", "minecraft:creeper"), 0);
            assertEquals(EntityTypes26_4.CREEPER, session.getEntityBaseType("test:mob"));
        }
    }

    private static CompoundTag identifiers(final String id, final String base) {
        final CompoundTag actor = new CompoundTag();
        actor.putString("id", id);
        actor.putString("bid", base);
        final var list = new ListTag<>(CompoundTag.class);
        list.add(actor);
        final CompoundTag identifiers = new CompoundTag();
        identifiers.put("idlist", list);
        return identifiers;
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            JoinPackets.register(this);
        }

        private void receive(final UserConnection user, final CompoundTag tag, final int adjustment) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.NETWORK_TAG.write(input, tag);
                if (adjustment > 0) {
                    input.writeByte(0);
                } else if (adjustment < 0) {
                    input.writerIndex(input.writerIndex() - 1);
                }
                final var type = ClientboundBedrockPackets.AVAILABLE_ENTITY_IDENTIFIERS;
                final var packet = new PacketWrapperImpl(type, input, user);
                this.clientboundMappings.mappedPacket(type.state(), type.getId()).handler().handle(packet);
                assertTrue(packet.isCancelled());
            } finally {
                input.release();
            }
        }
    }

}
