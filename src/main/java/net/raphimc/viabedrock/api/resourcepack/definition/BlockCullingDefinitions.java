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

import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.BlockCulling;
import net.pistonmaster.cubeconverter.util.element.Direction;
import net.raphimc.viabedrock.api.model.CustomBlockCulling.Condition;
import net.raphimc.viabedrock.api.model.CustomBlockCulling.Rule;
import net.raphimc.viabedrock.api.model.CustomBlockCulling;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ordered resource-pack rules retain the authored bone, cube and face selection. */
public final class BlockCullingDefinitions {

    private final Map<String, List<Part>> definitions = new HashMap<>();
    private final boolean needsIdentifier;
    private final boolean needsPermutation;

    public BlockCullingDefinitions(final ResourcePackStorage storage) {
        for (final var definition : storage.resources().blockCulling(512).values()) {
            final List<Part> parts = new ArrayList<>();
            for (var authored : definition.rules()) {
                final var direction = CustomBlockCulling.Direction.valueOf(authored.direction().name());
                parts.add(new Part(authored, new Rule(direction, Condition.fromAuthored(authored.condition()),
                        authored.cullAgainstFullAndOpaque())));
            }
            this.definitions.put(Key.namespaced(definition.identifier()), List.copyOf(parts));
        }
        final var rules = this.definitions.values().stream().flatMap(List::stream).map(Part::rule).toList();
        this.needsPermutation = rules.stream().anyMatch(rule -> rule.condition() == Condition.SAME_BLOCK_PERMUTATION);
        this.needsIdentifier = this.needsPermutation || rules.stream().anyMatch(rule -> rule.condition() == Condition.SAME_BLOCK);
    }

    public List<Part> get(final String identifier) {
        return this.definitions.getOrDefault(Key.namespaced(identifier), List.of());
    }

    public boolean needsIdentifier() {
        return this.needsIdentifier;
    }

    public boolean needsPermutation() {
        return this.needsPermutation;
    }

    public record Part(BlockCulling.Rule selection, CustomBlockCulling.Rule rule) {
        public boolean matches(final String boneName, final int cubeIndex, final CustomBlockCulling.Direction face) {
            return this.selection.matches(boneName, cubeIndex, Direction.valueOf(face.name()));
        }
    }

}
