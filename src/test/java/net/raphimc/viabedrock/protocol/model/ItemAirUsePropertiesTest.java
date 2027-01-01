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
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ItemAirUsePropertiesTest {

    @Test
    void dataDrivenReplacementDoesNotInheritTheLegacyPearlPredicate() {
        final var legacy = new ItemEntry("minecraft:ender_pearl", 1, false, ItemVersion.Legacy, null);
        final var component = new ItemEntry("minecraft:ender_pearl", 1, true, ItemVersion.DataDriven, null);
        assertTrue(ItemAirUseProperties.fromRegistration(legacy).retainsAirUse());
        assertFalse(ItemAirUseProperties.fromRegistration(component).retainsAirUse());
    }

    @Test
    void installedAirComponentsSurviveOmittedUpdatesAndIgnoreProjectileRenderingAlone() {
        final CompoundTag projectile = new CompoundTag();
        projectile.put("minecraft:projectile", new CompoundTag());
        assertFalse(ItemAirUseProperties.NONE.withComponentData(projectile, true).retainsAirUse());
        final CompoundTag components = new CompoundTag();
        components.put("minecraft:throwable", new CompoundTag());
        final var throwable = ItemAirUseProperties.NONE.withComponentData(components, true);
        assertTrue(throwable.withComponentData(new CompoundTag(), true).retainsAirUse());
        assertFalse(ItemAirUseProperties.NONE.withComponentData(components, false).retainsAirUse());
        final CompoundTag trigger = new CompoundTag();
        trigger.put("minecraft:legacy_trigger_on_use", new CompoundTag());
        assertTrue(ItemAirUseProperties.NONE.withComponentData(trigger, true).retainsAirUse());
    }

    @Test
    void aTimedCycleRespectsCompiledTicksAndLeavesSpecializedActionsInControl() {
        final CompoundTag modifiers = new CompoundTag();
        modifiers.putFloat("use_duration", 1.5F);
        modifiers.putString("start_using", "if_first");
        final CompoundTag components = new CompoundTag();
        components.put("minecraft:use_modifiers", modifiers);
        final var use = ItemAirUseProperties.NONE.withComponentData(components, true);
        assertEquals(30, use.timedUseTicks());
        assertEquals(use, use.withComponentData(new CompoundTag(), true));
        assertFalse(ItemAirUseProperties.NONE.withComponentData(components, false).retainsAirUse());
        final CompoundTag properties = new CompoundTag();
        properties.putInt("use_duration", 0);
        components.put("item_properties", properties);
        assertEquals(0, use.withComponentData(components, true).timedUseTicks());
        for (final String action : new String[]{"minecraft:shooter", "minecraft:food", "minecraft:kinetic_weapon", "minecraft:throwable"}) {
            final CompoundTag specialized = components.copy();
            specialized.put(action, new CompoundTag());
            assertNull(use.withComponentData(specialized, true).timedUseTicks());
        }
        modifiers.putString("start_using", "on_attack");
        assertFalse(use.withComponentData(components, true).retainsAirUse());
    }

    @Test
    void shooterReleaseSurvivesOmittedUpdatesWithoutRetainingAirRepeats() {
        final CompoundTag shooter = new CompoundTag();
        shooter.put("minecraft:shooter", new CompoundTag());
        final var properties = ItemAirUseProperties.NONE.withComponentData(shooter, true);
        assertTrue(properties.releaseOnStop());
        assertTrue(properties.withComponentData(new CompoundTag(), true).releaseOnStop());
        assertFalse(properties.retainsAirUse());
        assertFalse(ItemAirUseProperties.NONE.withComponentData(shooter, false).releaseOnStop());
        final CompoundTag projectile = new CompoundTag();
        projectile.put("minecraft:projectile", new CompoundTag());
        assertFalse(ItemAirUseProperties.NONE.withComponentData(projectile, true).releaseOnStop());
        assertFalse(ItemAirUseProperties.legacyConstructor("minecraft:ender_pearl").releaseOnStop());
    }

}
