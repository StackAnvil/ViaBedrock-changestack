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
package net.raphimc.viabedrock.protocol.rewriter;

import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData.JavaItemMapping;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BlockItemMappingTest {

    private static final JavaItemMapping COPPER_TORCH = new JavaItemMapping(10, "minecraft:copper_torch", null, null);
    private static final JavaItemMapping OAK_SLAB = new JavaItemMapping(20, "minecraft:oak_slab", null, null);
    private static final JavaItemMapping SPRUCE_SLAB = new JavaItemMapping(21, "minecraft:spruce_slab", null, null);

    @Test
    void blockItemMissingFromThePaletteUsesTheJavaItemAllVariantsShare() {
        final Map<BlockState, JavaItemMapping> torch = Map.of(
                BlockState.fromString("minecraft:copper_torch[torch_facing_direction=top]"), COPPER_TORCH,
                BlockState.fromString("minecraft:copper_torch[torch_facing_direction=north]"), COPPER_TORCH);

        assertEquals(COPPER_TORCH, ItemRewriter.blockItemMapping(torch, null));
    }

    @Test
    void blockItemMissingFromThePaletteStaysUnmappedWhenVariantsDisagree() {
        final Map<BlockState, JavaItemMapping> slab = Map.of(
                BlockState.fromString("minecraft:wooden_slab[wood_type=oak]"), OAK_SLAB,
                BlockState.fromString("minecraft:wooden_slab[wood_type=spruce]"), SPRUCE_SLAB);

        assertNull(ItemRewriter.blockItemMapping(slab, null));
        assertEquals(SPRUCE_SLAB, ItemRewriter.blockItemMapping(slab, BlockState.fromString("minecraft:wooden_slab[wood_type=spruce]")));
    }

}
