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
package net.raphimc.viabedrock.api.resourcepack.ui;

import net.pistonmaster.stackanvil.crafting.CookingBook;

import net.pistonmaster.stackanvil.inventory.RecipeCollection;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** The pinned native cooking book sorts signed priorities and can reorder equal priorities. */
public final class CookingRecipeOrder {

    private CookingRecipeOrder() { }

    /** Native registry keys use unsigned UTF-8 byte order, independently of packet arrival. */
    public static <T> List<T> registryOrder(final List<T> entries, final Function<T, String> identity) {
        return CookingBook.registryOrder(entries, identity);
    }

    /** Unlocks and output deduplication precede the native priority sort. */
    public static <T> List<T> bookOrder(final List<T> entries, final Function<T, String> identity,
                                       final Predicate<T> unlocked, final Function<T, String> outputName,
                                       final ToIntFunction<T> priority) {
        return CookingBook.bookOrder(entries, identity, unlocked, outputName, priority);
    }

    public static <T> List<T> sorted(final List<T> entries, final ToIntFunction<T> priority) {
        return CookingBook.sorted(entries, priority);
    }

    /** Native ungrouped collections expose a stable prefix of evaluator buckets 0, 1 and 2. */
    public static <T> List<T> visibleOrder(final List<T> entries, final ToIntFunction<T> evaluation,
                                         final boolean filtering) {
        return RecipeCollection.visibleOrder(entries, evaluation, filtering);
    }

}
