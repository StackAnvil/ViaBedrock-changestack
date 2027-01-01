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
package com.viaversion.viafabricplus.bedrock.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.dispatch.VariantSelector;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BedrockCarrierSelectorsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void mobMazeFitsWithoutBorrowingVanillaOrWaterloggedStates() {
        // The reported session filled 18,604 carriers and left 10,341 unmapped states.
        final long slots = BedrockCarrierBlocks.carrierIds().stream().distinct().count()
                * BedrockCarrierBlock.SLOT.getPossibleValues().size();
        assertTrue(slots >= 18_604 + 10_341, "Insufficient dry carrier slots: " + slots);
    }

    @Test
    void indexedSelectorsMatchJavasStatesInJavasOrder() {
        final StateDefinition<Block, BlockState> definition = Blocks.REDSTONE_WIRE.getStateDefinition();
        final BedrockCarrierSelectors selectors = new BedrockCarrierSelectors(definition);
        for (final String selector : List.of("", "power=7", "north=side,power=3", "power=3,north=side",
                "east=up,north=none,power=15,south=side,west=none", "north=up,,power=2")) {
            final List<BlockState> expected = definition.getPossibleStates().stream()
                    .filter(VariantSelector.predicate(definition, selector)).toList();
            final List<BlockState> actual = new ArrayList<>();
            selectors.forEachMatch(selector, actual::add);
            assertEquals(expected, actual, selector);
        }
    }

    @Test
    void invalidSelectorsFailBeforeMatchingAnyStateWithJavasMessage() {
        final StateDefinition<Block, BlockState> definition = Blocks.REDSTONE_WIRE.getStateDefinition();
        final BedrockCarrierSelectors selectors = new BedrockCarrierSelectors(definition);
        for (final String selector : List.of("power=16", "slot=1", "power", "north=side,power=99")) {
            final List<BlockState> visited = new ArrayList<>();
            final RuntimeException expected = assertThrows(RuntimeException.class, () -> VariantSelector.predicate(definition, selector));
            final RuntimeException actual = assertThrows(RuntimeException.class, () -> selectors.forEachMatch(selector, visited::add));
            assertEquals(expected.getMessage(), actual.getMessage(), selector);
            assertEquals(List.of(), visited, selector);
        }
    }

}
