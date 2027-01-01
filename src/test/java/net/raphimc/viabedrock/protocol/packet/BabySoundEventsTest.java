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

import net.pistonmaster.cubeconverter.resource.SoundEvents;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BabySoundEventsTest {

    @Test
    void babyActorsSelectTheirOwnDamageSoundsBeforeThePitchIncrease() {
        final var adult = new SoundEvents.Sound("mob.wolf.hurt", 1F, 1F, 0.8F, 1.2F);
        final var events = Map.of(
                "hurt", Map.of("minecraft:wolf", adult),
                "death", Map.of("minecraft:wolf", new SoundEvents.Sound("mob.wolf.death", 1F, 1F, 1F, 1F)),
                "hurt.in.water", Map.of("minecraft:nautilus", new SoundEvents.Sound("mob.nautilus.hurt.in.water", 1F, 1F, 1F, 1F))
        );

        final var hurt = WorldEffectPackets.entitySound(events, "hurt", "minecraft:wolf", true);
        assertEquals("mob.baby_wolf.hurt", hurt.name());
        assertEquals(1.5F, hurt.pitch().min());
        final var death = WorldEffectPackets.entitySound(events, "death.baby", "minecraft:wolf", true);
        assertEquals("mob.baby_wolf.death", death.name());
        assertEquals(1F, death.pitch().max());
        final var water = WorldEffectPackets.entitySound(events, "hurt.in.water", "minecraft:nautilus", true);
        assertEquals("mob.baby_nautilus.hurt.in.water", water.name());
        assertEquals(3F, water.volume().min());
        assertEquals(adult, WorldEffectPackets.entitySound(events, "hurt", "minecraft:wolf", false));
    }

    @Test
    void explicitBabyEventsPreferTheirOwnSampleAndRaisePitchOnlyOnce() {
        final var step = new SoundEvents.Sound("mob.pig.step", 0.3F, 0.4F, 0.8F, 1.2F);
        final var events = Map.of(
                "step", Map.of("minecraft:pig", step, "minecraft:turtle", new SoundEvents.Sound("mob.turtle.step", 1F, 1F, 1F, 1F)),
                "step.baby", Map.of("minecraft:turtle", new SoundEvents.Sound("mob.turtle_baby.step", 1F, 1F, 1F, 1F))
        );

        final var pig = WorldEffectPackets.entitySound(events, "step.baby", "minecraft:pig", false);
        assertEquals("mob.pig.step", pig.name());
        assertEquals(1.3F, pig.pitch().min());
        assertEquals(1.7F, pig.pitch().max());
        assertEquals(0.3F, pig.volume().min());
        assertEquals(0.4F, pig.volume().max());
        final var turtle = WorldEffectPackets.entitySound(events, "step.baby", "minecraft:turtle", true);
        assertEquals("mob.turtle_baby.step", turtle.name());
        assertEquals(1.5F, turtle.pitch().max());
        assertNull(WorldEffectPackets.entitySound(events, "step.baby", "minecraft:unknown", true));
    }

    @Test
    void babyChickenStepsUseTheVariantVolumeAndPitch() {
        final var events = Map.of("step", Map.of("minecraft:chicken", new SoundEvents.Sound("mob.chicken.step", 0.25F, 0.25F, 1F, 1F)));
        final var sound = WorldEffectPackets.entitySound(events, "step.baby", "minecraft:chicken", false);
        assertEquals("mob.baby_chicken.step", sound.name());
        assertEquals(1F, sound.pitch().min());
        assertEquals(1F, sound.volume().min());
        assertEquals(0.25F, WorldEffectPackets.entitySound(events, "step", "minecraft:chicken", false).volume().min());
    }

}
