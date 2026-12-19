/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;

/** Stacking state belongs to the constructed native Item factory. */
public sealed interface ItemStackingProperties permits ComponentItemStackingProperties, LegacyItemStackingProperties {

    ItemStackingProperties withComponentData(CompoundTag components);

    int maximum();

    boolean stackedByData();

    boolean damageable();

    default boolean stackable(final BedrockItem item) {
        if (this.maximum() < 2) {
            return false;
        }
        if (!this.damageable() || item.tag() == null) {
            return true;
        }
        if (item.tag().get("Unbreakable") instanceof ByteTag flag && flag.asByte() != 0) {
            return true;
        }
        return !(item.tag().get("Damage") instanceof IntTag damage) || damage.asShort() <= 0;
    }

}
