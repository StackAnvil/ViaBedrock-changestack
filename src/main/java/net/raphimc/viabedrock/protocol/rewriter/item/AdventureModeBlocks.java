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

import com.viaversion.viaversion.api.minecraft.HolderSet;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.data.predicate.DataComponentMatchers;
import com.viaversion.viaversion.api.minecraft.data.predicate.DataComponentPredicate;
import com.viaversion.viaversion.api.minecraft.item.data.AdventureModePredicate;
import com.viaversion.viaversion.api.minecraft.item.data.BlockPredicate;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.libs.fastutil.ints.IntLinkedOpenHashSet;
import com.viaversion.viaversion.libs.fastutil.ints.IntCollection;
import com.viaversion.viaversion.libs.fastutil.ints.IntOpenHashSet;
import com.viaversion.viaversion.libs.fastutil.ints.IntSet;
import net.raphimc.viabedrock.protocol.model.BedrockItem;

import java.util.Arrays;
import java.util.Set;
import java.util.function.Function;

/**
 * Converts the CanPlaceOn and CanDestroy lists of a Bedrock item into Java adventure mode predicates.
 * The native lists name Block types, so a predicate matches every Java state of the blocks they map to.
 */
public final class AdventureModeBlocks {

    private AdventureModeBlocks() {
    }

    /**
     * Whether a Bedrock list names the block. The native destroy permission check receives the held item, so a
     * CanDestroy entry admits mining when the player lacks the Mine ability, as in Bedrock adventure mode.
     */
    public static boolean allows(final String[] names, final String blockIdentifier, final Function<String[], Set<String>> resolve) {
        return names.length != 0 && blockIdentifier != null && resolve.apply(names).contains(blockIdentifier);
    }

    public static void addPredicates(final BedrockItem item, final StructuredDataContainer data, final Function<String[], Set<String>> resolve,
                                     final Function<String, IntCollection> javaBlocksOf, final boolean showTags) {
        final var keys = VersionedTypes.V26_4.structuredDataKeys();
        final AdventureModePredicate canPlaceOn = predicate(item.canPlace(), resolve, javaBlocksOf);
        if (canPlaceOn != null) {
            data.set(keys.canPlaceOn, canPlaceOn);
        }
        final AdventureModePredicate canBreak = predicate(item.canBreak(), resolve, javaBlocksOf);
        if (canBreak != null) {
            data.set(keys.canBreak, canBreak);
        }
        if (!showTags && (canPlaceOn != null || canBreak != null)) {
            // Hide the descriptions without changing what the item can place or break.
            final TooltipDisplay display = data.get(StructuredDataKey.TOOLTIP_DISPLAY26_4);
            final var hidden = display == null ? new IntLinkedOpenHashSet() : new IntLinkedOpenHashSet(display.hiddenComponents());
            if (canPlaceOn != null) {
                hidden.add(data.getData(keys.canPlaceOn).id());
            }
            if (canBreak != null) {
                hidden.add(data.getData(keys.canBreak).id());
            }
            data.set(StructuredDataKey.TOOLTIP_DISPLAY26_4, new TooltipDisplay(
                    display == null || display.splitLines(), display != null && display.hideTooltip(), hidden));
        }
    }

    /**
     * Returns null when no listed name resolves to a Java block. The native hover text omits the section for
     * an empty list, and Java adventure mode restricts an item without the component in the same way.
     *
     * @param names         the item's CanPlaceOn or CanDestroy names
     * @param resolve       native Block lookup, including legacy groups and name normalization
     * @param javaBlocksOf  Java Block registry IDs of every state of one registered Bedrock block
     */
    static AdventureModePredicate predicate(final String[] names, final Function<String[], Set<String>> resolve,
                                                   final Function<String, IntCollection> javaBlocksOf) {
        if (names.length == 0) {
            return null;
        }
        final IntSet javaBlocks = new IntOpenHashSet();
        for (final String block : resolve.apply(names)) {
            final IntCollection ids = javaBlocksOf.apply(block);
            if (ids != null) {
                javaBlocks.addAll(ids);
            }
        }
        if (javaBlocks.isEmpty()) {
            return null;
        }
        // Sorted IDs keep converted items equal when the same lists arrive in another order.
        final int[] ids = javaBlocks.toIntArray();
        Arrays.sort(ids);
        return new AdventureModePredicate(new BlockPredicate[]{new BlockPredicate(HolderSet.of(ids), null, null,
                new DataComponentMatchers(new StructuredData[0], new DataComponentPredicate[0]))});
    }

}
