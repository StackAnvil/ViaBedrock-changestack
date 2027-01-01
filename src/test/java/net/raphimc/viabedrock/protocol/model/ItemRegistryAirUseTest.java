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

final class ItemRegistryAirUseTest {

    @Test
    void nativeConstructorReplacementChangesAirContinuationWithoutFollowingTheName() {
        final var legacy = new ItemRegistry(new ItemEntry[] {
            new ItemEntry("minecraft:ender_pearl", 30010, false, ItemVersion.Legacy, null)});
        final var replaced = new ItemRegistry(new ItemEntry[] {
            new ItemEntry("minecraft:ender_pearl", 30010, true, ItemVersion.DataDriven, null)});
        assertTrue(legacy.airUseProperties(new BedrockItem(30010)).retainsAirUse());
        assertFalse(replaced.airUseProperties(new BedrockItem(30010)).retainsAirUse());
    }

    @Test
    void builtinThrowableComponentSurvivesEmptyDeclarationsButNotClassReplacement() {
        final var builtin = new ItemRegistry(new ItemEntry[0]);
        assertTrue(builtin.airUseProperties(builtin.definition("minecraft:snowball")).retainsAirUse());
        final var replaced = new ItemRegistry(new ItemEntry[] {
            new ItemEntry("minecraft:snowball", 30012, true, ItemVersion.DataDriven, null)});
        assertFalse(replaced.airUseProperties(new BedrockItem(30012)).retainsAirUse());
    }

    @Test
    void numericLookupUsesItsOwnDefinitionWhenNativeItemsShareAnId() {
        final CompoundTag components = new CompoundTag();
        components.put("minecraft:throwable", new CompoundTag());
        final CompoundTag data = new CompoundTag();
        data.put("components", components);
        final var registry = new ItemRegistry(new ItemEntry[] {
            new ItemEntry("test:custom_first", 30011, true, ItemVersion.DataDriven, data),
            new ItemEntry("test:custom_second", 30011, true, ItemVersion.DataDriven, null)});
        assertTrue(registry.airUseProperties(registry.definition("test:custom_first")).retainsAirUse());
        assertEquals("test:custom_second", registry.identifier(30011));
        assertFalse(registry.airUseProperties(new BedrockItem(30011)).retainsAirUse());
    }

}
