/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
