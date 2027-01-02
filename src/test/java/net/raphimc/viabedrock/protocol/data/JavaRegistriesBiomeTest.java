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
package net.raphimc.viabedrock.protocol.data;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

final class JavaRegistriesBiomeTest {

    @Test
    void replacingForestTagsKeepsTheStockTintUnlessAnotherModifierIsSelected() {
        final CompoundTag forest = new CompoundTag();
        final ListTag<StringTag> tags = new ListTag<>(StringTag.class);
        tags.add(new StringTag("roofed"));
        forest.put("tags", tags);
        final Map<String, Object> modifiers = Map.of("roofed", "dark_forest", "swamp", "swamp");
        final CompoundTag effects = new CompoundTag();
        JavaRegistries.applyGrassModifier(effects, forest, List.of("forest", "overworld"), modifiers);
        assertEquals("dark_forest", effects.getString("grass_color_modifier"));

        final CompoundTag replacement = new CompoundTag();
        JavaRegistries.applyGrassModifier(replacement, forest, List.of("swamp"), modifiers);
        assertEquals("swamp", replacement.getString("grass_color_modifier"));

        final CompoundTag custom = new CompoundTag();
        JavaRegistries.applyGrassModifier(custom, null, List.of("forest", "overworld"), modifiers);
        assertFalse(custom.contains("grass_color_modifier"));
    }

}
