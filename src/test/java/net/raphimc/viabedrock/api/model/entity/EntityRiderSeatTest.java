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

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityRiderSeatTest {

    @Test
    void retainsOptionalNativeVectorAndRejectsInvalidCoordinates() {
        final Entity entity = new Entity(null, 1, 1, "minecraft:pig", 1, UUID.randomUUID(), EntityTypes26_4.PIG);
        assertTrue(entity.riderSeatPosition().isEmpty());
        for (Position3f position : new Position3f[]{Position3f.ZERO, new Position3f(2F, -3F, 4F)}) {
            entity.entityData().put(ActorDataIds.RESERVED_056,
                    new EntityData(56, EntityDataTypesBedrock.POSITION_3F, position));
            assertEquals(position, entity.riderSeatPosition().orElseThrow());
        }
        entity.entityData().put(ActorDataIds.RESERVED_056,
                new EntityData(56, EntityDataTypesBedrock.POSITION_3F, new Position3f(Float.NaN, 0F, 0F)));
        assertTrue(entity.riderSeatPosition().isEmpty());
    }

}
