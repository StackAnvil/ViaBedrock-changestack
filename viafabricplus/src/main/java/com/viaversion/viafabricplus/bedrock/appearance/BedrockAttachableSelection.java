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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import net.raphimc.viabedrock.api.resourcepack.definition.AttachableDefinitions;

/** Evaluate item-to-attachable bindings with the wearer's current query and equipment context. */
public final class BedrockAttachableSelection {

    private final BedrockMolang molang = new BedrockMolang();
    private final Map<String, BedrockMolang.Program> conditions = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<String, BedrockMolang.Program> eldest) {
            return this.size() > 256;
        }
    };

    public AttachableDefinitions.AttachableDefinition select(final AttachableDefinitions definitions, final String item,
                                                            final Map<String, Object> properties, final BedrockActorAnimation.Frame frame) throws IOException {
        this.molang.queries(BedrockQueryLayer.of(frame.queries(), Map.of(
                "has_property", (BedrockActorAnimation.Query) names -> !names.isEmpty() && properties.containsKey(names.getFirst().toString()),
                "property", (BedrockActorAnimation.Query) names -> names.isEmpty() ? 0F : properties.getOrDefault(names.getFirst().toString(), 0F))));
        this.molang.variables(frame.variables());
        this.molang.context(frame.context());
        try {
            return definitions.selectItem(item, this::matches);
        } catch (final UncheckedIOException invalid) {
            throw invalid.getCause();
        }
    }

    private boolean matches(final String expression) {
        try {
            var program = this.conditions.get(expression);
            if (program == null) {
                program = BedrockMolang.Program.script(List.of(expression));
                this.conditions.put(expression, program);
            }
            return this.molang.value(program).getAsBoolean();
        } catch (final IOException invalid) {
            throw new UncheckedIOException(invalid);
        }
    }

}
