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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;

import java.util.List;
import java.util.Optional;

/** The server's latest TrimData registry, which native armor rendering consults for every trim. */
public final class TrimDataStorage implements StorableObject {

    private final List<Pattern> patterns;
    private final List<Material> materials;

    public TrimDataStorage(final List<Pattern> patterns, final List<Material> materials) {
        this.patterns = List.copyOf(patterns);
        this.materials = List.copyOf(materials);
    }

    public List<Pattern> patterns() {
        return this.patterns;
    }

    public List<Material> materials() {
        return this.materials;
    }

    /** Native lookup walks the material list in packet order and stops at the first matching id. */
    public Optional<Material> material(final String materialId) {
        return this.materials.stream().filter(material -> material.materialId().equals(materialId)).findFirst();
    }

    public record Pattern(String itemName, String patternId) {
    }

    public record Material(String materialId, String color, String itemName) {
    }

}
