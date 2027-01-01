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

class NativeVehicleLerpTest {

    private static final short TELEPORTED = 0xF3;
    private static final short MOVED = 0xF1;

    @Test
    void glidesTeleportedVehicleLikeNativeWhenTurnRestartsTheApproach() {
        final Entity pig = new Entity(null, 4, 4, "minecraft:pig", 1, UUID.randomUUID(), EntityTypes26_4.PIG);
        pig.setPosition(new Position3f(60.5F, 101F, 44.5F));
        final NativeVehicleLerp lerp = new NativeVehicleLerp();
        assertEquals(60.5F, lerp.tick(pig).x());
        // A paired BDS ride: /tp moved the pig 6 blocks east with the teleport flag, and turn-only deltas followed a tick later.
        move(pig, new Position3f(66.5F, 101F, 44.5F), TELEPORTED);
        assertEquals(60.5F, lerp.tick(pig).x());
        assertEquals(62.5F, lerp.tick(pig).x());
        move(pig, pig.position(), MOVED);
        final float[] expected = {64.5F, 65.166664F, 65.833336F, 66.5F, 66.5F};
        for (final float x : expected) {
            assertEquals(x, lerp.tick(pig).x(), 1.0E-4F);
        }
    }

    private static void move(final Entity entity, final Position3f position, final short flags) {
        entity.admitSpatialUpdate(position, flags, 0);
        entity.setPosition(position);
    }

}
