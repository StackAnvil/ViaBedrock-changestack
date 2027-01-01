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
package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import net.pistonmaster.cubeconverter.molang.MoLangEngine;
import net.pistonmaster.cubeconverter.molang.parser.ast.Expression;
import net.pistonmaster.cubeconverter.molang.runtime.Scope;
import net.pistonmaster.cubeconverter.molang.runtime.value.Function;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Resolves component overlays against one concrete state without modifying server definitions. */
public final class CustomBlockDefinition {

    private final CompoundTag base;
    private final List<Permutation> permutations;

    public CustomBlockDefinition(final CompoundTag definition) throws IOException {
        this.base = definition.get("components") instanceof CompoundTag components ? components.copy() : new CompoundTag();
        final List<Permutation> compiled = new ArrayList<>();
        final ListTag<CompoundTag> source = definition.getListTag("permutations", CompoundTag.class);
        if (source != null) {
            for (CompoundTag permutation : source) {
                if (permutation.get("condition") instanceof StringTag condition) {
                    compiled.add(new Permutation(MoLangEngine.parse(condition.getValue()),
                            permutation.get("components") instanceof CompoundTag overlay ? overlay.copy() : null));
                }
            }
        }
        this.permutations = List.copyOf(compiled);
    }

    public CompoundTag resolve(final CompoundTag states) {
        final CompoundTag components = this.base.copy();
        final Scope scope = Scope.create();
        final MutableObjectBinding queries = new MutableObjectBinding();
        final Function<Void> property = (context, arguments) -> {
            final Value argument = arguments.next().eval();
            final Tag value = argument == null ? null : states.get(argument.getAsString());
            return value == null ? Value.nil() : Value.of(value.getValue());
        };
        queries.set("block_property", property);
        queries.set("block_state", property);
        queries.block();
        scope.set("query", queries);
        scope.set("q", queries);
        scope.readOnly(true);
        for (Permutation permutation : this.permutations) {
            if (MoLangEngine.eval(scope, permutation.condition()).getAsNumber() != 0 && permutation.components() != null) {
                for (Map.Entry<String, Tag> component : permutation.components()) {
                    components.put(component.getKey(), component.getValue().copy());
                }
            }
        }
        return components;
    }

    private record Permutation(List<Expression> condition, CompoundTag components) {
    }

}
