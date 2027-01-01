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

import net.pistonmaster.stackanvil.palettes.RuntimePalette;

import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.api.model.BlockState;

import java.util.List;

/** Runtime slots retain their state objects even when several slots serialize equally. */
public final class RuntimeBlockPalette {

    private final RuntimePalette<BedrockBlockState> palette;
    private final List<Registration> registrations;

    public RuntimeBlockPalette(final List<BedrockBlockState> palette, final boolean hashedIdentifiers) {
        this.palette = new RuntimePalette<>(palette, hashedIdentifiers ? state -> state.blockStateTag().getIntTag("network_id").asInt() : null);
        this.registrations = this.palette.registrations().stream().map(entry -> new Registration(entry.identifier(), entry.state())).toList();
    }

    public BedrockBlockState state(final int identifier) {
        return this.palette.state(identifier);
    }

    public int identifier(final BlockState state) {
        return this.palette.identifier(state);
    }

    public int registeredIdentifier(final BedrockBlockState state) {
        return this.palette.registeredIdentifier(state);
    }

    public List<Registration> registrations() {
        return this.registrations;
    }

    public record Registration(int identifier, BedrockBlockState state) { }

}
