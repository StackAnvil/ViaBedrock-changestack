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

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;

public record ItemEntry(String identifier, int id, boolean componentBased, int versionId, CompoundTag componentData) {

    public ItemEntry {
        componentData = componentData == null ? null : componentData.copy();
    }

    public ItemEntry(final String identifier, final int id, final boolean componentBased, final ItemVersion version, final CompoundTag componentData) {
        this(identifier, id, componentBased, version.getValue(), componentData);
    }

    /** Existing definition consumers use None for unrecognized versions. The wire value remains available through versionId(). */
    public ItemVersion version() {
        return ItemVersion.getByValue(this.versionId, ItemVersion.None);
    }

    @Override
    public CompoundTag componentData() {
        return this.componentData == null ? null : this.componentData.copy();
    }

}
