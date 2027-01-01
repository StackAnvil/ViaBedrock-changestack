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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import net.raphimc.viabedrock.api.model.entity.MobEntity;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EntityTrackerMultipartTest {

    @Test
    void enderDragonPartIdsResolveToTheDragonAndStayFreeForOtherEntities() {
        final var user = mock(UserConnection.class);
        when(user.get(any())).thenAnswer(call -> mock((Class<?>) call.getArgument(0)));
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class));
        final var tracker = new EntityTracker(user);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        final var dragon = tracker.addEntity(new MobEntity(user, 10, 2, "minecraft:ender_dragon",
                tracker.getNextJavaEntityId(), UUID.randomUUID(), EntityTypes26_4.ENDER_DRAGON));
        final var pig = tracker.addEntity(new MobEntity(user, 11, 3, "minecraft:pig",
                tracker.getNextJavaEntityId(), UUID.randomUUID(), EntityTypes26_4.PIG));

        assertEquals(dragon.javaId() + 9, pig.javaId());
        for (int part = 1; part <= 8; part++) {
            assertSame(dragon, tracker.getEntityByJid(dragon.javaId() + part));
        }
        assertSame(pig, tracker.getEntityByJid(pig.javaId()));

        tracker.removeEntity(dragon);
        assertNull(tracker.getEntityByJid(dragon.javaId() + 1));
        assertSame(pig, tracker.getEntityByJid(pig.javaId()));
    }

}
