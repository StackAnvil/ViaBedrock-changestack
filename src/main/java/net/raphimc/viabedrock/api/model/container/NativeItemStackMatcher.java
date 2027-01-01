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
package net.raphimc.viabedrock.api.model.container;

import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.api.model.NativeItemStacking;

import java.util.Set;
import java.util.function.Function;

/** Native item queries compare network-loaded stacks in one stable connection registry. */
public final class NativeItemStackMatcher {

    public static boolean matches(final BedrockItem query, final BedrockItem candidate,
                                  final Function<Integer, ?> blocks, final Function<String[], Set<String>> restrictions) {
        return query != null && candidate != null && !query.isEmpty() && !candidate.isEmpty()
                && matchesIdentity(query, candidate, blocks, restrictions);
    }

    /** Compare defined stack values, including zero-quantity catalog icons, independently of root quantity. */
    public static boolean matchesIdentity(final BedrockItem query, final BedrockItem candidate,
                                          final Function<Integer, ?> blocks, final Function<String[], Set<String>> restrictions) {
        if (query == null || candidate == null || query.identifier() == 0 || query.identifier() == -1
                || query.identifier() != candidate.identifier()
                || query.data() != candidate.data() && query.data() != Short.MAX_VALUE && candidate.data() != Short.MAX_VALUE) {
            return false;
        }
        if (query.hasBlockState()) {
            final Object block = blocks.apply(query.blockRuntimeId());
            if (!candidate.hasBlockState() || block == null || block != blocks.apply(candidate.blockRuntimeId())) {
                return false;
            }
        }
        // The full network userdata also determines chargedItem construction in the same registry.
        // Do not use this comparison for native stacks whose child has been mutated independently.
        return NativeItemStacking.userDataEqual(query.tag(), candidate.tag())
                && query.blockingTicks() == candidate.blockingTicks()
                && restrictions.apply(query.canPlace()).equals(restrictions.apply(candidate.canPlace()))
                && restrictions.apply(query.canBreak()).equals(restrictions.apply(candidate.canBreak()));
    }

    private NativeItemStackMatcher() {
    }

}
