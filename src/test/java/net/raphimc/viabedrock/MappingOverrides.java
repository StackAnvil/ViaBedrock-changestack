/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
