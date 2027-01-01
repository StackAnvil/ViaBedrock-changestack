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
package net.raphimc.viabedrock.api.chunk.blockstate;

import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.protocol.model.BlockProperties;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class VanillaBlockStates {

    private VanillaBlockStates() { }

    /** Data-driven vanilla blocks exist only when StartGame registers their definitions. */
    public static List<BedrockBlockState> forServer(final Collection<BedrockBlockState> canonical, final BlockProperties[] definitions,
                                                    final Set<String> serverDefined) {
        final Set<String> registered = new HashSet<>();
        for (final BlockProperties definition : definitions) {
            if (definition.legacyId() != null) {
                registered.add(definition.name().toLowerCase(Locale.ROOT));
            }
        }
        final List<BedrockBlockState> states = new ArrayList<>(canonical.size());
        for (final BedrockBlockState state : canonical) {
            if (!serverDefined.contains(state.namespacedIdentifier()) || registered.contains(state.namespacedIdentifier())) {
                states.add(state);
            }
        }
        return states;
    }

}
