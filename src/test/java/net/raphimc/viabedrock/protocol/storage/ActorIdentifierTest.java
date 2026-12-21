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
package net.raphimc.viabedrock.protocol.storage;

import com.google.common.collect.HashBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import net.raphimc.viabedrock.MappingOverrides;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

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

}
