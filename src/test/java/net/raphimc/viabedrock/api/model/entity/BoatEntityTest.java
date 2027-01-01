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
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BoatEntityTest {

    @Test
    void boatAndChestBoatRoundTripHullPositionAndHeading() {
        for (final EntityTypes26_4 type : new EntityTypes26_4[]{EntityTypes26_4.OAK_BOAT, EntityTypes26_4.OAK_CHEST_BOAT}) {
            final BoatEntity boat = new BoatEntity(null, 1, 2, "minecraft:boat", 3, UUID.randomUUID(), type);
            boat.setPosition(new Position3f(12F, 65.375F, -8F));
            boat.setRotation(new Position3f(0F, 90F, 90F));

            assertEquals(new Position3f(12F, 65F, -8F), boat.javaPosition());
            assertEquals(Position3f.ZERO, boat.javaRotation());

            boat.setJavaPosition(new Position3f(13F, 65F, -6F));
            boat.setJavaRotation(new Position3f(0F, 170F, 170F));
            assertEquals(new Position3f(13F, 65.375F, -6F), boat.position());
            assertEquals(new Position3f(0F, -100F, -100F), boat.rotation());
            assertEquals(new Position3f(0F, 170F, 170F), boat.javaRotation());
        }
    }

    @Test
    void unrelatedEntitiesKeepTheirPositionAndHeading() {
        final Entity horse = new Entity(null, 1, 2, "minecraft:horse", 3, UUID.randomUUID(), EntityTypes26_4.HORSE);
        final Position3f position = new Position3f(12F, 65F, -8F);
        final Position3f rotation = new Position3f(12F, 170F, 170F);
        horse.setJavaPosition(position);
        horse.setJavaRotation(rotation);
        assertEquals(position, horse.position());
        assertEquals(position, horse.javaPosition());
        assertEquals(rotation, horse.rotation());
        assertEquals(rotation, horse.javaRotation());
    }

}
