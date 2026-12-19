/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.model;

/**
 * One entry of a data-driven UI data store packet. Property values are {@code null}, {@link Boolean}, {@link Long},
 * {@link Double}, {@link String}, {@link java.util.List} or {@link java.util.Map} with string keys. Path updates carry
 * only a double, boolean or string.
 */
public sealed interface DataStoreAction permits DataStoreAction.Update, DataStoreAction.Change, DataStoreAction.Removal {

    String dataStore();

    /** Sets one value inside a property. Both counts are unsigned 32-bit integers. */
    record Update(String dataStore, String property, String path, Object value, long propertyUpdateCount,
                  long pathUpdateCount) implements DataStoreAction {

        public Update {
            if (!(value instanceof Double || value instanceof Boolean || value instanceof String)) {
                throw new IllegalArgumentException("Data store path values are doubles, booleans or strings");
            }
        }

    }

    /** Replaces a whole property. */
    record Change(String dataStore, String property, long updateCount, Object value) implements DataStoreAction {
    }

    /** Removes a whole data store. */
    record Removal(String dataStore) implements DataStoreAction {
    }

}
