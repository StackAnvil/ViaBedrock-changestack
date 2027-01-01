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

import net.raphimc.viabedrock.api.model.entity.Entity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ActorSoundVariantTest {

    @Test
    void aWolfsVoiceChangesItsBarkAndGrowlButLeavesFootstepsAlone() {
        final Entity wolf = mock(Entity.class);
        when(wolf.type()).thenReturn("minecraft:wolf");
        when(wolf.entityProperties()).thenReturn(Map.of("minecraft:sound_variant", "cute"));
        assertEquals("mob.wolf.cute.bark", WorldEffectPackets.actorVariantSound(wolf, "minecraft:wolf", "ambient").name());
        assertEquals("mob.wolf.cute.growl", WorldEffectPackets.actorVariantSound(wolf, "minecraft:wolf", "growl").name());
        assertNull(WorldEffectPackets.actorVariantSound(wolf, "minecraft:wolf", "step"));
    }

    @Test
    void damageUsesTheCurrentVariantOnlyForTheMatchingActor() {
        final Entity pig = mock(Entity.class);
        when(pig.type()).thenReturn("minecraft:pig");
        when(pig.entityProperties()).thenReturn(Map.of("minecraft:sound_variant", "big"));
        assertEquals("mob.big_pig.hurt", WorldEffectPackets.actorVariantSound(pig, "minecraft:pig", "hurt").name());
        assertNull(WorldEffectPackets.actorVariantSound(pig, "minecraft:wolf", "hurt"));

        when(pig.entityProperties()).thenReturn(Map.of("minecraft:sound_variant", "default"));
        final var death = WorldEffectPackets.actorVariantSound(pig, "minecraft:pig", "death");
        assertEquals("mob.pig.death", death.name());
        assertEquals(0.5F, death.volume().max());
        assertEquals(0.9F, death.pitch().min());

        when(pig.entityProperties()).thenReturn(Map.of("minecraft:sound_variant", "unregistered"));
        assertNull(WorldEffectPackets.actorVariantSound(pig, "minecraft:pig", "hurt"));
        assertNull(WorldEffectPackets.actorVariantSound(null, "minecraft:pig", "hurt"));
    }

}
