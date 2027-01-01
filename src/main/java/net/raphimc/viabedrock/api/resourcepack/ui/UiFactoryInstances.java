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

import net.pistonmaster.stackanvil.jsonui.UiFactory;

import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.List;

/** Live children of one native UI factory. Creation identity survives binding refreshes, not replacement. */
public final class UiFactoryInstances {

    private final UiFactory<Instance> factory = new UiFactory<>(JsonUiProgram.MAX_NODES, Instance::name, Instance::id);

    public Instance create(final JsonObject properties) {
        final var exclusive = properties.get("exclusive");
        final boolean replace = exclusive != null && exclusive.isJsonPrimitive()
                && exclusive.getAsJsonPrimitive().isBoolean() && exclusive.getAsBoolean();
        return this.factory.create(replace, id -> new Instance(id, properties));
    }

    public List<Instance> instances() {
        return this.factory.instances();
    }

    /** A late completion can only retire the creation that emitted it. */
    public boolean retire(final long id) {
        return this.factory.retire(id);
    }

    public record Instance(long id, JsonObject properties) {

        public Instance {
            if (id < 1) {
                throw new IllegalArgumentException("Invalid UI factory instance identity");
            }
            properties = properties.deepCopy();
            for (final String key : List.of("name", "control_id")) {
                final var value = properties.get(key);
                if (value != null && (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())) {
                    throw new IllegalArgumentException("Unsupported UI factory " + key);
                }
            }
        }

        @Override
        public JsonObject properties() {
            return this.properties.deepCopy();
        }

        public String name() {
            return this.properties.has("name") ? this.properties.get("name").getAsString() : "";
        }
    }

}
