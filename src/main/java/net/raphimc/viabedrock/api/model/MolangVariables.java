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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.stackanvil.molang.PacketVariables;

import java.io.IOException;
import java.util.List;

/** Typed packet variables retain native names, member order and float conversions. */
public record MolangVariables(List<Member> entries) {

    public static final MolangVariables EMPTY = new MolangVariables(List.of());

    public MolangVariables {
        entries = List.copyOf(entries);
    }

    public static long hash(final String name) {
        return PacketVariables.hash(name);
    }

    public static MolangVariables parse(final String json) throws IOException {
        return json == null ? EMPTY : new MolangVariables(convert(PacketVariables.parse(json).entries()));
    }

    private static List<Member> convert(final List<PacketVariables.Member> entries) {
        return entries.stream().map(entry -> new Member(entry.name(), switch (entry.value()) {
                case PacketVariables.Scalar scalar -> new Scalar(scalar.value());
                case PacketVariables.Members members -> new Members(convert(members.entries()));
            })).toList();
    }

    public sealed interface Value permits Scalar, Members {
    }

    public record Scalar(float value) implements Value {
    }

    public record Member(String name, Value value) {
    }

    public record Members(List<Member> entries) implements Value {
        public Members {
            entries = List.copyOf(entries);
        }
    }

}
