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

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlayerAirSupplyTest extends MobMetadataFixture {

    PlayerAirSupplyTest() {
        super(EntityTypes26_4.PLAYER, List.of(EntityDataFields.AIR_SUPPLY));
    }

    @Test
    void shortAndLongSuppliesUseTheWholeJavaBubbleBar() {
        final var player = this.actor("minecraft:player");
        final var initial = this.update(player, air(120), capacity(120));
        assertEquals(1, initial.size());
        assertEquals(300, this.value(initial, EntityDataFields.AIR_SUPPLY));
        assertEquals(150, this.value(this.update(player, air(60)), EntityDataFields.AIR_SUPPLY));
        assertEquals(30, this.value(this.update(player, capacity(600)), EntityDataFields.AIR_SUPPLY));
        assertEquals((short) 60, player.entityData().get(ActorDataIds.AIR_SUPPLY).getValue());
        assertEquals((short) 600, player.entityData().get(ActorDataIds.AIR_SUPPLY_MAX).getValue());
        assertEquals(1, this.value(this.update(player, air(1)), EntityDataFields.AIR_SUPPLY));
    }

    @Test
    void aCapacityAloneDoesNotInventAirOrRescaleDrowningTicks() {
        final var player = this.actor("minecraft:player");
        assertTrue(this.update(player, capacity(120)).isEmpty());
        assertEquals(-19, this.value(this.update(player, air(-19)), EntityDataFields.AIR_SUPPLY));
        assertEquals(75, this.value(this.update(player, capacity(0), air(75)), EntityDataFields.AIR_SUPPLY));
        assertEquals(75, this.value(this.update(player, capacity(300)), EntityDataFields.AIR_SUPPLY));
    }

    private static EntityData air(final int value) {
        return new EntityData(ActorDataIds.AIR_SUPPLY.getValue(), EntityDataTypesBedrock.SHORT, (short) value);
    }

    private static EntityData capacity(final int value) {
        return new EntityData(ActorDataIds.AIR_SUPPLY_MAX.getValue(), EntityDataTypesBedrock.SHORT, (short) value);
    }

}
