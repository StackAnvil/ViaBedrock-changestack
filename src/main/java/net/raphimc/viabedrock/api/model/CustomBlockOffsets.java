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

import net.pistonmaster.stackanvil.blocks.CustomBlockOffset;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.NumberTag;

import net.pistonmaster.stackanvil.blocks.CustomBlockOffset.Axis;

public final class CustomBlockOffsets {

    private CustomBlockOffsets() { }

    public static CustomBlockOffset fromComponent(final CompoundTag component) {
        return component == null ? CustomBlockOffset.NONE : new CustomBlockOffset(axis(component, "x"), axis(component, "y"), axis(component, "z"));
    }

    private static Axis axis(final CompoundTag component, final String name) {
        final CompoundTag axis = component.getCompoundTag(name);
        if (axis == null) {
            return CustomBlockOffset.ZERO;
        }
        final CompoundTag range = axis.getCompoundTag("range");
        final float min = range != null && range.get("min") instanceof NumberTag value ? value.asFloat() * 0.0625F : 0;
        final float max = range != null && range.get("max") instanceof NumberTag value ? value.asFloat() * 0.0625F : 0;
        long steps = axis.get("steps") instanceof NumberTag value ? value.asLong() : 0;
        if (steps < 0 && steps >= Integer.MIN_VALUE) {
            steps = Integer.toUnsignedLong((int) steps);
        }
        return new Axis(min, max, steps);
    }

}
