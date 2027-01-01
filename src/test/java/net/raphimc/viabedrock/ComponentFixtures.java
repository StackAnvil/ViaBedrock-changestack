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

import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

public final class ComponentFixtures {

    private ComponentFixtures() {
    }

    public static StructuredDataContainer components() throws ReflectiveOperationException {
        // Load the shared keys before the versioned types when a component test runs alone.
        Class.forName(StructuredDataKey.class.getName());
        final var data = new StructuredDataContainer();
        final Field lookup = StructuredDataContainer.class.getDeclaredField("lookup");
        lookup.setAccessible(true);
        lookup.set(data, Proxy.newProxyInstance(FullMappings.class.getClassLoader(),
                new Class<?>[]{FullMappings.class}, (proxy, method, args) -> 0));
        return data;
    }

}
