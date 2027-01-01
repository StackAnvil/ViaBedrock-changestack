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

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;

/** Ordinary Item definitions update flat namespaced scalars independently. */
public record LegacyItemStackingProperties(int compiledMaximum, boolean compiledStackedByData, short maximumDamage,
                                          Integer fixedMaximum, boolean forcedSubtype) implements ItemStackingProperties {

    static final LegacyItemStackingProperties DEFAULT = new LegacyItemStackingProperties(64, false, (short) 0);

    public LegacyItemStackingProperties(final int maximum, final boolean stackedByData, final short maximumDamage) {
        this(maximum, stackedByData, maximumDamage, null, false);
    }

    @Override
    public int maximum() {
        return this.fixedMaximum != null ? this.fixedMaximum : this.compiledMaximum;
    }

    @Override
    public boolean stackedByData() {
        return this.forcedSubtype || this.compiledStackedByData;
    }

    @Override
    public LegacyItemStackingProperties withComponentData(final CompoundTag components) {
        int maximum = this.compiledMaximum;
        if (components.contains("minecraft:max_stack_size")) {
            maximum = components.get("minecraft:max_stack_size") instanceof IntTag size ? size.asInt() & 0xFF : 0;
        }
        boolean stackedByData = this.compiledStackedByData;
        if (components.contains("minecraft:stacked_by_data")) {
            stackedByData = components.get("minecraft:stacked_by_data") instanceof ByteTag flag && flag.asByte() != 0;
        }
        short maximumDamage = this.maximumDamage;
        if (components.contains("minecraft:max_damage")) {
            maximumDamage = components.get("minecraft:max_damage") instanceof IntTag damage ? damage.asShort() : 0;
        }
        return new LegacyItemStackingProperties(maximum, stackedByData, maximumDamage, this.fixedMaximum, this.forcedSubtype);
    }

    @Override
    public boolean damageable() {
        return this.maximumDamage > 0;
    }

}
