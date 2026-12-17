/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock;

import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

public final class ComponentFixtures {

    private ComponentFixtures() {
    }

    public static StructuredDataContainer components() throws ReflectiveOperationException {
        final var data = new StructuredDataContainer();
        final Field lookup = StructuredDataContainer.class.getDeclaredField("lookup");
        lookup.setAccessible(true);
        lookup.set(data, Proxy.newProxyInstance(FullMappings.class.getClassLoader(),
                new Class<?>[]{FullMappings.class}, (proxy, method, args) -> 0));
        return data;
    }

}
