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

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.ServerBiomeRegistry;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ServerBiomeRegistryTest {

    @Test
    void mapsSparseWorldIdsAfterStockBiomesAndKeepsOtherConnectionsUnchanged() throws Exception {
        final CompoundTag defaults = new CompoundTag();
        final CompoundTag plains = new CompoundTag();
        plains.putDouble("temperature", 0.8);
        plains.putDouble("ashDensity", 0.125);
        defaults.put("minecraft:plains", plains);
        final var previous = new HashMap<Field, Object>();
        final ByteBuf bytes = Unpooled.buffer();
        try {
            for (var entry : Map.of("bedrockBiomeDefinitions", defaults, "bedrockBiomes", HashBiMap.create(Map.of("plains", 1)),
                    "javaBiomes", HashBiMap.create(Map.of("the_void", 0, "plains", 1)), "bedrockEntities", HashBiMap.create()).entrySet()) {
                final var field = BedrockProtocol.MAPPINGS.getClass().getDeclaredField(entry.getKey());
                field.setAccessible(true);
                previous.put(field, field.get(BedrockProtocol.MAPPINGS));
                field.set(BedrockProtocol.MAPPINGS, entry.getValue());
            }
            final var user = mock(UserConnection.class);
            final var session = new GameSessionStorage(user);
            when(user.get(GameSessionStorage.class)).thenReturn(session);
            bytes.writeByte(3);
            entry(bytes, 2, 30005);
            entry(bytes, 0, 65535);
            entry(bytes, 1, 65534);
            strings(bytes);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.BIOME_DEFINITION_LIST, bytes, user);
            JoinPackets.readBiomes(packet);
            assertTrue(packet.isCancelled());
            assertEquals(1, session.javaBiomeId(1));
            assertEquals(2, session.javaBiomeId(65534));
            assertEquals(3, session.javaBiomeId(30005));
            assertNull(session.javaBiomeId(30000));
            final CompoundTag updated = session.getBedrockBiomeDefinitions().getCompoundTag("minecraft:plains");
            assertEquals(0.25, updated.getDoubleTag("temperature").asDouble());
            assertEquals(0.125, updated.getDoubleTag("ashDensity").asDouble());
            assertEquals("cold", updated.getListTag("tags").get(0).getValue());
            final var other = new GameSessionStorage(mock(UserConnection.class));
            assertNull(other.javaBiomeId(65534));
            assertEquals(0.8, other.getBedrockBiomeDefinitions().getCompoundTag("minecraft:plains").getDoubleTag("temperature").asDouble());
        } finally {
            bytes.release();
            for (var entry : previous.entrySet()) {
                entry.getKey().set(BedrockProtocol.MAPPINGS, entry.getValue());
            }
        }
    }

    @Test
    void assignsImplicitIdsByStringIndexAndRejectsConflictingAssignments() {
        final ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeByte(2);
            entry(bytes, 2, 65535);
            entry(bytes, 1, 65535);
            strings(bytes);
            assertEquals(Map.of(30000, "test:snow", 30001, "test:ice"), ServerBiomeRegistry.read(bytes, new CompoundTag()).customBiomes());
            for (int id : List.of(65535, 29999, 30000)) {
                bytes.clear().writeByte(2);
                entry(bytes, 1, 30000);
                entry(bytes, 2, id);
                strings(bytes);
                assertThrows(ServerBiomeRegistry.InvalidId.class, () -> ServerBiomeRegistry.read(bytes, new CompoundTag()));
            }
        } finally {
            bytes.release();
        }
    }

    @Test
    void rejectsTruncatedTablesAndOutOfRangeReferences() {
        final ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeByte(1);
            entry(bytes, 1, 65535);
            strings(bytes);
            bytes.writerIndex(bytes.writerIndex() - 1);
            assertThrows(IllegalArgumentException.class, () -> ServerBiomeRegistry.read(bytes, new CompoundTag()));
            bytes.clear().writeByte(1);
            entry(bytes, 4, 65535);
            strings(bytes);
            assertThrows(IndexOutOfBoundsException.class, () -> ServerBiomeRegistry.read(bytes, new CompoundTag()));
        } finally {
            bytes.release();
        }
    }

    @Test
    void keepsCustomBiomesAndTagsAcrossGenerationRules() {
        final ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeByte(2);
            entry(bytes, 1, 30011, true);
            bytes.writeBoolean(true).writeZero(4 * Float.BYTES); // climate
            bytes.writeBoolean(true).writeByte(1); // one feature
            bytes.writeByte(1); // one scatter coordinate
            BedrockTypes.VAR_INT.writePrimitive(bytes, -100);
            bytes.writeShortLE(0).writeByte(0).writeShortLE(1).writeIntLE(0).writeIntLE(1).writeByte(0);
            bytes.writeByte(0).writeByte(0).writeShortLE(1).writeIntLE(1).writeIntLE(2);
            bytes.writeByte(0).writeShortLE(0).writeShortLE(1).writeShortLE(2).writeShortLE(3).writeBoolean(false);
            bytes.writeZero(5); // no mountain, surface adjustment or generation rules
            bytes.writeBoolean(true).writeByte(1); // one replacement with two targets
            bytes.writeShortLE(1).writeShortLE(2).writeByte(2).writeShortLE(1).writeShortLE(2);
            bytes.writeFloatLE(1).writeFloatLE(0.5F).writeIntLE(0);
            bytes.writeBoolean(false); // no village
            bytes.writeBoolean(false); // no surface builder
            bytes.writeBoolean(true).writeBoolean(true).writeZero(6 * Integer.BYTES).writeZero(7); // subsurface material
            entry(bytes, 2, 30012);
            strings(bytes);

            final ServerBiomeRegistry registry = ServerBiomeRegistry.read(bytes, new CompoundTag());
            assertEquals(Map.of(30011, "test:snow", 30012, "test:ice"), registry.customBiomes());
            assertEquals(0x87, registry.definitions().getCompoundTag("test:snow").getCompoundTag("mapWaterColor").getInt("green", -1));
            assertEquals("cold", registry.definitions().getCompoundTag("test:ice").getListTag("tags").get(0).getValue());
        } finally {
            bytes.release();
        }
    }

    @Test
    void rejectsImpossibleFeatureCountsBeforeReadingTheStringTable() {
        final ByteBuf bytes = Unpooled.buffer();
        try {
            bytes.writeByte(1);
            entry(bytes, 1, 30011, true);
            bytes.writeBoolean(false).writeBoolean(true);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(bytes, 65535);
            strings(bytes);
            assertThrows(IllegalArgumentException.class, () -> ServerBiomeRegistry.read(bytes, new CompoundTag()));
        } finally {
            bytes.release();
        }
    }

    private static void entry(final ByteBuf bytes, final int name, final int id) {
        entry(bytes, name, id, false);
    }

    private static void entry(final ByteBuf bytes, final int name, final int id, final boolean generation) {
        bytes.writeShortLE(name).writeShortLE(id).writeFloatLE(0.25F).writeFloatLE(0.75F).writeFloatLE(0F)
                .writeFloatLE(-1F).writeFloatLE(0.1F).writeIntLE(0xA51787D4).writeBoolean(true);
        bytes.writeBoolean(true).writeByte(1).writeShortLE(3).writeBoolean(generation);
    }

    private static void strings(final ByteBuf bytes) {
        bytes.writeByte(4);
        for (String value : List.of("minecraft:plains", "test:snow", "test:ice", "cold")) {
            BedrockTypes.STRING.write(bytes, value);
        }
    }

}
