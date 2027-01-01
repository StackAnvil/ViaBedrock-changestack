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
package net.raphimc.viabedrock.protocol.model.recipe;

import java.util.function.IntFunction;

/** Concrete descriptor identity used by native recipe grouping and availability caches. */
public record ItemRecipeKey(int identifier, short metadata) {

    public ItemRecipeKey {
        if (identifier < 0 || identifier > 0xFFFF || metadata < 0) {
            throw new IllegalArgumentException("Expected an unsigned item ID and nonnegative descriptor metadata");
        }
    }

    /** Compare query-first, using exact canonical Block ownership for associated block items. */
    public boolean matches(final ItemRecipeKey candidate, final IntFunction<?> blockStates) {
        if (candidate == null || this.identifier != candidate.identifier) {
            return false;
        }
        if (this.metadata == Short.MAX_VALUE || candidate.metadata == Short.MAX_VALUE) {
            return true;
        }
        final Object queryBlock = blockStates.apply(this.metadata);
        return queryBlock != null ? queryBlock == blockStates.apply(candidate.metadata) : this.metadata == candidate.metadata;
    }

    public int descriptorHash() {
        return this.identifier << 16 | this.metadata;
    }

}
