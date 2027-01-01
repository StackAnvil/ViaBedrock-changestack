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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemUseModifiersTest {

    @Test
    void distinguishesAnAbsentComponentFromAnAbsentMovementModifier() {
        final CompoundTag components = new CompoundTag();
        assertEquals(ItemUseModifiers.DEFAULT, ItemUseModifiers.fromNetworkComponents(components));
        final CompoundTag modifiers = new CompoundTag();
        components.put("minecraft:use_modifiers", modifiers);
        assertEquals(ItemUseModifiers.NONE, ItemUseModifiers.fromNetworkComponents(components));
        modifiers.putFloat("movement_modifier", 0.5F);
        modifiers.putByte("emit_vibrations", (byte) 0);
        final var parsed = ItemUseModifiers.fromNetworkComponents(components);
        assertEquals(0.25F, parsed.movementScale());
        assertFalse(parsed.javaComponent().canSprint());
        assertFalse(parsed.javaComponent().interactVibrations());
        assertEquals(parsed.movementScale(), parsed.javaComponent().speedMultiplier());
    }

    @Test
    void appliesTheNativeSquaredModifierAfterPostureScaling() {
        final var slowed = ItemUseModifiers.apply(new Position2f(-0.21213204F, 0.21213204F),
                ItemUseModifiers.DEFAULT.movementScale());
        assertEquals(-0.025986174F, slowed.x());
        assertEquals(0.025986174F, slowed.y());
        assertEquals(0.122499995F, ItemUseModifiers.DEFAULT.movementScale());
        assertEquals(0F, new ItemUseModifiers(0F, true).movementScale());
        assertEquals(0.25F, new ItemUseModifiers(-0.5F, true).movementScale());
    }

    @Test
    void omitsSlowdownAtTheNativeEpsilonBoundary() {
        for (float modifier : new float[]{Math.nextDown(1F), 1F, Math.nextUp(1F)}) {
            final var value = new ItemUseModifiers(modifier, true);
            assertTrue(value.allowsSprinting());
            assertEquals(1F, value.movementScale());
        }
        assertFalse(new ItemUseModifiers(Math.nextDown(Math.nextDown(Math.nextDown(1F))), true).allowsSprinting());
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> new ItemUseModifiers(invalid, true));
        }
    }

}
