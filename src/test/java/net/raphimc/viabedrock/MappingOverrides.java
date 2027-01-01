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

import net.raphimc.viabedrock.protocol.BedrockProtocol;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

public final class MappingOverrides implements AutoCloseable {

    private final Map<Field, Object> originals = new HashMap<>();

    public void set(final String name, final Object value) throws ReflectiveOperationException {
        final Field field = BedrockProtocol.MAPPINGS.getClass().getDeclaredField(name);
        field.setAccessible(true);
        // An uninitialized mapping can be null, even after a second override.
        if (!this.originals.containsKey(field)) {
            this.originals.put(field, field.get(BedrockProtocol.MAPPINGS));
        }
        field.set(BedrockProtocol.MAPPINGS, value);
    }

    public void setAll(final Map<String, ?> values) throws ReflectiveOperationException {
        for (final var entry : values.entrySet()) {
            this.set(entry.getKey(), entry.getValue());
        }
    }

    @Override
    public void close() throws IllegalAccessException {
        for (final var entry : this.originals.entrySet()) {
            entry.getKey().set(BedrockProtocol.MAPPINGS, entry.getValue());
        }
        this.originals.clear();
    }

}
