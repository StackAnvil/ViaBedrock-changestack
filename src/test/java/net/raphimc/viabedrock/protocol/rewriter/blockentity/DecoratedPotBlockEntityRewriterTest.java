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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class DecoratedPotBlockEntityRewriterTest {

    @Test
    void convertsFourBedrockSherdsToJava26SideTemplates() {
        final ListTag<StringTag> bedrockSherds = new ListTag<>(StringTag.class);
        bedrockSherds.add(new StringTag("minecraft:angler_pottery_sherd"));
        bedrockSherds.add(new StringTag("minecraft:brick"));
        bedrockSherds.add(new StringTag("minecraft:archer_pottery_sherd"));
        bedrockSherds.add(new StringTag(""));

        final CompoundTag result = DecoratedPotBlockEntityRewriter.rewriteSherds(bedrockSherds, identifier -> identifier);

        assertEquals("minecraft:angler_pottery_sherd", result.getCompoundTag("back").getString("id"));
        assertFalse(result.contains("left"));
        assertEquals("minecraft:archer_pottery_sherd", result.getCompoundTag("right").getString("id"));
        assertFalse(result.contains("front"));
    }

    @Test
    void keepsTheKnownSidesOfAnIncompletePot() {
        final ListTag<StringTag> bedrockSherds = new ListTag<>(StringTag.class);
        bedrockSherds.add(new StringTag("minecraft:angler_pottery_sherd"));

        final CompoundTag result = DecoratedPotBlockEntityRewriter.rewriteSherds(bedrockSherds, identifier -> identifier);

        assertEquals("minecraft:angler_pottery_sherd", result.getCompoundTag("back").getString("id"));
        assertEquals(1, result.size());
    }

}
