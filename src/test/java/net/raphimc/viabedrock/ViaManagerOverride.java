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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;

import java.lang.reflect.Field;

public final class ViaManagerOverride implements AutoCloseable {

    private final Field manager;
    private final Object original;

    public ViaManagerOverride(final ViaManager replacement) throws ReflectiveOperationException {
        this.manager = Via.class.getDeclaredField("manager");
        this.manager.setAccessible(true);
        this.original = this.manager.get(null);
        this.manager.set(null, replacement);
    }

    @Override
    public void close() throws IllegalAccessException {
        this.manager.set(null, this.original);
    }

}
