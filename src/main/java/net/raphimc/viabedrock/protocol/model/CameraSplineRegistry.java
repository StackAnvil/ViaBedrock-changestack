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
package net.raphimc.viabedrock.protocol.model;

import net.pistonmaster.stackanvil.camera.CameraSplineProgram;

import java.util.List;

/** Named definitions replace the table atomically. The first exact name match wins. */
public record CameraSplineRegistry(List<CameraSplineDefinition> definitions) {

    public static final CameraSplineRegistry EMPTY = new CameraSplineRegistry(List.of());

    public CameraSplineRegistry {
        definitions = List.copyOf(definitions);
        if (definitions.size() > CameraSplineDefinition.MAX_ENTRIES) {
            throw new IllegalArgumentException("Too many camera spline definitions");
        }
    }

    public CameraSplineProgram resolve(final CameraInstruction.Spline instruction) {
        if (!instruction.loadFromJson()) {
            return instruction.compile();
        }
        for (final CameraSplineDefinition definition : this.definitions) {
            if (definition.name().equals(instruction.identifier())) {
                return definition.compile();
            }
        }
        throw new IllegalArgumentException("Unresolved named camera spline " + instruction.identifier());
    }

}
