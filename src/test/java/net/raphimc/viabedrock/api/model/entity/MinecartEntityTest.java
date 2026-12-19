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
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class MinecartEntityTest {

    @Test
    void minecartsStandOnTheFloorBelowTheirBedrockPosition() {
        final EntityTracker tracker = new EntityTracker(mock(UserConnection.class));
        // BDS 1.26.66.1 sends a minecart and a chest minecart summoned at feet y 101 at y 101.35.
        final Entity minecart = tracker.addEntity(1, 1, "minecraft:minecart", EntityTypes26_4.MINECART);
        minecart.setPosition(new Position3f(23.5F, 101.35F, 22.5F));
        assertEquals(101F, minecart.javaPosition().y(), 1E-4F);
        final Entity chest = tracker.addEntity(2, 2, "minecraft:chest_minecart", EntityTypes26_4.CHEST_MINECART);
        chest.setPosition(new Position3f(24.5F, 101.35F, 22.5F));
        assertEquals(101F, chest.javaPosition().y(), 1E-4F);

        chest.setJavaPosition(new Position3f(24.5F, 90F, 22.5F));
        assertEquals(new Position3f(24.5F, 90.35F, 22.5F), chest.position());
    }

}
