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
package net.raphimc.viabedrock.protocol.rewriter.item;

import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.libs.fastutil.ints.IntCollection;
import com.viaversion.viaversion.libs.fastutil.ints.IntList;
import com.viaversion.viaversion.libs.fastutil.ints.IntSortedSets;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ComponentFixtures;
import net.raphimc.viabedrock.api.chunk.blockstate.BlockRegistryNames;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdventureModeBlocksTest {

    private static final BlockRegistryNames NAMES = new BlockRegistryNames(List.of("minecraft:oak_log", "minecraft:spruce_log", "minecraft:stone"));
    // Bedrock stone maps to two Java blocks here to show that every state of a named block is allowed.
    private static final Map<String, IntCollection> JAVA_BLOCKS = Map.of(
            "minecraft:oak_log", IntList.of(40),
            "minecraft:spruce_log", IntList.of(41),
            "minecraft:stone", IntList.of(1, 2));
    private static final Function<String, IntCollection> JAVA_BLOCKS_OF = JAVA_BLOCKS::get;

    @Test
    void javaDecodesPlacementAndBreakingRestrictionsWithEveryMappedBlock() throws ReflectiveOperationException {
        final var item = new BedrockItem(1);
        item.setCanPlace(new String[]{"STONE"});
        item.setCanBreak(new String[]{"log", "STONE"});
        final var data = ComponentFixtures.components();
        AdventureModeBlocks.addPredicates(item, data, NAMES::restrictionBlocks, JAVA_BLOCKS_OF, true);
        assertNull(data.get(StructuredDataKey.TOOLTIP_DISPLAY26_4));

        final var keys = VersionedTypes.V26_4.structuredDataKeys();
        final var buffer = Unpooled.buffer();
        try {
            data.getData(keys.canPlaceOn).write(buffer);
            data.getData(keys.canBreak).write(buffer);
            assertArrayEquals(new int[]{1, 2}, keys.canPlaceOn.type().read(buffer).predicates()[0].holderSet().ids());
            assertArrayEquals(new int[]{1, 2, 40, 41}, keys.canBreak.type().read(buffer).predicates()[0].holderSet().ids());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void hiddenAdventureListsStillConstrainBothActionsAndPreserveOtherTooltipRules() throws ReflectiveOperationException {
        final var item = new BedrockItem(1);
        item.setCanPlace(new String[]{"STONE"});
        item.setCanBreak(new String[]{"log"});
        final var data = ComponentFixtures.components();
        final var keys = VersionedTypes.V26_4.structuredDataKeys();
        data.set(StructuredDataKey.TOOLTIP_DISPLAY26_4, new TooltipDisplay(false, false, IntSortedSets.singleton(501)));
        AdventureModeBlocks.addPredicates(item, data, NAMES::restrictionBlocks, JAVA_BLOCKS_OF, false);

        final var display = data.get(StructuredDataKey.TOOLTIP_DISPLAY26_4);
        assertFalse(display.splitLines());
        assertTrue(display.hiddenComponents().contains(501));
        assertTrue(display.hiddenComponents().contains(data.getData(keys.canPlaceOn).id()));
        assertTrue(display.hiddenComponents().contains(data.getData(keys.canBreak).id()));
        assertArrayEquals(new int[]{1, 2}, data.get(keys.canPlaceOn).predicates()[0].holderSet().ids());
        assertArrayEquals(new int[]{40, 41}, data.get(keys.canBreak).predicates()[0].holderSet().ids());
    }

    @Test
    void listsWithoutRegisteredBlocksAddNoComponent() {
        assertNull(AdventureModeBlocks.predicate(new String[0], NAMES::restrictionBlocks, JAVA_BLOCKS_OF));
        assertNull(AdventureModeBlocks.predicate(new String[]{"missing", "pack:missing"}, NAMES::restrictionBlocks, JAVA_BLOCKS_OF));
    }

    @Test
    void canDestroyNamesAdmitMiningOnlyForTheBlocksTheyResolveTo() {
        assertTrue(AdventureModeBlocks.allows(new String[]{"log"}, "minecraft:spruce_log", NAMES::restrictionBlocks));
        assertFalse(AdventureModeBlocks.allows(new String[]{"log"}, "minecraft:stone", NAMES::restrictionBlocks));
        assertFalse(AdventureModeBlocks.allows(new String[0], "minecraft:stone", NAMES::restrictionBlocks));
        assertFalse(AdventureModeBlocks.allows(new String[]{"stone"}, null, NAMES::restrictionBlocks));
    }

}
