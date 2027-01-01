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
package net.raphimc.viabedrock;

import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;

import java.lang.reflect.Field;

public final class ItemFixtures {

    private ItemFixtures() {
    }

    public static void installRegistry(final ItemRewriter items, final ItemRegistry registry) throws ReflectiveOperationException {
        final Field field = ItemRewriter.class.getDeclaredField("registry");
        field.setAccessible(true);
        field.set(items, registry);
    }

    public static void installRegistryWithIds(final ItemRewriter items, final ItemRegistry registry) throws ReflectiveOperationException {
        installRegistry(items, registry);
        final Field field = ItemRewriter.class.getDeclaredField("items");
        field.setAccessible(true);
        field.set(items, registry.ids());
    }

}
