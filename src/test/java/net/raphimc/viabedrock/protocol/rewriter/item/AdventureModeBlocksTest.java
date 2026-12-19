/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.rewriter.item;

import com.viaversion.viaversion.api.minecraft.item.data.AdventureModePredicate;
import com.viaversion.viaversion.libs.fastutil.ints.IntCollection;
import com.viaversion.viaversion.libs.fastutil.ints.IntList;
import net.raphimc.viabedrock.api.chunk.blockstate.BlockRegistryNames;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void legacyGroupsAndPlainNamesAllowEveryMappedJavaBlock() {
        final AdventureModePredicate predicate = AdventureModeBlocks.predicate(new String[]{"log", "STONE"},
                NAMES::restrictionBlocks, JAVA_BLOCKS_OF);

        assertEquals(1, predicate.predicates().length);
        assertArrayEquals(new int[]{1, 2, 40, 41}, predicate.predicates()[0].holderSet().ids());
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
