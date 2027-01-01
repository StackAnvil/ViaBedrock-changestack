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
package net.raphimc.viabedrock.protocol.packet;

import net.raphimc.viabedrock.api.model.entity.Entity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ActorDamageSoundTest {

    @Test
    void damageUsesTheCurrentVariantOnlyForTheMatchingActor() {
        final Entity pig = mock(Entity.class);
        when(pig.type()).thenReturn("minecraft:pig");
        when(pig.entityProperties()).thenReturn(Map.of("minecraft:sound_variant", "big"));
        assertEquals("mob.big_pig.hurt", WorldEffectPackets.actorDamageSound(pig, "minecraft:pig", "hurt").name());
        assertNull(WorldEffectPackets.actorDamageSound(pig, "minecraft:wolf", "hurt"));

        when(pig.entityProperties()).thenReturn(Map.of("minecraft:sound_variant", "default"));
        final var death = WorldEffectPackets.actorDamageSound(pig, "minecraft:pig", "death");
        assertEquals("mob.pig.death", death.name());
        assertEquals(0.5F, death.volume().max());
        assertEquals(0.9F, death.pitch().min());

        when(pig.entityProperties()).thenReturn(Map.of("minecraft:sound_variant", "unregistered"));
        assertNull(WorldEffectPackets.actorDamageSound(pig, "minecraft:pig", "hurt"));
        assertNull(WorldEffectPackets.actorDamageSound(null, "minecraft:pig", "hurt"));
    }

}
