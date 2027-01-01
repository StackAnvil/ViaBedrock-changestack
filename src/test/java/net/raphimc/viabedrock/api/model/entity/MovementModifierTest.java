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
package net.raphimc.viabedrock.api.model.entity;

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

final class MovementModifierTest {

    @Test
    void aWoolFilledSulfurCubeReceivesItsBounceFrictionAndDrag() throws Exception {
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityAttributes", HashBiMap.create(Map.of(
                    "minecraft:air_drag_modifier", 4, "minecraft:bounciness", 9, "minecraft:friction_modifier", 17)));
            final var user = mock(UserConnection.class);
            final var cube = new LivingEntity(user, 1, 1, "minecraft:sulfur_cube", 53, null, EntityTypes26_4.SULFUR_CUBE);
            final var packet = new PacketWrapperImpl(ClientboundPackets26_4.UPDATE_ATTRIBUTES, null, user);
            cube.updateAttributes(new EntityAttribute[]{
                new EntityAttribute("minecraft:friction_modifier", 0.3F, 0, 256),
                new EntityAttribute("minecraft:bounciness", 1, 0, 1),
                new EntityAttribute("minecraft:air_drag_modifier", 1.8F, 0, 256)
            }, packet);

            assertFalse(packet.isCancelled());
            assertEquals(53, packet.get(Types.VAR_INT, 0));
            assertEquals(3, packet.get(Types.VAR_INT, 1));
            final Map<Integer, Double> values = new HashMap<>();
            for (int i = 0; i < 3; i++) {
                values.put(packet.get(Types.VAR_INT, 2 + i * 2), packet.get(Types.DOUBLE, i));
                assertEquals(0, packet.get(Types.VAR_INT, 3 + i * 2));
            }
            assertEquals(Map.of(4, (double) 1.8F, 9, 1D, 17, (double) 0.3F), values);
        }
    }

}
